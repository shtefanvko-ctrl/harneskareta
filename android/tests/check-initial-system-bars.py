#!/usr/bin/env python3
"""API35 real 320x640 pinned fixture, initial intro and access system bars."""
import struct,sys
from pathlib import Path
from collections import Counter
def require(ok,msg):
 if not ok:raise ValueError(msg)
def lum(rgb):
 a=[v/255 for v in rgb];return sum(x*y for x,y in zip([v/12.92 if v<=.04045 else ((v+.055)/1.055)**2.4 for v in a],(.2126,.7152,.0722)))
def contrast(a,b):
 x,y=sorted((lum(a),lum(b)));return (y+.05)/(x+.05)
def verify(raw):
 require(len(raw)>=12,'raw header');w,h,fmt=struct.unpack_from('<III',raw);off=len(raw)-w*h*4
 require((w,h)==(320,640) and fmt in (1,2) and off in (12,16),'raw format')
 def pix(x,y):
  i=off+(y*w+x)*4;return raw[i:i+3]
 navbg=pix(160,600);ratios=[contrast(navbg,pix(x,616)) for x in (70,160,250)]
 require(min(ratios)>=3,('initial navigation contrast',ratios))
 # Status bar glyphs vary with the clock; a flat center sample identifies
 # its background, and actual contrasting ink in both clock and right cluster
 # proves neither disappears. Require 12 high-contrast foreground pixels.
 bg=Counter(pix(x,y) for x in range(140,180) for y in range(5,20)).most_common(1)[0][0]
 for name,xs in [('clock',range(12,100)),('status icons',range(240,315))]:
  count=sum(contrast(bg,pix(x,y))>=3 for x in xs for y in range(4,22))
  require(count>=12,('initial status contrast',name,count))
 print('PASS initial system bars actual pixels', [round(v,2) for v in ratios])
if __name__=='__main__':verify(Path(sys.argv[1]).read_bytes())
