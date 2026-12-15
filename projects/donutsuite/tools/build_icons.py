#!/usr/bin/env python3
"""Regenerate the DonutSuite line-icon atlas from consistent 24-unit SVG glyphs.

The generated PNG is built into the public host resources. Runtime has no image
processing dependency; Pillow and CairoSVG are only needed to rebuild the asset.
"""
import io
from pathlib import Path
from PIL import Image
import cairosvg

GEOMETRY = {
    "DONUT": '<circle cx="12" cy="12" r="9"/><circle cx="12" cy="12" r="3.8"/><path d="M6.7 5.2c1.4-1 3.1-1.6 5.3-1.6M17.8 6.1c.8.8 1.4 1.5 1.8 2.5"/>',
    "GRID": '<rect x="3.5" y="3.5" width="7" height="7" rx="1.4"/><rect x="13.5" y="3.5" width="7" height="7" rx="1.4"/><rect x="3.5" y="13.5" width="7" height="7" rx="1.4"/><rect x="13.5" y="13.5" width="7" height="7" rx="1.4"/>',
    "RADAR": '<circle cx="12" cy="12" r="8.5"/><circle cx="12" cy="12" r="2.2"/><path d="M12 12l5.1-5.1M12 3.5v2.1M3.5 12h2.1M18.4 12h2.1M12 18.4v2.1"/>',
    "EYE": '<path d="M2.5 12s3.3-6.4 9.5-6.4 9.5 6.4 9.5 6.4-3.3 6.4-9.5 6.4S2.5 12 2.5 12z"/><circle cx="12" cy="12" r="2.8"/>',
    "COINS": '<circle cx="8" cy="16" r="5"/><path d="M11.2 4.5a5 5 0 0 1 0 9.9M11.2 4.5A5 5 0 0 1 16 8c.5 1.5.3 2.9-.4 4M8 14.4v3.2M6.7 15.1c.7-.6 2.7-.4 2.7.7 0 1.4-2.7 1-2.7 2"/>',
    "PICKAXE": '<path d="M7.1 4.7c4.6-2.5 10.3-1 13.3 2.1-6.4-1.1-10.3 1.4-12.7 4.6"/><path d="M12.4 8.8 5.2 20.2M4 20.8l2.8 1.1"/><path d="M5.2 8.2 8.7 12"/>',
    "ROBOT": '<rect x="4" y="7" width="16" height="13" rx="3"/><path d="M12 3v4M9.5 3h5M8.5 20v1M15.5 20v1M4 12H2.5M20 12h1.5"/><circle cx="9" cy="13" r="1" fill="currentColor" stroke="none"/><circle cx="15" cy="13" r="1" fill="currentColor" stroke="none"/><path d="M10 16.5h4"/>',
    "WRENCH": '<path d="M14.5 4.2a6.3 6.3 0 0 0-6 8.3l-5.4 5.4a2 2 0 0 0 2.9 2.9l5.4-5.4a6.3 6.3 0 0 0 8.3-6L16.1 13l-3.1-3.1 3.5-3.5z"/>',
    "STAR": '<path d="m12 2.8 2.8 5.8 6.4.9-4.6 4.5 1.1 6.3-5.7-3-5.7 3 1.1-6.3-4.6-4.5 6.4-.9z"/>',
    "STAR_FILLED": '<path d="m12 2.8 2.8 5.8 6.4.9-4.6 4.5 1.1 6.3-5.7-3-5.7 3 1.1-6.3-4.6-4.5 6.4-.9z" fill="currentColor" stroke="currentColor"/>',
    "SEARCH": '<circle cx="10.8" cy="10.8" r="6.7"/><path d="m16 16 4.5 4.5"/>',
    "SLIDERS": '<path d="M4 6h7M16 6h4M4 12h3M12 12h8M4 18h10M19 18h1"/><circle cx="13.5" cy="6" r="2.5"/><circle cx="9.5" cy="12" r="2.5"/><circle cx="16.5" cy="18" r="2.5"/>',
    "X": '<path d="m5 5 14 14M19 5 5 19"/>',
    "CHEVRON_DOWN": '<path d="m6 9 6 6 6-6"/>',
    "CHEVRON_RIGHT": '<path d="m9 6 6 6-6 6"/>',
    "CHEVRON_UP": '<path d="m6 15 6-6 6 6"/>',
    "ARROW_LEFT": '<path d="m12 5-7 7 7 7M5 12h15"/>',
    "KEYBOARD": '<rect x="2.5" y="5.5" width="19" height="13" rx="2"/><path d="M6.5 9h.2M10.5 9h.2M14.5 9h.2M18 9h.2M6.5 12h.2M10.5 12h.2M14.5 12h.2M18 12h.2M7.5 15.5h9"/>',
    "LAYERS": '<path d="m12 3 9 5.4L12 14 3 8.4zM3 12l9 5.4 9-5.4M3 16l9 5.2 9-5.2"/>',
    "BOLT": '<path d="m13.5 2.5-9 11.1H11l-.5 8L20 10.2h-6.8z"/>',
    "CHECK": '<path d="m4.5 12.5 5.1 5.1L20 7"/>',
    "ALERT": '<circle cx="12" cy="12" r="9"/><path d="M12 7.5v5.5"/><circle cx="12" cy="16.8" r=".6" fill="currentColor" stroke="none"/>',
    "PAUSE": '<rect x="6" y="4" width="4" height="16" rx="1"/><rect x="14" y="4" width="4" height="16" rx="1"/>',
    "ACTIVITY": '<path d="M2.5 12h5l3-7 3.1 14 3-7h5"/>',
}
COLS, CELL, SYMBOL = 8, 48, 36
COLORS = ("#9aa5b5", "#6aa8ff", "#eef3f9", "#596372")
ROWS = (len(GEOMETRY)+COLS-1)//COLS

def main():
    out = Path(__file__).resolve().parents[1] / 'src/main/resources/assets/donutsuite/textures/gui/suite_icons.png'
    atlas = Image.new('RGBA', (COLS*CELL, len(COLORS)*ROWS*CELL), (0,0,0,0))
    for tone, color in enumerate(COLORS):
        for index, content in enumerate(GEOMETRY.values()):
            svg = f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 24 24" color="{color}"><g fill="none" stroke="{color}" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round">{content}</g></svg>'
            im = Image.open(io.BytesIO(cairosvg.svg2png(bytestring=svg.encode(),output_width=SYMBOL,output_height=SYMBOL))).convert('RGBA')
            x = index%COLS*CELL+(CELL-SYMBOL)//2
            y = (tone*ROWS+index//COLS)*CELL+(CELL-SYMBOL)//2
            atlas.alpha_composite(im, (x,y))
    out.parent.mkdir(parents=True,exist_ok=True)
    atlas.save(out,optimize=True)
    print("Generated",out,"glyphs:",len(GEOMETRY))

if __name__ == '__main__': main()
