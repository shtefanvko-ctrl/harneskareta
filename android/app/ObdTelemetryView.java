package org.microcore.genesis.lab;
import android.content.Context;import android.graphics.*;import android.view.View;import java.util.*;
import static org.microcore.genesis.lab.HomeStyle.*;
/** One graph; no synthetic readings, and no joins across missing data. */
final class ObdTelemetryView extends View {
 private final Paint pen=new Paint(Paint.ANTI_ALIAS_FLAG);
 private final int paper,ink,muted,axis,trace;
 private List<ObdTelemetry.Sample> samples=Collections.emptyList();
 private ObdTelemetry.Channel channel=ObdTelemetry.Channel.RPM;
 ObdTelemetryView(Context c){super(c);ThemePalette palette=ThemeStore.palette(c);paper=palette.paper;ink=palette.ink;muted=palette.muted;axis=ThemeStore.current(c)==ThemePalette.Theme.BRAND?BORDER:palette.muted;trace=palette.accentText;setContentDescription("Показания OBD-II");}
 void show(ObdTelemetry.Channel ch,List<ObdTelemetry.Sample> items){channel=ch;samples=new ArrayList<>(items);ObdTelemetry.Sample last=items.isEmpty()?null:items.get(items.size()-1);setContentDescription(ch.title+(last==null||last.value==null?": нет актуального показания":": "+ObdDecode.format(last.value)+" "+ch.unit));invalidate();}
 @Override protected void onDraw(Canvas g){super.onDraw(g);float scale=getResources().getDisplayMetrics().density;float left=12*scale,right=getWidth()-12*scale,top=32*scale,bottom=getHeight()-24*scale;g.drawColor(paper);pen.setTextSize(14*scale);pen.setColor(ink);
  g.drawText(channel.title+" · "+channel.unit,left,20*scale,pen);
  ObdTelemetryPlot.Plot p=ObdTelemetryPlot.project(samples);
  if(!p.hasData||right<=left||bottom<=top){pen.setColor(muted);g.drawText("Нет подтверждённых показаний",left,54*scale,pen);return;}
  pen.setColor(axis);pen.setStrokeWidth(scale);g.drawLine(left,bottom,right,bottom,pen);g.drawLine(left,top,left,bottom,pen);
  pen.setColor(ink);pen.setTextSize(11*scale);g.drawText(ObdDecode.format(p.high),left,top+12*scale,pen);g.drawText(ObdDecode.format(p.low),left,bottom-4*scale,pen);
  pen.setColor(trace);pen.setStrokeWidth(2*scale);ObdTelemetryPlot.Point last=null;for(ObdTelemetryPlot.Point x:p.points){if(!x.valid){last=null;continue;}float px=left+x.x*(right-left),py=bottom-x.y*(bottom-top);g.drawCircle(px,py,2.3f*scale,pen);if(last!=null)g.drawLine(left+last.x*(right-left),bottom-last.y*(bottom-top),px,py,pen);last=x;}
  pen.setTextSize(11*scale);pen.setColor(muted);long elapsed=samples.get(samples.size()-1).ms-samples.get(0).ms;g.drawText("Последние "+(elapsed/1000)+" с · пропуски не заполнены",left,getHeight()-7*scale,pen);
 }
}
