package org.microcore.genesis.lab;
import java.util.*;
final class HermesSymptomsTest{
 static void check(boolean b){if(!b)throw new AssertionError();}
 public static void main(String[] args){
  for(int mask=0;mask<(1<<HermesSymptoms.Sign.values().length);mask++){
   check(HermesSymptoms.fromCodes(HermesSymptoms.codes(mask))==mask);
   check(HermesSymptoms.titles(mask).size()==Integer.bitCount(mask));
   check(new HashSet<>(HermesSymptoms.topics(mask)).size()==HermesSymptoms.topics(mask).size());
   for(HermesSymptoms.Sign sign:HermesSymptoms.Sign.values()){
    int changed=HermesSymptoms.toggle(mask,sign);check(HermesSymptoms.has(changed,sign)!=HermesSymptoms.has(mask,sign));
    check(HermesSymptoms.toggle(changed,sign)==mask);check(sign.asset.startsWith("ms_"));
   }
  }
  check(new HashSet<>(Arrays.asList(HermesSymptoms.Sign.values())).size()==10);
  check(HermesSymptoms.clean(-1)==0&&HermesSymptoms.clean(1<<20)==0);
  check(HermesSymptoms.fromCodes(Arrays.asList("rough","rough"))==0);
  check(HermesSymptoms.fromCodes(Arrays.asList("rough","P0300"))==0);
  check(HermesSymptoms.fromCodes(Arrays.asList(1,"rough"))==0);
  check(HermesSymptoms.topics(0).isEmpty()&&!HermesSymptoms.caution(0));
  for(HermesSymptoms.Sign s:new HermesSymptoms.Sign[]{HermesSymptoms.Sign.BRAKE,HermesSymptoms.Sign.HOT,HermesSymptoms.Sign.SMOKE})check(HermesSymptoms.caution(HermesSymptoms.toggle(0,s)));
  System.out.println("HermesSymptomsTest PASS: 1024 states, toggle/restore, exact codes, no ECU inference");
 }
}
