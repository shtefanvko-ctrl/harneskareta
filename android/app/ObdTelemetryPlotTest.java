package org.microcore.genesis.lab;
final class ObdTelemetryPlotTest {
 static void check(boolean b){if(!b)throw new AssertionError();}
 public static void main(String[]a){
  ObdTelemetry t=new ObdTelemetry();ObdTelemetry.Channel c=ObdTelemetry.Channel.SPEED;
  check(!ObdTelemetryPlot.project(t.snapshot(c)).hasData);
  t.append(c,1,null,ObdPilot.Kind.NO_DATA);check(!ObdTelemetryPlot.project(t.snapshot(c)).hasData);
  t.append(c,2,0d,ObdPilot.Kind.OK);t.append(c,3,null,ObdPilot.Kind.CONNECTION);t.append(c,4,100d,ObdPilot.Kind.OK);
  ObdTelemetryPlot.Plot p=ObdTelemetryPlot.project(t.snapshot(c));
  check(p.hasData&&p.points.size()==4&&p.low<0&&p.high>100&&!p.points.get(0).valid&&!p.points.get(2).valid&&p.points.get(1).valid&&p.points.get(3).valid);
  for(ObdTelemetryPlot.Point x:p.points)if(x.valid)check(x.x>=0&&x.x<=1&&x.y>=0&&x.y<=1);
  ObdTelemetry v=new ObdTelemetry();v.append(c,4,0d,ObdPilot.Kind.OK);p=ObdTelemetryPlot.project(v.snapshot(c));check(p.hasData&&Float.isFinite(p.points.get(0).y));
  System.out.println("ObdTelemetryPlotTest PASS");
 }
}
