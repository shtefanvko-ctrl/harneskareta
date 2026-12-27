#!/usr/bin/env python3
"""Require a translated, still visible QR glyph during each actual drag.
A binary visible/hidden panel cannot pass using just endpoint captures.
Raw RGBA screenshots avoid lossy image conversion; no template asset required.
"""
import re,struct,sys,zlib,xml.etree.ElementTree as E
from statistics import median

def require(ok,msg):
    if not ok: raise ValueError(msg)
def frame(data):
    require(len(data)>=12,'frame header')
    w,h,fmt=struct.unpack_from('<III',data)
    off=len(data)-w*h*4
    require((w,h) in ((320,640),(480,800)) and fmt in (1,2) and off in (12,16),'frame size')
    return w,h,lambda x,y: data[off+4*(y*w+x):off+4*(y*w+x)+3]
def box(node):
    m=re.fullmatch(r'\[(\d+),(\d+)\]\[(\d+),(\d+)\]',node.get('bounds',''))
    require(m is not None,'bounds')
    return tuple(map(int,m.groups()))
def verify(ref,xml,up,down,density):
    require(100<=density<=300,'density')
    dp=lambda n:max(1,round(n*density/160))
    w,h,px=frame(ref)
    nodes=[n.attrib for n in E.fromstring(xml).iter('node') if n.get('clickable')=='true' and n.get('enabled')=='true']
    def target(name):
        hits=[n for n in nodes if n.get('content-desc')==name]
        require(len(hits)==1,('unique',name));return box(hits[0])
    l,t,r,b=target('QR площадки')
    head=target('Меню настроек')
    require(b>t and r>l and t>=head[3] and r<=w and b<=h,'QR must be below masthead')
    mx,my=(l+r)//2,(t+b)//2
    # Central patch contains the QR icon itself, not rounded parent or text.
    radius=dp(13)
    points=[(x,y,px(x,y)) for y in range(my-radius,my+radius+1) for x in range(mx-radius,mx+radius+1)]
    bg=tuple(median([c[i] for _,_,c in points]) for i in range(3))
    dist=lambda a,b:max(abs(x-y) for x,y in zip(a,b))
    require(sum(dist(c,bg)>=32 for _,_,c in points)>=dp(5)*dp(5),'reference glyph contrast')
    top=head[3]+dp(4)
    maxshift=min(dp(140),my+radius-top)
    require(maxshift>=dp(8),'visible motion range')
    # Compare both foreground and background below the fixed masthead; a
    # partial glyph can be clipped by the reveal edge during a drag.
    def match(data):
        fw,fh,cur=frame(data);require((fw,fh)==(w,h),'motion frame dimensions')
        # Fixed menu icon center should remain in the same place.
        hx,hy=(head[0]+head[2])//2,(head[1]+head[3])//2
        header=[(x,y) for y in range(hy-dp(9),hy+dp(9)+1) for x in range(hx-dp(9),hx+dp(9)+1)]
        require(sum(dist(px(x,y),cur(x,y))<=8 for x,y in header)>=len(header)*.94,'masthead moved')
        scores=[]
        for shift in range(0,maxshift+1):
            visible=[(x,y,c) for x,y,c in points if y-shift>=top]
            fg=[(x,y,c) for x,y,c in visible if dist(c,bg)>=32]
            if len(fg)<dp(5)*dp(5) or len(visible)-len(fg)<dp(5)*dp(5):continue
            all_score=sum(dist(c,cur(x,y-shift))<=10 for x,y,c in visible)/len(visible)
            fg_score=sum(dist(c,cur(x,y-shift))<=10 for x,y,c in fg)/len(fg)
            if all_score>=.88 and fg_score>=.85:scores.append((min(all_score,fg_score),shift))
        if not scores:return None
        best=max(scores)
        # Stationary is never motion, even if a second accidental alignment scores.
        if any(s>=best[0]-.025 and shift<dp(5) for s,shift in scores):return 0
        return best[1]
    for tag,series in (('up',up),('down',down)):
        hits=[match(x) for x in series]
        require(any(v is not None and v>=dp(5) for v in hits),('no translated visible QR glyph during '+tag,hits))
        print('PASS actual translated QR glyph',tag,hits)
def png(data):
    w,h,px=frame(data)
    # Produce an exact lossless screenshot from the sampled raw pixels.
    def chunk(tag,payload):
        return struct.pack('>I',len(payload))+tag+payload+struct.pack('>I',zlib.crc32(tag+payload)&0xffffffff)
    rows=b''.join(b'\x00'+b''.join(px(x,y) for x in range(w)) for y in range(h))
    return b'\x89PNG\r\n\x1a\n'+chunk(b'IHDR',struct.pack('>IIBBBBB',w,h,8,2,0,0,0))+chunk(b'IDAT',zlib.compress(rows))+chunk(b'IEND',b'')
if __name__=='__main__':
    if len(sys.argv)==4 and sys.argv[1]=='--png':
        open(sys.argv[3],'wb').write(png(open(sys.argv[2],'rb').read()))
        raise SystemExit(0)
    if len(sys.argv) not in (8,16):raise SystemExit('usage: ref xml up1..up6 down1..down6 density (or legacy 2+2)')
    count=(len(sys.argv)-4)//2
    ref,xml=[open(p,'rb').read() for p in sys.argv[1:3]]
    up=[open(p,'rb').read() for p in sys.argv[3:3+count]]
    down=[open(p,'rb').read() for p in sys.argv[3+count:-1]]
    verify(ref,xml,up,down,int(sys.argv[-1]))
