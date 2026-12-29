package org.microcore.genesis.lab;
final class HermesObservationTest {
 static int n;static void ok(boolean v){if(!v)throw new AssertionError("observation "+n);n++;}
 public static void main(String[] args){
  for(int mask=0;mask<1024;mask++)for(HermesTiming t:HermesTiming.values()){
   HermesObservation o=HermesObservation.decode(1,mask,t.code,"  P0300\nзаметил шум\u0000  ");
   ok(o!=null&&o.mask==mask&&o.timing==t&&o.text.equals("P0300\nзаметил шум"));
   ok(o.signs().size()==Integer.bitCount(mask)&&o.topics().equals(HermesSymptoms.topics(mask)));
   boolean caution=(mask&((1<<HermesSymptoms.Sign.BRAKE.ordinal())|(1<<HermesSymptoms.Sign.HOT.ordinal())|(1<<HermesSymptoms.Sign.SMOKE.ordinal())))!=0;
   ok(o.caution()==caution);
  }
  for(int v:new int[]{-1,0,2,Integer.MAX_VALUE})ok(HermesObservation.decode(v,0,"","") == null);
  for(int m:new int[]{-1,1024,1<<20,Integer.MAX_VALUE})ok(HermesObservation.decode(1,m,"","")==null);
  for(String t:new String[]{null,"HOT","cold ","P0300","anything"})ok(HermesObservation.decode(1,1,t,"")==null);
  ok(HermesObservation.decode(1,0,"","").signs().isEmpty());
  ok(HermesIntakeText.clean("a\u202eb\u2066c\ud800d").equals("abcd"));
  System.out.println("HermesObservationTest PASS "+n+" exact version/mask/timing, caution and bounded member observations");
 }
}
