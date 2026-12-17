"""Generate the Android launcher icon set from Butter_Ico_square.svg.

Usage (from the repo root):
    raw_icons\\.venv\\Scripts\\python raw_icons\\generate_icons.py

Writes raw_icons/out/res/... (same layout as raw_icons/example/res, no round icon)
and raw_icons/out/play_store_512.png, then checks every file. Copy out/res/* into
app/src/main/res/ to apply.

Setup: python -m venv raw_icons/.venv, then
    raw_icons\\.venv\\Scripts\\python -m pip install resvg_py pillow numpy
"""
import io
import re
from pathlib import Path

import numpy as np
import resvg_py
from PIL import Image, ImageDraw

HERE = Path(__file__).resolve().parent
SVG = HERE / "Butter_Ico_square.svg"
OUT = HERE / "out"

# Solid background layer behind the butter block (easy to change).
BACKGROUND_COLOR = "#2A2118"

# Share of the layer canvas taken by each shape. The adaptive icon safe zone is a 66dp circle
# on the 108dp canvas, so a square bigger than about 46% of the canvas is cut by circular masks.
BLOCK_SHARE = 0.46
NOTE_SHARE = 0.40
LEGACY_BLOCK_SHARE = 0.78
LEGACY_CORNER_RADIUS = 0.20
# A glyph covers little area (the example's monochrome layer is 4.9%), a block much more.
MIN_VISIBLE = {"ic_launcher_foreground.png": 0.05, "ic_launcher_monochrome.png": 0.02}

DENSITIES = ["mdpi", "hdpi", "xhdpi", "xxhdpi", "xxxhdpi"]
LAYER_PX = dict(zip(DENSITIES, [108, 162, 216, 324, 432]))
LEGACY_PX = dict(zip(DENSITIES, [48, 72, 96, 144, 192]))
PLAY_STORE_PX = 512

ADAPTIVE_XML = """<?xml version="1.0" encoding="utf-8"?>
<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">
  <background android:drawable="@mipmap/ic_launcher_background"/>
  <foreground android:drawable="@mipmap/ic_launcher_foreground"/>
  <monochrome android:drawable="@mipmap/ic_launcher_monochrome"/>
</adaptive-icon>"""

RENDER_PX = 2048


def render(svg_text: str, px: int) -> Image.Image:
    data = resvg_py.svg_to_bytes(svg_string=svg_text, width=px, height=px)
    return Image.open(io.BytesIO(bytes(data))).convert("RGBA")


def note_svg(svg_text: str) -> str:
    """Only the music note: solid black, no filters, same scale group as the block."""
    start = svg_text.index('<g filter="url(#filter16_dddiiiii_1_26)">')
    end = svg_text.index("</g>", start)
    path = re.search(r'<path d="([^"]+)"', svg_text[start:end]).group(1)
    return (
        '<svg width="730" height="730" viewBox="0 0 730 730" xmlns="http://www.w3.org/2000/svg">'
        f'<g transform="scale(1 1.101056)"><path d="{path}" fill="#000000"/></g></svg>'
    )


def fit(shape: Image.Image, canvas_px: int, share: float) -> Image.Image:
    """Crop to the visible pixels, scale the longer side to share*canvas, center on a transparent canvas."""
    box = shape.getchannel("A").point(lambda a: 255 if a > 8 else 0).getbbox()
    shape = shape.crop(box)
    target = round(canvas_px * share)
    scale = target / max(shape.size)
    shape = shape.resize((max(1, round(shape.width * scale)), max(1, round(shape.height * scale))), Image.LANCZOS)
    canvas = Image.new("RGBA", (canvas_px, canvas_px), (0, 0, 0, 0))
    canvas.paste(shape, ((canvas_px - shape.width) // 2, (canvas_px - shape.height) // 2), shape)
    return canvas


def legacy(block: Image.Image, px: int, rounded: bool) -> Image.Image:
    base = Image.new("RGBA", (px, px), BACKGROUND_COLOR)
    base.alpha_composite(fit(block, px, LEGACY_BLOCK_SHARE))
    if rounded:
        mask = Image.new("L", (px * 4, px * 4), 0)
        ImageDraw.Draw(mask).rounded_rectangle(
            (0, 0, px * 4 - 1, px * 4 - 1), radius=round(px * 4 * LEGACY_CORNER_RADIUS), fill=255
        )
        base.putalpha(mask.resize((px, px), Image.LANCZOS))
    return base


def expected_files() -> dict[Path, tuple[int, bool]]:
    """file -> (size, must_have_visible_pixels)."""
    files = {}
    for d in DENSITIES:
        res = OUT / "res" / f"mipmap-{d}"
        files[res / "ic_launcher.png"] = (LEGACY_PX[d], True)
        files[res / "ic_launcher_background.png"] = (LAYER_PX[d], True)
        files[res / "ic_launcher_foreground.png"] = (LAYER_PX[d], True)
        files[res / "ic_launcher_monochrome.png"] = (LAYER_PX[d], True)
    files[OUT / "play_store_512.png"] = (PLAY_STORE_PX, True)
    return files


def check() -> None:
    for path, (size, _) in expected_files().items():
        if not path.is_file():
            raise SystemExit(f"missing: {path}")
        im = Image.open(path)
        if im.size != (size, size):
            raise SystemExit(f"{path}: size {im.size}, expected {size}x{size}")
        if path.name in MIN_VISIBLE:
            visible = float(np.mean(np.asarray(im.convert("RGBA"))[:, :, 3] > 0))
            if visible < MIN_VISIBLE[path.name]:
                raise SystemExit(f"{path}: only {visible:.1%} non-transparent pixels")
    xml = OUT / "res" / "mipmap-anydpi-v26" / "ic_launcher.xml"
    if not xml.is_file():
        raise SystemExit(f"missing: {xml}")


def main() -> None:
    svg_text = SVG.read_text(encoding="utf-8")
    block = render(svg_text, RENDER_PX)
    note = render(note_svg(svg_text), RENDER_PX)

    for d in DENSITIES:
        res = OUT / "res" / f"mipmap-{d}"
        res.mkdir(parents=True, exist_ok=True)
        px = LAYER_PX[d]
        Image.new("RGBA", (px, px), BACKGROUND_COLOR).save(res / "ic_launcher_background.png")
        fit(block, px, BLOCK_SHARE).save(res / "ic_launcher_foreground.png")
        fit(note, px, NOTE_SHARE).save(res / "ic_launcher_monochrome.png")
        legacy(block, LEGACY_PX[d], rounded=True).save(res / "ic_launcher.png")

    legacy(block, PLAY_STORE_PX, rounded=False).save(OUT / "play_store_512.png")
    anydpi = OUT / "res" / "mipmap-anydpi-v26"
    anydpi.mkdir(parents=True, exist_ok=True)
    (anydpi / "ic_launcher.xml").write_text(ADAPTIVE_XML, encoding="utf-8", newline="\n")

    check()
    print(f"ok: {len(expected_files())} images + ic_launcher.xml in {OUT}")


if __name__ == "__main__":
    main()
