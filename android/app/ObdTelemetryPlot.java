package org.microcore.genesis.lab;
import java.util.*;
/** Project real readings only. Null samples break the plotted line. */
final class ObdTelemetryPlot {
 static final class Point {final float x,y;final boolean valid;Point(float x,float y,boolean valid){this.x=x;this.y=y;this.valid=valid;}}
 static final class Plot {final double low,high;final List<Point> points;final boolean hasData;Plot(double low,double high,List<Point> p,boolean d){this.low=low;this.high=high;points=p;hasData=d;}}
 static Plot project(List<ObdTelemetry.Sample> samples){
  if(samples.isEmpty())return new Plot(0,0,Collections.emptyList(),false);
  double low=Double.POSITIVE_INFINITY,high=Double.NEGATIVE_INFINITY;
  for(ObdTelemetry.Sample s:samples)if(s.value!=null&&Double.isFinite(s.value)){low=Math.min(low,s.value);high=Math.max(high,s.value);}
  if(!Double.isFinite(low)||!Double.isFinite(high))return new Plot(0,0,Collections.emptyList(),false);
  double range=high-low;if(range==0){double pad=Math.max(1,Math.abs(low)*0.05);low-=pad;high+=pad;}else{double pad=range*.1;low-=pad;high+=pad;}
  long begin=samples.get(0).ms,end=samples.get(samples.size()-1).ms;
  ArrayList<Point> out=new ArrayList<>();
  for(ObdTelemetry.Sample s:samples){float x=end==begin?0.5f:(float)((double)(s.ms-begin)/(end-begin));boolean v=s.value!=null&&Double.isFinite(s.value);float y=v?(float)((s.value-low)/(high-low)):Float.NaN;out.add(new Point(x,y,v));}
  return new Plot(low,high,Collections.unmodifiableList(out),true);
 }
}
