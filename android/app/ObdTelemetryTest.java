package org.microcore.genesis.lab;
final class ObdTelemetryTest{
 static void c(boolean ok){if(!ok)throw new AssertionError();}
 public static void main(String[] args){
  ObdTelemetry t=new ObdTelemetry();
  t.append(ObdTelemetry.Channel.RPM,1,0d,ObdPilot.Kind.OK);c(t.snapshot(ObdTelemetry.Channel.RPM).get(0).value==0);
  t.append(ObdTelemetry.Channel.RPM,2,0d,ObdPilot.Kind.NO_DATA);c(t.snapshot(ObdTelemetry.Channel.RPM).get(1).value==null);
  t.append(ObdTelemetry.Channel.RPM,3,Double.NaN,ObdPilot.Kind.OK);c(t.snapshot(ObdTelemetry.Channel.RPM).get(2).status==ObdPilot.Kind.PARSE);
  for(int i=4;i<200;i++)t.append(ObdTelemetry.Channel.RPM,i,(double)i,ObdPilot.Kind.OK);
  c(t.count(ObdTelemetry.Channel.RPM)==120&&t.snapshot(ObdTelemetry.Channel.RPM).get(0).ms==80);
  c(t.count(ObdTelemetry.Channel.SPEED)==0);
  try{t.append(ObdTelemetry.Channel.RPM,199,100d,ObdPilot.Kind.OK);throw new AssertionError();}catch(IllegalArgumentException expected){}
  System.out.println("ObdTelemetryTest PASS");
 }
}
