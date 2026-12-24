package org.microcore.genesis.lab;
import java.util.*;
/** Bounded monotonic-time telemetry with explicit gaps and no fabricated zeros. */
final class ObdTelemetry {
 enum Channel {
  RPM("Обороты","об/мин"), SPEED("Скорость","км/ч"), COOLANT("Охлаждающая жидкость","°C"), LOAD("Нагрузка","%"), VOLTAGE("Напряжение","В");
  final String title,unit;Channel(String t,String u){title=t;unit=u;}
 }
 static final class Sample{
  final long ms;final Double value;final ObdPilot.Kind status;
  Sample(long ms,Double value,ObdPilot.Kind status){this.ms=ms;this.status=Objects.requireNonNull(status);this.value=status==ObdPilot.Kind.OK&&value!=null&&Double.isFinite(value)?value:null;}
 }
 static final int MAX=120;
 private final EnumMap<Channel,ArrayDeque<Sample>> series=new EnumMap<>(Channel.class);
 synchronized void append(Channel c,long ms,Double value,ObdPilot.Kind s){
  if(ms<0)throw new IllegalArgumentException("time");ArrayDeque<Sample> q=series.get(c);if(q==null){q=new ArrayDeque<>();series.put(c,q);}
  if(!q.isEmpty()&&q.peekLast().ms>=ms)throw new IllegalArgumentException("non-monotonic sample");
  if(s==ObdPilot.Kind.OK&&(value==null||!Double.isFinite(value)))s=ObdPilot.Kind.PARSE;
  q.addLast(new Sample(ms,value,s));while(q.size()>MAX)q.removeFirst();
 }
 synchronized List<Sample> snapshot(Channel c){ArrayDeque<Sample> q=series.get(c);return q==null?Collections.emptyList():Collections.unmodifiableList(new ArrayList<>(q));}
 synchronized int count(Channel c){ArrayDeque<Sample> q=series.get(c);return q==null?0:q.size();}
}
