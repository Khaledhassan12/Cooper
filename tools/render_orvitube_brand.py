#!/usr/bin/env python3
"""Generate OrviTube's original default logo without touching inherited alternate icons."""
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

mark(192,.96).save(RES/"drawable-nodpi/ic_orvitube_mark_default.png")
mark(432,.54).save(RES/"drawable-nodpi/ic_launcher_default.webp",lossless=True)
for p in RES.glob("mipmap-*/app_icon.png"):
    size=Image.open(p).size[0]
    mark(size,.92).save(p)
readme = Image.new("RGBA",(256,256),"#F8F9FB")
readme.alpha_composite(mark(256,.78))
readme.save(ROOT/".github/assets/orvitube/icon.png")
# Android TV displays this banner for the phone APK; the upstream TV app itself is not modified.
banner = Image.new("RGB",(640,360),"#151B2B")
banner.paste(mark(170,.92),(45,95),mark(170,.92))
font_path = "/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf"
font = ImageFont.truetype(font_path, 62)
draw = ImageDraw.Draw(banner)
draw.text((227,180),"OrviTube",font=font,anchor="lm",fill="#FFFFFF")
banner.save(RES/"drawable-xhdpi/orvitube_tv_banner.png")
