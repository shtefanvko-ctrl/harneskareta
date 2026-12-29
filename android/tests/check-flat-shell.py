#!/usr/bin/env python3
"""Raw framebuffer + hierarchy acceptance for the owner icon-only shell."""
import re,struct,sys,xml.etree.ElementTree as E
NAMES=('Главная','Мастера','Услуги','Сообщество','Мой аккаунт')
COLORS={'brand':'b44203','graphite':'ff6b0c','ceramic':'ac5013','malachite':'0e7a58','violet':'b915bc','480':'b44203','large-font':'b44203'}
def require(ok,msg):
 if not ok:raise ValueError(msg)
def bounds(n):
 m=re.fullmatch(r'\[(\d+),(\d+)\]\[(\d+),(\d+)\]',n.get('bounds',''))
 return tuple(map(int,m.groups())) if m else None
def verify(raw,xml,density,tag):
 require(len(raw)>=12,'framebuffer header');w,h,fmt=struct.unpack_from('<III',raw)
 require((w,h) in ((320,640),(480,800)) and fmt in (1,2),'screen')
 off=len(raw)-w*h*4;require(off in (12,16) and tag in COLORS and 100<=density<=300,'frame or theme')
 dp=lambda n:int(n*density/160+0.5)
 allnodes=[n.attrib for n in E.fromstring(xml).iter('node')]
 def visible(n):
  b=bounds(n);return b and 0<=b[0]<b[2]<=w and 0<=b[1]<b[3]<=h
 nodes=[n for n in allnodes if n.get('clickable')=='true' and n.get('enabled')=='true' and visible(n)]
 def pixel(x,y):
  k=off+(y*w+x)*4;return raw[k:k+3]
 def dist(a,b):return max(abs(x-y) for x,y in zip(a,b))
 color=bytes.fromhex(COLORS[tag])
 candidates=[n for n in nodes if n.get('content-desc') in NAMES];require(candidates,'no nav')
 bottom=max(bounds(n)[3] for n in candidates)
 tabs=sorted([n for n in candidates if abs(bounds(n)[3]-bottom)<=4],key=lambda n:bounds(n)[0])
 require(tuple(n.get('content-desc') for n in tabs)==NAMES,'five nav names')
 require(sum(n.get('selected')=='true' for n in tabs)==1,'selection')
 def target(n):
  x,y,r,b=bounds(n);require(r-x>=dp(48)-2 and b-y>=dp(48)-2,('target size',n.get('content-desc')))
  return x,y,r,b
 for i,n in enumerate(tabs):
  x,y,r,b=target(n);require(not i or x>=bounds(tabs[i-1])[2],'tab overlap')
  for m in allnodes:
   bb=bounds(m)
   require(not(m.get('text','').strip() and bb and x<=bb[0]<bb[2]<=r and y<=bb[1]<bb[3]<=b),('visible caption',m.get('text')))
  mid=(x+r)//2;xs=range(mid-dp(7),mid+dp(7)+1)
  # Marker lies wholly inside lower padding and only under selected icon.
  ratios=[sum(dist(pixel(xx,yy),color)<=4 for xx in xs)/len(xs) for yy in range(b-dp(5),b-dp(2))]
  frac=max(ratios)
  require(frac>=.75 if n.get('selected')=='true' else frac<=.10,('marker',n.get('content-desc'),frac))
 labels=('Локальный профиль','Уведомления','Меню настроек','Чаты Гермеса','QR площадки')
 hits=[]
 for label in labels:
  m=[n for n in nodes if n.get('content-desc')==label]
  require(len(m)==1,('missing or duplicate control',label));hits.extend(m)
 m=[n for n in nodes if n.get('content-desc','').endswith('Выбрать или определить город')]
 require(len(m)==1,'city');hits+=m
 for i,n in enumerate(hits):
  x,y,r,b=target(n)
  for old in hits[:i]:
   a=target(old);require(r<=a[0]+1 or a[2]<=x+1 or b<=a[1]+1 or a[3]<=y+1,'overlap')
  # At rest, an unframed glyph is surrounded by one material. Sample bands
  # above/below the 26/28dp glyph; any strong sharp rim inside the hit region
  # fails. The panel outer edge itself is deliberately excluded.
  for yy in (y+dp(7),b-dp(7)):
   row=[pixel(xx,yy) for xx in range(x+dp(5),r-dp(5))]
   require(len(row)>8,'sample width')
   sharp=sum(dist(a,b)>16 for a,b in zip(row,row[1:]))
   require(sharp<=1,('separate rim or clipped edge',n.get('content-desc'),sharp))
 print('PASS actual flat shell',tag,'five icon-only tabs and selected underline; six distinct controls with quiet bands')
if __name__=='__main__':
 if len(sys.argv)!=5:raise SystemExit('usage: framebuffer xml density tag')
 verify(open(sys.argv[1],'rb').read(),open(sys.argv[2],'rb').read(),int(sys.argv[3]),sys.argv[4])
