#!/usr/bin/env python3
"""Compare unchanged fixed catalog title/subtitle pixels across a real scroll."""
import re, struct, sys
import xml.etree.ElementTree as ET
from pathlib import Path
LABELS=('Каталоги','Архив и открытые данные')
RECT=re.compile(r'\[(\d+),(\d+)\]\[(\d+),(\d+)\]')

def load(xml, raw):
    data=Path(raw).read_bytes()
    if len(data)<16:raise ValueError('short screenshot')
    w,h,fmt=struct.unpack_from('<III',data)
    if not(1<=w<=4096 and 1<=h<=4096 and fmt in (1,2)):raise ValueError('unsupported raw screenshot')
    off=len(data)-w*h*4
    if off not in (12,16):raise ValueError('invalid pixel framing')
    nodes=list(ET.parse(xml).getroot().iter('node'));parts=[]
    for label in LABELS:
        found=[n for n in nodes if n.get('text')==label]
        if len(found)!=1:raise ValueError('missing/duplicate fixed title: '+label)
        m=RECT.fullmatch(found[0].get('bounds',''))
        if m is None:raise ValueError('bad fixed title bounds')
        x,y,r,b=map(int,m.groups())
        if not(0<=x<r<=w and 0<=y<b<=h and r-x>=48 and b-y>=12):raise ValueError('clipped fixed title: '+label)
        rgb=bytearray()
        for yy in range(y,b):
            for xx in range(x,r):
                i=off+(yy*w+xx)*4;rgb.extend(data[i:i+3])
        parts.append(((x,y,r,b),bytes(rgb)))
    a,b=parts[0][0],parts[1][0]
    if a[3]>b[1]:raise ValueError('title and subtitle overlap')
    return w,h,parts

def compare(before,after):
    if before[:2]!=after[:2]:raise ValueError('viewport changed during comparison')
    offsets=[]
    for (a,old),(b,new),name in zip(before[2],after[2],LABELS):
        if (a[0],a[2],a[3]-a[1])!=(b[0],b[2],b[3]-b[1]):raise ValueError('fixed title changed shape: '+name)
        offsets.append(b[1]-a[1])
        # Ignore a channel difference <= 2 to allow screenshot quantization;
        # no more than 0.5% of the title rectangle may change. Text or another
        # card overpainting even a narrow stripe of the title must fail.
        pixels=len(old)//3
        changed=sum(any(abs(old[i+j]-new[i+j])>2 for j in range(3)) for i in range(0,len(old),3))
        if changed*200>pixels:raise ValueError(f'fixed title overpainted: {name}, {changed}/{pixels} pixels')
        print(f'{name}: {changed}/{pixels} pixels changed')
    if offsets[0]!=offsets[1]:raise ValueError('fixed title/subtitle moved independently')

if __name__=='__main__':
    if len(sys.argv)!=5:raise SystemExit('usage: before.xml before.raw after.xml after.raw')
    try:compare(load(*sys.argv[1:3]),load(*sys.argv[3:5]))
    except (ValueError,ET.ParseError,OSError) as e:raise SystemExit(str(e))
    print('PASS fixed catalog title and subtitle unchanged across scroll')
