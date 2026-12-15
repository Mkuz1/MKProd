"""Microsoft Store screenshots for MK Prod (2880 x 1800 PNG, captions in EN/AR/FR).

Takes the real app screens in store/winstore/raw/ (captured at 1280x800 @2x from the app's own UI with
store/winstore/raw/shots.cjs from a local `wrangler dev` copy of web/ with the sample workspace
"Green Valley Farms" made by store/winstore/raw/seed.js; the app UI is English) and puts
each one in a Windows 11 style window on the MK Prod backdrop, with a headline and a sub-line.
Writes store/winstore/screenshots/<lang>/NN-<screen>.png.

    python3 tools/winstore_screens.py

Fonts (Inter, IBM Plex Sans Arabic; SIL Open Font License) are in tools/fonts/.
"""
import math
import os

from PIL import Image, ImageDraw, ImageFilter, ImageFont

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
FONTS = os.path.join(ROOT, "tools", "fonts")
SRC = os.path.join(ROOT, "store", "winstore", "raw")
OUT = os.path.join(ROOT, "store", "winstore", "screenshots")
W, H = 2880, 1800

GOLD = (160, 132, 255)        # MK Prod violet (accent lines and second headline line)
GOLD_LIGHT = (196, 178, 255)
WHITE = (248, 246, 255)
TOP = (58, 40, 132)           # indigo to deep night
BOTTOM = (14, 10, 38)

SLIDES = [
    ("board", {
        "en": ("Every project,\none clear board", "Tasks, owners and due dates for the whole team at a glance"),
        "ar": ("كل مشروع\nفي لوحة واضحة", "المهام والمسؤولون والمواعيد لفريقك كله بنظرة واحدة"),
        "fr": ("Chaque projet,\nun tableau clair", "Tâches, responsables et échéances de toute l'équipe d'un coup d'œil"),
    }),
    ("gantt", {
        "en": ("Plan the timeline,\nhit the deadline", "Gantt with critical path and baseline for every task"),
        "ar": ("خطّط الجدول الزمني\nوالتزم بالموعد", "مخطط غانت مع المسار الحرج وخط الأساس لكل مهمة"),
        "fr": ("Planifiez le calendrier,\ntenez les délais", "Gantt avec chemin critique et référence pour chaque tâche"),
    }),
    ("calendar", {
        "en": ("Your whole month\nin one view", "Every task and milestone on the calendar"),
        "ar": ("شهرك كله\nفي عرض واحد", "كل المهام والمراحل على التقويم"),
        "fr": ("Tout votre mois\nen une vue", "Chaque tâche et jalon dans le calendrier"),
    }),
    ("budgets", {
        "en": ("Budgets that\nstay on track", "Allocated, spent and committed, line by line, live"),
        "ar": ("ميزانيات\nتحت السيطرة", "المخصص والمصروف والملتزم به، بندًا بندًا، لحظة بلحظة"),
        "fr": ("Des budgets\nsous contrôle", "Alloué, dépensé et engagé, ligne par ligne, en direct"),
    }),
    ("orders", {
        "en": ("Purchase orders\nand expenses", "Suppliers, amounts and approval status in one list"),
        "ar": ("أوامر الشراء\nوالمصروفات", "الموردون والمبالغ وحالة الموافقة في قائمة واحدة"),
        "fr": ("Bons de commande\net dépenses", "Fournisseurs, montants et statut d'approbation dans une liste"),
    }),
    ("order", {
        "en": ("Every order,\nfully tracked", "Linked to its budget line, with approvals and history"),
        "ar": ("كل طلب\nمتابَع بالكامل", "مربوط ببند الميزانية مع الموافقات والسجل"),
        "fr": ("Chaque commande,\nentièrement suivie", "Liée à sa ligne budgétaire, avec approbations et historique"),
    }),
]


def font(lang, bold, size):
    if lang == "ar":
        name = "ibmplexsansarabic_semibold.ttf" if bold else "ibmplexsansarabic_medium.ttf"
        return ImageFont.truetype(os.path.join(FONTS, name), size)
    f = ImageFont.truetype(os.path.join(FONTS, "inter.ttf"), size)
    try:
        f.set_variation_by_axes([32, 800 if bold else 450])   # optical size, weight
    except Exception:
        pass
    return f


def star(cx, cy, r, inner=0.62):
    pts = []
    for i in range(16):
        a = math.pi / 8 * i - math.pi / 2
        rr = r if i % 2 == 0 else r * inner
        pts.append((cx + rr * math.cos(a), cy + rr * math.sin(a)))
    return pts


def backdrop():
    grad = Image.new("RGB", (1, H))
    for y in range(H):
        t = y / H
        grad.putpixel((0, y), tuple(int(TOP[i] * (1 - t) + BOTTOM[i] * t) for i in range(3)))
    img = grad.resize((W, H))
    glow = Image.new("L", (W // 4, H // 4), 0)
    ImageDraw.Draw(glow).ellipse((W * 0.05 / 4, -H * 0.12 / 4, W * 0.95 / 4, H * 0.34 / 4), fill=120)
    glow = glow.filter(ImageFilter.GaussianBlur(W * 0.03)).resize((W, H))
    img = Image.composite(Image.new("RGB", (W, H), (190, 60, 140)), img, glow.point(lambda v: int(v * 0.55)))
    pat = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    d = ImageDraw.Draw(pat)
    step = int(W / 6.5)
    for yy in range(-step, H + step, step):
        for xx in range(-step, W + step, step):
            off = step // 2 if (yy // step) % 2 else 0
            d.polygon(star(xx + off, yy, step * 0.42), outline=GOLD + (22,), width=4)
    return Image.alpha_composite(img.convert("RGBA"), pat)


def window(img, width, radius=20):
    """The screen as a Windows 11 window: small rounded corners, a hairline edge and a soft shadow."""
    h = int(img.height * width / img.width)
    win = img.convert("RGB").resize((width, h), Image.LANCZOS)
    pad = int(width * 0.06)
    out = Image.new("RGBA", (width + 2 * pad, h + 2 * pad), (0, 0, 0, 0))
    sh = Image.new("L", (out.width // 4, out.height // 4), 0)
    ImageDraw.Draw(sh).rounded_rectangle((pad // 4, (pad + pad // 3) // 4, (pad + width) // 4, (pad + h + pad // 3) // 4), radius=radius // 4, fill=165)
    out.paste((0, 0, 0, 255), (0, 0), sh.filter(ImageFilter.GaussianBlur(pad // 8)).resize(out.size))
    mask = Image.new("L", (width, h), 0)
    ImageDraw.Draw(mask).rounded_rectangle((0, 0, width - 1, h - 1), radius=radius, fill=255)
    out.paste(win, (pad, pad), mask)
    ImageDraw.Draw(out).rounded_rectangle((pad, pad, pad + width - 1, pad + h - 1), radius=radius, outline=GOLD + (150,), width=3)
    return out, pad


def wrap(d, text, f, max_w, kw):
    lines, cur = [], ""
    for wd in text.split(" "):
        t = (cur + " " + wd).strip()
        if d.textlength(t, font=f, **kw) <= max_w or not cur:
            cur = t
        else:
            lines.append(cur)
            cur = wd
    return lines + [cur]


def compose(bg, lang, screen, headline, sub, out):
    img = bg.copy()
    d = ImageDraw.Draw(img)
    rtl = lang == "ar"
    kw = {"direction": "rtl", "language": "ar"} if rtl else {}
    margin = int(W * 0.08)
    size_h = 112
    fh = font(lang, True, size_h)
    while max(d.textlength(l, font=fh, **kw) for l in headline.split("\n")) > W - 2 * margin and size_h > 40:
        size_h -= 4
        fh = font(lang, True, size_h)
    y = int(H * 0.045)
    for i, line in enumerate(headline.split("\n")):
        lw = d.textlength(line, font=fh, **kw)
        d.text(((W - lw) / 2, y), line, font=fh, fill=WHITE if i == 0 else GOLD_LIGHT, **kw)
        y += int(size_h * (1.3 if rtl else 1.15))
    fs = font(lang, False, int(size_h * 0.42))
    y += int(size_h * 0.15)
    for line in wrap(d, sub, fs, W - 2 * margin, kw):
        lw = d.textlength(line, font=fs, **kw)
        d.text(((W - lw) / 2, y), line, font=fs, fill=(226, 210, 228), **kw)
        y += int(size_h * 0.58)
    top = y + int(H * 0.03)
    shot = Image.open(os.path.join(SRC, f"{screen}.png"))
    frame, pad = window(shot, int(W * 0.70))
    img.alpha_composite(frame, ((W - frame.width) // 2, top - pad))
    img.convert("RGB").save(out)


def main():
    bg = backdrop()
    for lang in ("en", "ar", "fr"):
        os.makedirs(os.path.join(OUT, lang), exist_ok=True)
        for n, (screen, copy) in enumerate(SLIDES, 1):
            out = os.path.join(OUT, lang, f"{n:02d}-{screen}.png")
            compose(bg, lang, screen, *copy[lang], out)
            print(out)


if __name__ == "__main__":
    main()
