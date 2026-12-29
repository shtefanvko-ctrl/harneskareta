package org.microcore.genesis.lab;
/** Customer observation, never an ECU reading. Stable local history/intent codes. */
enum HermesTiming {
 NOTHING("", ""), HOT("hot","На горячую"), CONSTANT("constant","Постоянно"), COLD("cold","На холодную");
 final String code,title;
 HermesTiming(String code,String title){this.code=code;this.title=title;}
 static HermesTiming parse(String code){
  for(HermesTiming value:values())if(value.code.equals(code))return value;
  return NOTHING;
 }
 static HermesTiming choose(HermesTiming current,HermesTiming next){
  return next==null||next==current?NOTHING:next;
 }
}
