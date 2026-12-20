"""Builds every launcher/store icon from one design: a swarm wheel in gold.

Run: python3 art/make_icon.py  (needs rsvg-convert). Layout is in the 108-unit
adaptive-icon space; the artwork stays inside the 66-unit safe circle.
"""
import math, os, subprocess, tempfile

BG = "#161513"            # torrent-player launcher background
GOLD_HI, GOLD_LO = "#F0CF6A", "#C9982F"
DISK = "#211E19"
C, R = 54.0, 19.0         # wheel centre and ring radius
SCALE = 1.35             # wheel fills more of the icon (safe circle is r=33)
ANGLES = [90, 40, -13, -65, -115, 193, 140]  # node angles, degrees, CCW from +x

def art(gold=True):
    fill = "url(#g)" if gold else "#FFFFFF"
    nodes = [(C + R * math.cos(math.radians(a)), C - R * math.sin(math.radians(a))) for a in ANGLES]
    spokes = "".join(f'<line x1="{C}" y1="{C}" x2="{x:.2f}" y2="{y:.2f}"/>' for x, y in nodes)
    dots = "".join(f'<circle cx="{x:.2f}" cy="{y:.2f}" r="3.1"/>' for x, y in nodes)
    disk = f'<circle cx="{C}" cy="{C}" r="29" fill="{DISK}"/>' if gold else ""
    hole = DISK if gold else "#000000"
    return f'''<g transform="translate({C} {C}) scale({SCALE}) translate({-C} {-C})">{disk}
<g stroke="{fill}" fill="none" stroke-linecap="round">
  <circle cx="{C}" cy="{C}" r="{R}" stroke-width="1.5"/>
  <g stroke-width="1.1" opacity="0.75">{spokes}</g>
</g>
<g fill="{fill}">{dots}<circle cx="{C}" cy="{C}" r="6.4"/></g>
<circle cx="{C}" cy="{C}" r="2.5" fill="{hole}"/></g>'''

DEFS = f'''<defs><linearGradient id="g" x1="30" y1="30" x2="78" y2="78" gradientUnits="userSpaceOnUse">
<stop offset="0" stop-color="{GOLD_HI}"/><stop offset="1" stop-color="{GOLD_LO}"/></linearGradient></defs>'''

def svg(body, view="0 0 108 108", clip=None):
    return f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="{view}">{DEFS}{clip or ""}{body}</svg>'

def foreground():   return svg(art())
def monochrome():   # white shapes on transparent; hub hole cut with a mask
    body = art(gold=False).replace('<circle cx="54.0" cy="54.0" r="2.5" fill="#000000"/>', "")
    return svg(f'<mask id="m"><rect width="108" height="108" fill="#fff"/><circle cx="54" cy="54" r="{2.5 * SCALE}" fill="#000"/></mask><g mask="url(#m)">{body}</g>')
def legacy(round_=False, view="18 18 72 72"):
    bg = f'<circle cx="54" cy="54" r="36" fill="{BG}"/>' if round_ else f'<rect x="0" y="0" width="108" height="108" fill="{BG}"/>'
    return svg(bg + art(), view)

def render(src, out, size, height=None):
    os.makedirs(os.path.dirname(out), exist_ok=True)
    with tempfile.NamedTemporaryFile("w", suffix=".svg", delete=False) as f:
        f.write(src)
    subprocess.run(["rsvg-convert", "-w", str(size), "-h", str(height or size), "-o", out, f.name], check=True)
    os.unlink(f.name)

root = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
res = os.path.join(root, "android/app/src/main/res")
for d, s in {"mdpi": 1, "hdpi": 1.5, "xhdpi": 2, "xxhdpi": 3, "xxxhdpi": 4}.items():
    render(foreground(), f"{res}/drawable-{d}/ic_launcher_foreground.png", int(108 * s))
    render(monochrome(), f"{res}/drawable-{d}/ic_launcher_monochrome.png", int(108 * s))
    render(legacy(), f"{res}/mipmap-{d}/ic_launcher.png", int(48 * s))
    render(legacy(True), f"{res}/mipmap-{d}/ic_launcher_round.png", int(48 * s))
render(foreground(), f"{res}/drawable-nodpi/ic_launcher_foreground.png", 432)
render(monochrome(), f"{res}/drawable-nodpi/ic_launcher_monochrome.png", 432)
store = svg(f'<rect width="108" height="108" fill="{BG}"/>' + art(), "13 13 82 82")
render(store, f"{root}/fastlane/metadata/android/en-US/images/icon.png", 512)
render(store, f"{root}/docs/images/icon.png", 192)
open(f"{root}/art/icon.svg", "w").write(store)
# In-app brand mark next to "Downloads": the wheel alone, transparent, edge to edge.
brand = svg(art().replace(f'<circle cx="{C}" cy="{C}" r="29" fill="{DISK}"/>', "").replace(f'fill="{DISK}"/></g>', 'fill="#161513"/></g>'), "24 24 60 60")
render(brand, f"{res}/drawable-nodpi/ic_brand.png", 192)
# Android TV launcher banner, 320x180: icon tile plus the app name.
banner = f'''<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 320 180">{DEFS}
<defs><linearGradient id="bg" x1="0" y1="0" x2="0" y2="180" gradientUnits="userSpaceOnUse">
<stop offset="0" stop-color="#1A1916"/><stop offset="1" stop-color="#0F0E0C"/></linearGradient></defs>
<rect width="320" height="180" fill="url(#bg)"/>
<rect x="22" y="48" width="84" height="84" rx="10" fill="{BG}"/>
<svg x="22" y="48" width="84" height="84" viewBox="14 14 80 80">{art()}</svg>
<text x="122" y="86" font-family="sans-serif" font-weight="700" font-size="25" fill="#F2F2F2">Torrent</text>
<text x="122" y="116" font-family="sans-serif" font-weight="700" font-size="25" fill="#E0BC5A">Downloader</text>
</svg>'''
render(banner, f"{res}/drawable-xhdpi/tv_banner.png", 320, 180)
print("done")
