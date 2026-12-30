#!/usr/bin/env python3
"""Draws MOMOTV's icon and banner (needs rsvg-convert). The adaptive icon's vectors
(drawable/ic_launcher_*.xml) carry the same shapes; change both together.

The mark is an M of two glass arches, one in front of the other: layers, as on a TV home screen.
"""
import pathlib
import subprocess

ROOT = pathlib.Path(__file__).resolve().parent.parent
RES = ROOT / 'app/src/main/res'

DEFS = '''<defs>
<linearGradient id="bg" x1="0" y1="0" x2="{gx}" y2="{gy}" gradientUnits="userSpaceOnUse">
<stop offset="0" stop-color="#FFB27A"/><stop offset=".55" stop-color="#FF6F7D"/><stop offset="1" stop-color="#C74FA8"/></linearGradient>
<linearGradient id="hi" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="#fff" stop-opacity=".22"/><stop offset=".5" stop-color="#fff" stop-opacity="0"/></linearGradient>
<filter id="sh" x="-30%" y="-30%" width="160%" height="160%"><feDropShadow dx="0" dy="1.6" stdDeviation="1.8" flood-color="#7A1E4B" flood-opacity=".35"/></filter>
</defs>'''
BACK = '<path d="M54,71V49.5a10,10 0 0 1 20,0V71" stroke-opacity=".62"/>'
FRONT = '<path d="M34,71V49.5a10,10 0 0 1 20,0V71" filter="url(#sh)"/>'
MARK = '<g fill="none" stroke="#fff" stroke-width="9.5" stroke-linecap="round">' + BACK + FRONT + '</g>'


def png(svg, path, width):
    path.parent.mkdir(parents=True, exist_ok=True)
    subprocess.run(['rsvg-convert', '-w', str(width), '-o', str(path)], input=svg.encode(), check=True)


def icon():
    # The square's visible part of the 108-unit adaptive canvas is the middle 72.
    return ('<svg xmlns="http://www.w3.org/2000/svg" viewBox="18 18 72 72">' + DEFS.format(gx=90, gy=90).replace('x1="0" y1="0" x2="90"', 'x1="18" y1="18" x2="90"') +
            '<rect x="18" y="18" width="72" height="72" rx="16.5" fill="url(#bg)"/><rect x="18" y="18" width="72" height="72" rx="16.5" fill="url(#hi)"/>'
            '<g transform="translate(0 -4)">' + MARK + '</g></svg>')


def banner():
    return ('<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 320 180">' + DEFS.format(gx=320, gy=180) +
            '<rect width="320" height="180" fill="url(#bg)"/><rect width="320" height="180" fill="url(#hi)"/>'
            '<g transform="translate(-4 33)">' + MARK + '</g>'
            '<text x="92" y="106" font-family="Inter Display, Inter, sans-serif" font-weight="600" font-size="43" letter-spacing="-.6" fill="#fff">MOMOTV</text></svg>')


if __name__ == '__main__':
    for density, size in dict(mdpi=48, hdpi=72, xhdpi=96, xxhdpi=144, xxxhdpi=192).items():
        png(icon(), RES / f'mipmap-{density}/ic_launcher.png', size)
    png(banner(), RES / 'drawable-xhdpi/banner.png', 640)
    png(banner(), RES / 'drawable-xxhdpi/banner.png', 960)
    png(icon(), ROOT / 'docs/brand/icon.png', 512)
    (ROOT / 'docs/brand/icon.svg').write_text(icon())
