"""Uploads a new package to the Microsoft Store and sends it for certification (Store submission API).

Needs the secrets of the Partner Center Entra app "MK Store Upload" (Manager role):
MSSTORE_TENANT_ID, MSSTORE_CLIENT_ID, MSSTORE_CLIENT_SECRET.

    python tools/msstore_submit.py check  <store id>
        Signs in and prints the app's state (last published and pending submissions). Changes nothing.
    python tools/msstore_submit.py submit <store id> <package file> [release notes file]
        Makes a new submission from the last one (same listings, price, age rating), replaces the
        package, sets the "What's new" text of every listing if a notes file is given, and commits
        it for certification. Stops if another submission is still pending.

Uses only the Python standard library.
"""
import io
import json
import os
import sys
import time
import urllib.parse
import urllib.request
import zipfile

API = "https://manage.devcenter.microsoft.com/v1.0/my/applications"


def token():
    body = urllib.parse.urlencode({
        "grant_type": "client_credentials",
        "client_id": os.environ["MSSTORE_CLIENT_ID"],
        "client_secret": os.environ["MSSTORE_CLIENT_SECRET"],
        "resource": "https://manage.devcenter.microsoft.com",
    }).encode()
    url = f"https://login.microsoftonline.com/{os.environ['MSSTORE_TENANT_ID']}/oauth2/token"
    with urllib.request.urlopen(urllib.request.Request(url, body)) as r:
        return json.load(r)["access_token"]


def call(tok, method, url, data=None):
    req = urllib.request.Request(url, method=method, data=None if data is None else json.dumps(data).encode())
    req.add_header("Authorization", f"Bearer {tok}")
    req.add_header("Content-Type", "application/json")
    try:
        with urllib.request.urlopen(req) as r:
            raw = r.read()
            return json.loads(raw) if raw else {}
    except urllib.error.HTTPError as e:
        sys.exit(f"{method} {url} -> HTTP {e.code}: {e.read().decode(errors='replace')[:2000]}")


def check(tok, app):
    a = call(tok, "GET", f"{API}/{app}")
    print("App:", a.get("primaryName"), app)
    for key in ("lastPublishedApplicationSubmission", "pendingApplicationSubmission"):
        s = a.get(key)
        if s:
            st = call(tok, "GET", f"{API}/{app}/submissions/{s['id']}/status")
            print(f"{key}: {s['id']} status={st.get('status')}")
        else:
            print(f"{key}: none")
    return a


def submit(tok, app, package, notes_file=None):
    a = check(tok, app)
    if a.get("pendingApplicationSubmission"):
        sys.exit("Another submission is still pending (in draft or certification). Finish or delete it first.")
    sub = call(tok, "POST", f"{API}/{app}/submissions")
    sid = sub["id"]
    print("New submission", sid)
    name = os.path.basename(package)
    for p in sub.get("applicationPackages", []):
        p["fileStatus"] = "PendingDelete"
    sub["applicationPackages"].append({"fileName": name, "fileStatus": "PendingUpload", "minimumDirectXVersion": "None",
                                       "minimumSystemRam": "None"})
    if notes_file:
        notes = json.load(open(notes_file, encoding="utf-8"))   # {"en-us": "...", "ar-sa": "...", ...}
        for lang, listing in sub.get("listings", {}).items():
            text = notes.get(lang.lower()) or notes.get(lang.split("-")[0]) or notes.get("en-us")
            if text:
                listing.setdefault("baseListing", {})["releaseNotes"] = text
    # The package goes up inside a zip, to the submission's own blob address.
    buf = io.BytesIO()
    with zipfile.ZipFile(buf, "w", zipfile.ZIP_STORED) as z:
        z.write(package, name)
    up = urllib.request.Request(sub["fileUploadUrl"].replace("+", "%2B"), data=buf.getvalue(), method="PUT")
    up.add_header("x-ms-blob-type", "BlockBlob")
    urllib.request.urlopen(up).read()
    print("Package uploaded:", name, len(buf.getvalue()), "bytes (zip)")
    for k in ("id", "fileUploadUrl", "status", "statusDetails", "targetPublishDate", "friendlyName"):
        sub.pop(k, None)
    call(tok, "PUT", f"{API}/{app}/submissions/{sid}", sub)
    call(tok, "POST", f"{API}/{app}/submissions/{sid}/commit")
    for _ in range(60):
        st = call(tok, "GET", f"{API}/{app}/submissions/{sid}/status")
        print("status:", st.get("status"))
        if st.get("status") not in ("CommitStarted",):
            break
        time.sleep(20)
    if "Failed" in str(st.get("status")):
        sys.exit("Commit failed: " + json.dumps(st.get("statusDetails"), indent=1))
    print("Sent for certification:", f"https://partner.microsoft.com/dashboard/products/{app}/submissions/{sid}")


if __name__ == "__main__":
    mode, app = sys.argv[1], sys.argv[2]
    t = token()
    if mode == "check":
        check(t, app)
    elif mode == "submit":
        submit(t, app, sys.argv[3], sys.argv[4] if len(sys.argv) > 4 else None)
    else:
        sys.exit(__doc__)
