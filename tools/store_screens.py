"""App Store and Google Play screenshots for MK Prod (captioned, English).

Raw screens: store/appstore/raw/phone (430x932 @3x) and store/appstore/raw/ipad (1376x1032 @2x), captured from a
local `wrangler dev` copy of web/ with the sample workspace "Green Valley Farms" (store/winstore/raw/seed.js) by
store/appstore/raw/shoot.cjs. Mac screenshots reuse the 2880x1800 Microsoft Store set (store/winstore/screenshots/en).

    python3 tools/store_screens.py

Writes:
  store/appstore/screenshots/iphone/NN-*.png   1290 x 2796  (App Store 6.9"/6.7" iPhone)
  store/appstore/screenshots/ipad/NN-*.png     2732 x 2048  (App Store 13" iPad, landscape)
  store/appstore/screenshots/mac/NN-*.png      2880 x 1800  (Mac App Store)
  store/play/screenshots/phone/NN-*.png        1290 x 2580  (Google Play phone, 2:1)
  store/play/screenshots/tablet/NN-*.png       2560 x 1600  (Google Play 10" tablet)
  store/play/feature-graphic.png               1024 x 500
  store/play/icon-512.png                      512 x 512
"""
import glob
import os
import shutil

from PIL import Image, ImageDraw, ImageFilter

import winstore_screens as ws

ROOT = ws.ROOT
RAW = os.path.join(ROOT, "store", "appstore", "raw")
AS = os.path.join(ROOT, "store", "appstore", "screenshots")
PLAY = os.path.join(ROOT, "store", "play")

PHONE = [
    ("board", "Every project,\none clear board", "Drag tasks from To Do to Done, wherever you are"),
    ("home", "Your whole day\nat a glance", "Overdue, due today and approvals waiting, first thing"),
    ("order", "Approve purchases\nin one tap", "Every order linked to its budget line and supplier"),
    ("budgets", "Know exactly what\nis left to spend", "Allocated, spent and committed, live, line by line"),
    ("chart", "See progress,\nnot spreadsheets", "Charts, Gantt, calendar, workload and 7 more views"),
    ("contracts", "Never miss a\ncontract renewal", "Reminders 60, 30, 14, 7 and 1 day before the end"),
    ("task", "Every detail,\nend-to-end encrypted", "Your data is locked on your device, even we can't read it"),
]
TABLET = [
    ("board", "Every project,\none clear board", "Tasks, owners and due dates for the whole team at a glance"),
    ("gantt", "Plan the timeline,\nhit the deadline", "Gantt with critical path and baselines"),
    ("budgets", "Budgets that\nstay on track", "Allocated, spent and committed, line by line, live"),
    ("orders", "Purchase orders\nwithout the chase", "Suppliers, amounts and approval status in one list"),
    ("order", "Approve in one tap,\nfully tracked", "Linked to its budget line, with approvals and history"),
    ("calendar", "Your whole month\nin one view", "Every task and milestone on the calendar"),
]


def phone_frame(shot, width):
    """The screen inside a slim dark phone body with rounded corners and a soft shadow."""
    bez = int(width * 0.028)
    inner_w = width - 2 * bez
    inner_h = int(shot.height * inner_w / shot.width)
    screen = shot.convert("RGB").resize((inner_w, inner_h), Image.LANCZOS)
    body_h = inner_h + 2 * bez
    r_out, r_in = int(width * 0.13), int(width * 0.11)
    pad = int(width * 0.08)
    out = Image.new("RGBA", (width + 2 * pad, body_h + 2 * pad), (0, 0, 0, 0))
    sh = Image.new("L", (out.width // 4, out.height // 4), 0)
    ImageDraw.Draw(sh).rounded_rectangle((pad // 4, (pad + pad // 3) // 4, (pad + width) // 4, (pad + body_h) // 4), radius=r_out // 4, fill=170)
    out.paste((0, 0, 0, 255), (0, 0), sh.filter(ImageFilter.GaussianBlur(pad // 7)).resize(out.size))
    d = ImageDraw.Draw(out)
    d.rounded_rectangle((pad, pad, pad + width - 1, pad + body_h - 1), radius=r_out, fill=(18, 14, 34, 255), outline=ws.GOLD + (170,), width=4)
    mask = Image.new("L", screen.size, 0)
    ImageDraw.Draw(mask).rounded_rectangle((0, 0, inner_w - 1, inner_h - 1), radius=r_in, fill=255)
    out.paste(screen, (pad + bez, pad + bez), mask)
    return out, pad


def headline(img, title, sub, top_frac=0.045, size=None):
    W, H = img.size
    d = ImageDraw.Draw(img)
    margin = int(W * 0.07)
    size_h = size or int(W * 0.088)
    fh = ws.font("en", True, size_h)
    while max(d.textlength(l, font=fh) for l in title.split("\n")) > W - 2 * margin and size_h > 30:
        size_h -= 3
        fh = ws.font("en", True, size_h)
    y = int(H * top_frac)
    for i, line in enumerate(title.split("\n")):
        lw = d.textlength(line, font=fh)
        d.text(((W - lw) / 2, y), line, font=fh, fill=ws.WHITE if i == 0 else ws.GOLD_LIGHT)
        y += int(size_h * 1.15)
    fs = ws.font("en", False, int(size_h * 0.42))
    y += int(size_h * 0.2)
    for line in ws.wrap(d, sub, fs, W - 2 * margin, {}):
        lw = d.textlength(line, font=fs)
        d.text(((W - lw) / 2, y), line, font=fs, fill=(226, 210, 228))
        y += int(size_h * 0.58)
    return y


def backdrop(W, H):
    ws.W, ws.H = W, H
    return ws.backdrop()


def portrait(W, H, outdir):
    os.makedirs(outdir, exist_ok=True)
    bg = backdrop(W, H)
    for n, (screen, title, sub) in enumerate(PHONE, 1):
        img = bg.copy()
        y = headline(img, title, sub)
        frame, pad = phone_frame(Image.open(os.path.join(RAW, "phone", f"{screen}.png")), int(W * 0.80))
        img.alpha_composite(frame, ((W - frame.width) // 2, y + int(H * 0.025) - pad))   # runs off the bottom edge
        out = os.path.join(outdir, f"{n:02d}-{screen}.png")
        img.convert("RGB").save(out)
        print(out)


def landscape(W, H, outdir):
    os.makedirs(outdir, exist_ok=True)
    bg = backdrop(W, H)
    for n, (screen, title, sub) in enumerate(TABLET, 1):
        img = bg.copy()
        y = headline(img, title, sub, top_frac=0.04, size=int(H * 0.062))
        frame, pad = ws.window(Image.open(os.path.join(RAW, "ipad", f"{screen}.png")), int(W * 0.74), radius=int(W * 0.012))
        img.alpha_composite(frame, ((W - frame.width) // 2, y + int(H * 0.02) - pad))
        out = os.path.join(outdir, f"{n:02d}-{screen}.png")
        img.convert("RGB").save(out)
        print(out)


def feature_graphic(out):
    W, H = 1024, 500
    img = backdrop(W, H)
    d = ImageDraw.Draw(img)
    icon = Image.open(os.path.join(ROOT, "landing", "icons", "icon-512.png")).convert("RGBA").resize((150, 150), Image.LANCZOS)
    img.alpha_composite(icon, (70, 95))
    d.text((70, 270), "MK Prod", font=ws.font("en", True, 74), fill=ws.WHITE)
    d.text((72, 360), "Projects, purchasing and budgets", font=ws.font("en", False, 30), fill=ws.GOLD_LIGHT)
    d.text((72, 402), "in one encrypted team workspace", font=ws.font("en", False, 30), fill=(226, 210, 228))
    shot = Image.open(os.path.join(RAW, "phone", "board.png"))
    frame, pad = phone_frame(shot, 250)
    img.alpha_composite(frame, (W - frame.width - 40, 60 - pad))
    img.convert("RGB").save(out)
    print(out)


def main():
    portrait(1290, 2796, os.path.join(AS, "iphone"))
    landscape(2732, 2048, os.path.join(AS, "ipad"))
    mac = os.path.join(AS, "mac")
    os.makedirs(mac, exist_ok=True)
    for f in sorted(glob.glob(os.path.join(ROOT, "store", "winstore", "screenshots", "en", "*.png"))):
        shutil.copy(f, mac)
    portrait(1290, 2580, os.path.join(PLAY, "screenshots", "phone"))
    landscape(2560, 1600, os.path.join(PLAY, "screenshots", "tablet"))
    feature_graphic(os.path.join(PLAY, "feature-graphic.png"))
    Image.open(os.path.join(ROOT, "landing", "icons", "icon-512.png")).convert("RGB").save(os.path.join(PLAY, "icon-512.png"))


if __name__ == "__main__":
    main()
