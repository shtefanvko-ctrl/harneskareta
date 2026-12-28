"""Hosted emulator font ink mask proof; no font metadata or app preference substituted."""
import sys,struct,re,hashlib,xml.etree.ElementTree as E
from pathlib import Path

def need(value,reason):
    if not value:raise RuntimeError(reason)

def price_band_spans(mask, width):
    # Glyph rows: separated by blank rows; join accents/antialias gaps up to
    # four pixels. Price is deliberately its own full line at this viewport.
    bands=[]
    current=[]
    for y in range(len(mask)//width):
        ink=[x for x in range(width) if mask[y*width+x]]
        if len(ink)<3:continue
        if current and y-current[-1][0]>5:
            bands.append(current);current=[]
        current.append((y,ink))
    if current:bands.append(current)
    return [max(xs[-1] for _,xs in band)-min(xs[0] for _,xs in band)+1 for band in bands]

def check_price_line(mask,width):
    spans=price_band_spans(mask,width)
    need(len(spans)==4 and spans[2]>=60,f'price line wraps or currency orphaned: {spans}')

def fingerprint(raw_path,xml_path):
    raw=Path(raw_path).read_bytes();need(len(raw)>=12,'framebuffer header')
    w,h,fmt=struct.unpack_from('<III',raw);off=len(raw)-w*h*4
    need((w,h)==(320,800) and fmt in (1,2) and off in (12,16),f'invalid raw {w} {h} {fmt} {off}')
    nodes=[n.attrib for n in E.parse(xml_path).getroot().iter('node')]
    matches=[n for n in nodes if 'Предпросмотр' in n.get('text','') and 'Қызмет көрсету' in n.get('text','')]
    need(len(matches)==1,'preview text absent or duplicated')
    bounds=re.fullmatch(r'\[(\d+),(\d+)\]\[(\d+),(\d+)\]',matches[0]['bounds'])
    need(bounds is not None,'invalid preview bounds')
    x,y,r,b=map(int,bounds.groups());need(0<=x<r<=w and 0<=y<b<=h and r-x>=150 and b-y>=60,'preview clipped')
    def pix(xx,yy):
        i=off+(yy*w+xx)*4;return raw[i:i+3]
    # Brand screenshot previews use pale card background and graphite text.
    # Sample the inner top before the first line; avoid corners, separators and outer shadow.
    inner_bg=pix((x+r)//2,y+3)
    need(min(inner_bg)>=150,'unexpected preview background in brand test')
    mask=bytearray()
    # Normalize by view origin (not page position), ignore antialiased fringe and shadow.
    for yy in range(y+5,b-5):
        for xx in range(x+6,r-6):
            rgb=pix(xx,yy)
            if max(rgb)<=130 and max(inner_bg)-min(rgb)>=55:
                mask.append(1)
            else:mask.append(0)
    need(sum(mask)>=90,'insufficient real dark glyph ink')
    check_price_line(mask,r-x-12)
    return hashlib.sha256(struct.pack('<II',r-x,b-y)+mask).hexdigest(),sum(mask)

if __name__=='__main__':
    pairs=sys.argv[1:]
    need(len(pairs)>=4 and len(pairs)%2==0,'raw+xml pairs required')
    values=[fingerprint(*pairs[i:i+2]) for i in range(0,len(pairs),2)]
    need(len(set(v[0] for v in values))==len(values),f'identical fallback preview masks: {values}')
    print('PASS distinct actual preview glyph masks',values)
