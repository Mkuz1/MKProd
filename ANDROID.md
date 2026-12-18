# MK Prod on Android

A native Android app in Kotlin and Jetpack Compose (Material 3), source in `android/`. Same
account and the same end-to-end encrypted workspace as the Mac, iPhone, Windows and web apps; the
encryption (PBKDF2, AES-256-GCM, P-256 ECDH, HKDF) is done on the phone with Android's own crypto
and is byte-for-byte compatible with the other apps. Android 8.0 and newer: phones, tablets and
foldables.

## Install

**github.com/Mkuz1/MKProd → Releases → "MK Prod for Android"** → download
`MK-Prod-<version>-android.apk` on the phone and open it.

- Android asks once to allow installs from the browser or files app (**Settings → Apps → Special
  app access → Install unknown apps**).
- Google Play Protect may warn about an app from outside the store: **More details → Install
  anyway**. (Publishing on Google Play removes that step; it needs a developer account, $25 once.)

Alternative without any download: the website, https://mkprod.mk-uz02.workers.dev, in Chrome.

## What is in the app

- Sign in (two-factor, email confirmation), sign up, recovery code, workspace picker (open, join
  with an invite code, create).
- **Home** (counts, due today and overdue, pending approvals), **Tasks** (spaces → lists → tasks by
  status; task detail with status, priority, due date, assignees, description, subtasks,
  checklist, comments), **Inbox**, **Finance** (approve or reject orders with the same approval
  levels and delegations as the Mac app, orders, budgets, contracts), **Docs**, **Chat**,
  **Settings** (account, key fingerprint, team, switch workspace, sign out).
- Bottom navigation on phones, a navigation rail on tablets and unfolded foldables; pull to
  refresh; syncs every few seconds while open.
- Session, keys and the offline copy are encrypted on the device with an Android Keystore key.

Not in the Android app yet (use the Mac, iPhone/iPad or web app): whiteboards, goals,
dashboards, time tracking, creating orders and budgets, the catalog, file attachments, member
management and key rotation, phone notifications.

## Signing key (one-time, for the owner)

Each APK must be signed. The GitHub build signs with a **temporary** key until you give it a
permanent one; with a temporary key, a newer version can't install over an older one (users
would have to uninstall first). Create the permanent key once, on your Mac (no Java needed; macOS's built-in `openssl` does it):

```bash
mkdir -p ~/Documents/MKProd-keys && cd ~/Documents/MKProd-keys
PW=$(openssl rand -base64 24 | tr -d '/+=' | cut -c1-24)
openssl req -x509 -newkey rsa:2048 -nodes -days 10000 -subj "/CN=MK Prod/O=MK Prod" -keyout mkprod-key.pem -out mkprod-cert.pem 2>/dev/null
openssl pkcs12 -export -inkey mkprod-key.pem -in mkprod-cert.pem -name mkprod -out mkprod-android.p12 -passout "pass:$PW"
rm mkprod-key.pem mkprod-cert.pem
echo "$PW" > mkprod-android.password.txt
base64 -i mkprod-android.p12 | pbcopy
echo "Password: $PW  (saved in mkprod-android.password.txt). Keystore base64 is on your clipboard."
```

Then on GitHub: **Settings → Secrets and variables → Actions → New repository secret**, four times:

| Name | Value |
|---|---|
| `ANDROID_KEYSTORE_B64` | paste the clipboard |
| `ANDROID_KEYSTORE_PASSWORD` | the password you chose |
| `ANDROID_KEY_ALIAS` | `mkprod` |
| `ANDROID_KEY_PASSWORD` | the same password |

Keep `mkprod-android.jks` and the password somewhere safe (password manager): losing them means
future versions can't update existing installs. Re-run the "Android app" workflow (Actions tab →
Run workflow) and the release is re-signed with the permanent key.

## Build locally

Android Studio: open the `android` folder. Command line (JDK 17 + Android SDK):

```bash
cd android && gradle assembleRelease     # unsigned unless KEYSTORE_* env vars are set
```
