"""Microsoft Store (MSIX) tile images for the Windows app, made from desktop/build/icon.png.

Writes desktop/build/appx/ (electron-builder's appx target picks the files up by name):
StoreLogo, Square44x44Logo, SmallTile, Square150x150Logo, Wide310x150Logo, LargeTile.
Square tiles keep the icon's transparent corners; the wide tile sits on the icon's own violet.

    python3 tools/winstore_assets.py
"""
import os

from PIL import Image

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
OUT = os.path.join(ROOT, "desktop", "build", "appx")
ICON = Image.open(os.path.join(ROOT, "desktop", "build", "icon.png")).convert("RGBA")
BACK = (97, 76, 204, 255)   # the icon's own violet, behind the wide tile

TILES = {   # name: (width, height)
    "StoreLogo": (50, 50),
    "Square44x44Logo": (44, 44),
    "SmallTile": (71, 71),
    "Square150x150Logo": (150, 150),
    "Wide310x150Logo": (310, 150),
    "LargeTile": (310, 310),
}

os.makedirs(OUT, exist_ok=True)
for name, (w, h) in TILES.items():
    s = min(w, h)
    tile = Image.new("RGBA", (w, h), BACK if w != h else (0, 0, 0, 0))
    tile.alpha_composite(ICON.resize((s, s), Image.LANCZOS), ((w - s) // 2, (h - s) // 2))
    tile.save(os.path.join(OUT, f"{name}.png"))
print("tiles written to", OUT)
