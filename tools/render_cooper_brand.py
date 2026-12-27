#!/usr/bin/env python3
"""Generate Cooper's original default logo without touching inherited alternate icons."""
from pathlib import Path
from PIL import Image, ImageDraw, ImageFont

ROOT = Path(__file__).resolve().parents[1]
RES = ROOT / "mobile/src/stmobile/res"
AA = 4

def mark(size, ratio):
    n = size * AA
    im = Image.new("RGBA", (n, n))
    d = ImageDraw.Draw(im)
    r = n * ratio / 2
    c = n / 2
    # A dark circular badge, coral O, and white play glyph.
    d.ellipse((c-r,c-r,c+r,c+r), fill="#151B2B")
    d.ellipse((c-r*.85,c-r*.85,c+r*.85,c+r*.85), fill="#F04C4F")
    d.ellipse((c-r*.61,c-r*.61,c+r*.61,c+r*.61), fill="#151B2B")
    d.polygon([(c-r*.20,c-r*.39),(c-r*.20,c+r*.39),(c+r*.43,c)],fill="#FFFFFF")
    return im.resize((size,size), Image.Resampling.LANCZOS)

mark(192,.96).save(RES/"drawable-nodpi/ic_cooper_mark_default.png")
mark(432,.54).save(RES/"drawable-nodpi/ic_launcher_default.webp",lossless=True)
for p in RES.glob("mipmap-*/app_icon.png"):
    size=Image.open(p).size[0]
    mark(size,.92).save(p)
readme = Image.new("RGBA",(256,256),"#F8F9FB")
readme.alpha_composite(mark(256,.78))
readme.save(ROOT/".github/assets/cooper/icon.png")
# Android TV displays this banner for the phone APK; the upstream TV app itself is not modified.
# The same lockup the app wears everywhere: the ring mark, then the wordmark in the app's own
# Google Sans Bold, both centred on the 640x360 tile.
banner = Image.new("RGB",(640,360),"#151B2B")
MARK = 166                                  # ring reads ~130 px, as the old banner's did
RING = MARK*.92*.85                         # the ring's diameter inside the mark
GAP = 36                                    # clear space between ring and wordmark
art = mark(MARK,.92)
font = ImageFont.truetype(str(RES/"font/google_sans_bold.ttf"), 66)
draw = ImageDraw.Draw(banner)
left, top, right, bottom = draw.textbbox((0,0),"Cooper",font=font)
x = round((banner.width - (RING + GAP + right - left))/2)
banner.paste(art,(round(x - (MARK - RING)/2), 180 - MARK//2), art)
cap = draw.textbbox((0,0),"C",font=font)
draw.text((round(x + RING + GAP - left), round(180 - (cap[1] + cap[3])/2)),"Cooper",font=font,fill="#FFFFFF")
banner.save(RES/"drawable-xhdpi/cooper_tv_banner.png")
