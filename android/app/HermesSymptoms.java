package org.microcore.genesis.lab;

import java.util.*;
/** Observation categories chosen by the driver; never diagnostic conclusions or ECU data. */
final class HermesSymptoms {
 enum Sign {
  ROUGH("rough","Троит двигатель","ms_car","Работа двигателя"),
  START("start","Трудно запускается","ms_chip","Запуск двигателя"),
  POWER("power","Пропала тяга","ms_route","Работа двигателя"),
  HOT("hot","Перегревается","ms_activity","Охлаждение"),
  NOISE("noise","Посторонний шум","ms_chat","Источник шума"),
  WARNING("warning","Горит Check Engine","ms_bell","Индикация двигателя"),
  BRAKE("brake","Проблема с торможением","ms_tools","Тормозная система"),
  CHARGE("charge","Индикатор зарядки","ms_spark","Электропитание"),
  SMOKE("smoke","Дым или запах гари","ms_open","Источник дыма или запаха"),
  CLIMATE("climate","Печка или кондиционер","ms_grid","Климатическая система");
  final String code,title,asset,topic;
  Sign(String code,String title,String asset,String topic){this.code=code;this.title=title;this.asset=asset;this.topic=topic;}
 }
 private static final int ALLOWED=(1<<Sign.values().length)-1;
 static int clean(int mask){return mask>=0&&(mask&~ALLOWED)==0?mask:0;}
 static boolean has(int mask,Sign s){return (clean(mask)&(1<<s.ordinal()))!=0;}
 static int toggle(int mask,Sign s){return clean(mask)^(1<<s.ordinal());}
 static List<String> codes(int mask){List<String> out=new ArrayList<>();for(Sign s:Sign.values())if(has(mask,s))out.add(s.code);return Collections.unmodifiableList(out);}
 static int fromCodes(List<?> values){
  if(values==null||values.size()>Sign.values().length)return 0;
  int mask=0;for(Object value:values){if(!(value instanceof String))return 0;Sign found=null;for(Sign s:Sign.values())if(s.code.equals(value)){found=s;break;}if(found==null||has(mask,found))return 0;mask=toggle(mask,found);}
  return mask;
 }
 static boolean caution(int mask){return has(mask,Sign.BRAKE)||has(mask,Sign.HOT)||has(mask,Sign.SMOKE);}
 static List<String> titles(int mask){List<String> out=new ArrayList<>();for(Sign s:Sign.values())if(has(mask,s))out.add(s.title);return Collections.unmodifiableList(out);}
 static List<String> topics(int mask){Set<String> out=new LinkedHashSet<>();for(Sign s:Sign.values())if(has(mask,s))out.add(s.topic);return Collections.unmodifiableList(new ArrayList<>(out));}
 private HermesSymptoms(){}
}
