package org.microcore.genesis.lab;
import java.util.List;
/** Read-only driver observations; not a DTC, measurement, diagnosis or permission. */
final class HermesObservation {
 static final int VERSION=1;
 final int mask;final HermesTiming timing;final String text;
 private HermesObservation(int mask,HermesTiming timing,String text){this.mask=mask;this.timing=timing;this.text=text;}
 static HermesObservation decode(int version,int mask,String timing,String text){
  if(version!=VERSION||HermesSymptoms.clean(mask)!=mask)return null;
  HermesTiming when=HermesTiming.parse(timing);
  if(timing==null||!when.code.equals(timing))return null;
  return new HermesObservation(mask,when,HermesIntakeText.clean(text));
 }
 boolean caution(){return HermesSymptoms.caution(mask);}
 List<String> signs(){return HermesSymptoms.titles(mask);}
 List<String> topics(){return HermesSymptoms.topics(mask);}
 String signsText(){return signs().isEmpty()?"Симптомы не выбраны":String.join(" · ",signs());}
 String timingText(){return timing==HermesTiming.NOTHING?"Условия не указаны":timing.title;}
 String topicsText(){return topics().isEmpty()?"Направления проверки не выбраны":String.join(" · ",topics());}
}
