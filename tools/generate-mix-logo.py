from pathlib import Path
import math

from PIL import Image, ImageDraw, ImageFilter
from fontTools.ttLib import TTFont
from fontTools.pens.ttGlyphPen import TTGlyphPen

ROOT = Path(__file__).resolve().parents[1]
CLIENT = ROOT / "src/main/resources/assets/minecraft/mixclient"
LAUNCHER = ROOT / "launcher-desktop/public/assets"
ICON_BUILD = ROOT / "launcher-desktop/build"
PREVIEW = ROOT / ".tmp"

for directory in (CLIENT, LAUNCHER, ICON_BUILD, PREVIEW):
    directory.mkdir(parents=True, exist_ok=True)


def cubic(start, c1, c2, end, steps=24):
    points = []
    for index in range(1, steps + 1):
        t = index / steps
        u = 1.0 - t
        points.append((
            u ** 3 * start[0] + 3 * u * u * t * c1[0] + 3 * u * t * t * c2[0] + t ** 3 * end[0],
            u ** 3 * start[1] + 3 * u * u * t * c1[1] + 3 * u * t * t * c2[1] + t ** 3 * end[1],
        ))
    return points


def left_shard():
    points = [(9, 49)]
    points += cubic((9, 49), (12, 38), (16, 24), (20, 14))
    points += cubic((20, 14), (21, 11), (24, 10), (27, 13))
    points += [(32, 24), (28, 34)]
    points += cubic((28, 34), (25, 41), (22, 46), (19, 51))
    return points


def mirror(points):
    return [(64 - x, y) for x, y in points]


def scaled(points, scale, offset=(0, 0)):
    return [((x + offset[0]) * scale, (y + offset[1]) * scale) for x, y in points]


def gradient(size, top, bottom, diagonal=True):
    width, height = size
    image = Image.new("RGBA", size)
    pixels = image.load()
    for y in range(height):
        for x in range(width):
            t = (x / max(1, width - 1) + y / max(1, height - 1)) * 0.5 if diagonal else y / max(1, height - 1)
            t = max(0.0, min(1.0, t))
            pixels[x, y] = tuple(round(top[i] * (1 - t) + bottom[i] * t) for i in range(3)) + (255,)
    return image


def render_mark(size=1024):
    scale = size / 64
    left = left_shard()
    right = mirror(left)
    shadow = Image.new("RGBA", (size, size))
    shadow_mask = Image.new("L", (size, size))
    ImageDraw.Draw(shadow_mask).polygon(scaled(left + right, scale, (0, 1.2)), fill=110)
    shadow_mask = shadow_mask.filter(ImageFilter.GaussianBlur(3.2 * scale))
    shadow.putalpha(shadow_mask)

    left_mask = Image.new("L", (size, size))
    right_mask = Image.new("L", (size, size))
    ImageDraw.Draw(left_mask).polygon(scaled(left, scale), fill=255)
    ImageDraw.Draw(right_mask).polygon(scaled(right, scale), fill=255)

    mark = Image.new("RGBA", (size, size))
    mark.alpha_composite(shadow)
    mark.alpha_composite(Image.composite(
        gradient((size, size), (247, 250, 252), (126, 148, 170)),
        Image.new("RGBA", (size, size)), left_mask))
    mark.alpha_composite(Image.composite(
        gradient((size, size), (174, 191, 208), (210, 221, 232)),
        Image.new("RGBA", (size, size)), right_mask))

    draw = ImageDraw.Draw(mark)
    for points in (left, right):
        outline = scaled(points + [points[0]], scale)
        draw.line(outline, fill=(12, 16, 21, 150), width=max(1, round(1.1 * scale)), joint="curve")
        highlight = scaled(points[1:8] + [points[0]], scale)
        draw.line(highlight, fill=(255, 255, 255, 125), width=max(1, round(0.75 * scale)), joint="curve")

    band = Image.new("RGBA", (size, size))
    band_draw = ImageDraw.Draw(band)
    band_draw.polygon(scaled([(2, 39), (62, 25), (62, 33), (2, 47)], scale), fill=(255, 255, 255, 28))
    band_alpha = band.getchannel("A")
    combined_mask = Image.new("L", (size, size))
    combined_mask.paste(left_mask, (0, 0), left_mask)
    combined_mask.paste(right_mask, (0, 0), right_mask)
    from PIL import ImageChops
    band.putalpha(ImageChops.multiply(band_alpha, combined_mask))
    mark.alpha_composite(band)
    return mark


def render_app_icon(size=1024):
    scale = size / 64
    icon = Image.new("RGBA", (size, size))
    background_mask = Image.new("L", (size, size))
    ImageDraw.Draw(background_mask).rounded_rectangle(
        (3 * scale, 3 * scale, 61 * scale, 61 * scale), radius=15 * scale, fill=255)
    background = gradient((size, size), (31, 39, 48), (10, 13, 17))
    icon.alpha_composite(Image.composite(background, Image.new("RGBA", (size, size)), background_mask))

    draw = ImageDraw.Draw(icon)
    draw.rounded_rectangle(
        (3 * scale, 3 * scale, 61 * scale, 61 * scale), radius=15 * scale,
        outline=(210, 221, 232, 92), width=max(1, round(0.8 * scale)))
    draw.arc(
        (7 * scale, 6 * scale, 57 * scale, 44 * scale), 200, 340,
        fill=(255, 255, 255, 42), width=max(1, round(1.1 * scale)))

    mark = render_mark(size).resize((round(58 * scale), round(58 * scale)), Image.Resampling.LANCZOS)
    icon.alpha_composite(mark, (round(3 * scale), round(3 * scale)))
    return icon


MARK_SVG = """<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 64 64" role="img" aria-labelledby="title desc">
  <title id="title">Mix Client</title>
  <desc id="desc">Two liquid glass ribbons form an open M monogram.</desc>
  <defs>
    <linearGradient id="leftGlass" x1="18" y1="12" x2="28" y2="50" gradientUnits="userSpaceOnUse">
      <stop stop-color="#F7FAFC"/><stop offset="1" stop-color="#7E94AA"/>
    </linearGradient>
    <linearGradient id="rightGlass" x1="46" y1="12" x2="36" y2="50" gradientUnits="userSpaceOnUse">
      <stop stop-color="#AEBFD0"/><stop offset="1" stop-color="#D2DDE8"/>
    </linearGradient>
    <filter id="softShadow" x="-30%" y="-30%" width="160%" height="170%">
      <feDropShadow dx="0" dy="1.2" stdDeviation="2.4" flood-color="#05070A" flood-opacity=".42"/>
    </filter>
    <clipPath id="leftClip"><path d="M9 49C12 38 16 24 20 14C21 11 24 10 27 13L32 24L28 34C25 41 22 46 19 51Z"/></clipPath>
    <clipPath id="rightClip"><path d="M55 49C52 38 48 24 44 14C43 11 40 10 37 13L32 24L36 34C39 41 42 46 45 51Z"/></clipPath>
  </defs>
  <g filter="url(#softShadow)">
    <path d="M9 49C12 38 16 24 20 14C21 11 24 10 27 13L32 24L28 34C25 41 22 46 19 51Z" fill="url(#leftGlass)" stroke="#0C1015" stroke-opacity=".58" stroke-width="1.1"/>
    <path d="M55 49C52 38 48 24 44 14C43 11 40 10 37 13L32 24L36 34C39 41 42 46 45 51Z" fill="url(#rightGlass)" stroke="#0C1015" stroke-opacity=".58" stroke-width="1.1"/>
    <path d="M10 47C13 35 17 23 20.5 15M54 47C51 35 47 23 43.5 15" fill="none" stroke="#FFFFFF" stroke-opacity=".48" stroke-width=".8" stroke-linecap="round"/>
    <g clip-path="url(#leftClip)"><path d="M2 39L62 25V33L2 47Z" fill="#FFFFFF" fill-opacity=".11"/></g>
    <g clip-path="url(#rightClip)"><path d="M2 39L62 25V33L2 47Z" fill="#FFFFFF" fill-opacity=".11"/></g>
  </g>
</svg>
"""

APP_ICON_SVG = """<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 64 64" role="img" aria-labelledby="title desc">
  <title id="title">Mix Client</title>
  <desc id="desc">Liquid glass app icon with the Mix M monogram.</desc>
  <defs>
    <linearGradient id="plate" x1="12" y1="6" x2="52" y2="59" gradientUnits="userSpaceOnUse">
      <stop stop-color="#1F2728"/><stop offset="1" stop-color="#0A0D11"/>
    </linearGradient>
    <linearGradient id="leftGlass" x1="18" y1="12" x2="28" y2="50" gradientUnits="userSpaceOnUse">
      <stop stop-color="#F7FAFC"/><stop offset="1" stop-color="#7E94AA"/>
    </linearGradient>
    <linearGradient id="rightGlass" x1="46" y1="12" x2="36" y2="50" gradientUnits="userSpaceOnUse">
      <stop stop-color="#AEBFD0"/><stop offset="1" stop-color="#D2DDE8"/>
    </linearGradient>
  </defs>
  <rect x="3" y="3" width="58" height="58" rx="15" fill="url(#plate)" stroke="#D2DDE8" stroke-opacity=".36" stroke-width=".8"/>
  <path d="M9 17C18 7 42 6 54 16" fill="none" stroke="#FFFFFF" stroke-opacity=".17" stroke-width="1.2" stroke-linecap="round"/>
  <path d="M9 49C12 38 16 24 20 14C21 11 24 10 27 13L32 24L28 34C25 41 22 46 19 51Z" fill="url(#leftGlass)" stroke="#0C1015" stroke-opacity=".58" stroke-width="1.1"/>
  <path d="M55 49C52 38 48 24 44 14C43 11 40 10 37 13L32 24L36 34C39 41 42 46 45 51Z" fill="url(#rightGlass)" stroke="#0C1015" stroke-opacity=".58" stroke-width="1.1"/>
  <path d="M10 47C13 35 17 23 20.5 15M54 47C51 35 47 23 43.5 15" fill="none" stroke="#FFFFFF" stroke-opacity=".48" stroke-width=".8" stroke-linecap="round"/>
</svg>
"""


def update_icon_font():
    path = CLIENT / "fonts/Icon.ttf"
    font = TTFont(path)
    glyph_name = font.getBestCmap()[ord("g")]
    pen = TTGlyphPen(None)
    contours = [
        [(9, 49), (20, 14), (27, 14), (32, 24), (28, 34), (19, 51)],
        [(55, 49), (44, 14), (37, 14), (32, 24), (36, 34), (45, 51)],
    ]
    for contour in contours:
        points = [(round(x / 64 * 1024), round((64 - y) / 64 * 1024)) for x, y in contour]
        pen.moveTo(points[0])
        for point in points[1:]:
            pen.lineTo(point)
        pen.closePath()
    font["glyf"][glyph_name] = pen.glyph()
    width, _ = font["hmtx"].metrics[glyph_name]
    font["hmtx"].metrics[glyph_name] = (width, min(x for contour in contours for x, _ in contour) * 16)
    font.save(path)


logo = render_mark(1024)
app_icon = render_app_icon(1024)
logo.resize((512, 512), Image.Resampling.LANCZOS).save(CLIENT / "logo.png")
app_icon.resize((512, 512), Image.Resampling.LANCZOS).save(LAUNCHER / "mix-app-icon.png")
app_icon.resize((512, 512), Image.Resampling.LANCZOS).save(ICON_BUILD / "icon.png")
app_icon.save(ICON_BUILD / "icon.ico", format="ICO", sizes=[(16, 16), (24, 24), (32, 32), (48, 48), (64, 64), (128, 128), (256, 256)])
(CLIENT / "logo.svg").write_text(MARK_SVG, encoding="utf-8")
(LAUNCHER / "mix-logo.svg").write_text(MARK_SVG, encoding="utf-8")
(LAUNCHER / "mix-app-icon.svg").write_text(APP_ICON_SVG, encoding="utf-8")
update_icon_font()

preview = Image.new("RGBA", (1200, 420), (12, 16, 21, 255))
preview.alpha_composite(logo.resize((320, 320), Image.Resampling.LANCZOS), (40, 50))
preview.alpha_composite(app_icon.resize((320, 320), Image.Resampling.LANCZOS), (440, 50))
small = logo.resize((96, 96), Image.Resampling.LANCZOS)
preview.alpha_composite(small, (850, 110))
preview.save(PREVIEW / "mix-logo-preview.png")
print("Generated Mix logo, app icon, ICO, and updated Icon.ttf glyph g")
