#!/usr/bin/env python3
"""Fail-closed exact XML gate for synthetic profession routing, no external data."""
import re,sys,xml.etree.ElementTree as ET
TERMS={
 "auto":("Автомеханик","Диагност","Автоэлектрик","Моторист"),
 "home":("Сантехник","Электрик","Плотник","Маляр"),
 "device":("Мастер по ремонту компьютеров","Мастер по ремонту телефонов","Мастер по ремонту бытовой техники"),
}
TABS=("Главная","Мастера","Услуги","Сообщество","Мой аккаунт")
def require(flag,reason):
 if not flag:raise SystemExit(reason)
def rect(n):
 m=re.fullmatch(r'\[(\d+),(\d+)\]\[(\d+),(\d+)\]',n.get("bounds",""))
 require(m is not None,"malformed bounds")
 x,y,r,b=map(int,m.groups());require(r>x and b>y,"empty bounds")
 return x,y,r,b
def gate(path,domain,term,stage):
 require(domain in TERMS and term in TERMS[domain] and stage in ("picker","search"),"invalid expected route")
 nodes=[n.attrib for n in ET.parse(path).getroot().iter("node")]
 active=[n for n in nodes if n.get("clickable")=="true" and n.get("enabled")=="true"]
 nav=[rect(n) for n in active if n.get("content-desc") in TABS]
 require(len(nav)==5,"five lower tabs required")
 backs=[n for n in active if n.get("content-desc")=="Назад"]
 require(len(backs)==1,"one Back required")
 x,y,r,b=rect(backs[0]);require(r-x>=48 and b-y>=48 and 0<=min(t[1] for t in nav)-b<=20,"Back geometry")
 if stage=="picker":
  rows=[n for n in active if n.get("content-desc","").startswith("Найти: ")]
  names=[n["content-desc"][7:] for n in rows]
  require(names and len(names)==len(set(names)) and all(n in TERMS[domain] for n in names),"foreign, duplicate or missing profession")
  target=[n for n in rows if n["content-desc"]=="Найти: "+term]
  require(len(target)==1,"selected profession not visible")
  tx,ty,tr,tb=rect(target[0]);require(tr-tx>=48 and tb-ty>=48 and tb<=y,"profession target clipped/overlapping Back")
  require(not any(n.get("class")=="android.widget.EditText" for n in nodes),"picker masquerades as search")
 else:
  fields=[n for n in nodes if n.get("class")=="android.widget.EditText"]
  require(len(fields)==1 and fields[0].get("text")==term and fields[0].get("content-desc")=="Поиск мастера","search exact term lost")
  fx,fy,fr,fb=rect(fields[0]);require(fr-fx>=48 and fb-fy>=48 and fb<=y,"search field clipped/overlapping Back")
  require(not any(n.get("content-desc","").startswith("Найти: ") for n in active),"picker left attached to search")
 print("PASS actual profession",domain,stage)
if __name__=="__main__":
 require(len(sys.argv)==5,"usage: XML domain term stage")
 gate(*sys.argv[1:])
