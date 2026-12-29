package org.microcore.genesis.lab;

import android.app.Activity;
import android.view.Gravity;
import android.view.View;
import android.widget.*;
import java.util.function.IntConsumer;
import java.util.function.Consumer;
import static org.microcore.genesis.lab.HomeStyle.*;

/** A single full-width local observation section. Public licensed vector placeholders; owner artwork is excluded from this candidate. */
final class HermesSymptomsPane {
 private final Activity host;
 private final LinearLayout root,grid;
 private final TextView count,topics,caution;
 private final IntConsumer changed;
 private final java.util.EnumMap<HermesSymptoms.Sign,ImageView> images=new java.util.EnumMap<>(HermesSymptoms.Sign.class);
 private final java.util.EnumMap<HermesSymptoms.Sign,LinearLayout> buttons=new java.util.EnumMap<>(HermesSymptoms.Sign.class);
 private int mask;
 private HermesTiming timing;
 private final Consumer<HermesTiming> timingChanged;
 private final java.util.EnumMap<HermesTiming,TextView> timingButtons=new java.util.EnumMap<>(HermesTiming.class);
 HermesSymptomsPane(Activity host,int selected,HermesTiming initialTiming,IntConsumer changed,Consumer<HermesTiming> timingChanged){
  this.host=host;this.mask=HermesSymptoms.clean(selected);this.changed=changed;this.timing=initialTiming==null?HermesTiming.NOTHING:initialTiming;this.timingChanged=timingChanged;
  root=new LinearLayout(host);root.setOrientation(LinearLayout.VERTICAL);root.setClipChildren(false);root.setClipToPadding(false);pad(root,12,10);DashboardSurface.card(root,FlatContentTokens.PANEL_RADIUS_DP,false);
  TextView header=label(host,"Что замечаешь?",18,INK,true);header.setAccessibilityHeading(true);add(root,header,0);
  add(root,label(host,"Отметь признаки, которые заметил. Это не показания ЭБУ и не диагноз.",13,MUTED,false),4);
  count=label(host,"",13,INK,true);add(root,count,8);
  caution=label(host,"При проблемах с торможением, перегреве или дыме не продолжай движение. Остановись в безопасном месте и обратись за помощью.",13,WARNING,true);
  caution.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_ASSERTIVE);pad(caution,8,6);add(root,caution,4);
  grid=new LinearLayout(host);grid.setOrientation(LinearLayout.VERTICAL);add(root,grid,6);
  int cols=host.getResources().getConfiguration().screenWidthDp>=360&&host.getResources().getConfiguration().fontScale<1.25f?2:1;
  LinearLayout row=null;
  HermesSymptoms.Sign[] signs=HermesSymptoms.Sign.values();
  for(int i=0;i<signs.length;i++){
   if(i%cols==0){row=new LinearLayout(host);row.setGravity(Gravity.CENTER_VERTICAL);add(grid,row,3);}
   final HermesSymptoms.Sign sign=signs[i];LinearLayout cell=new LinearLayout(host);cell.setGravity(Gravity.CENTER_VERTICAL);cell.setMinimumHeight(dp(host,64));pad(cell,8,6);
   ImageView image=new ImageView(host);int res=host.getResources().getIdentifier(sign.asset,"drawable",host.getPackageName());if(res!=0)image.setImageResource(res);
   image.setScaleType(ImageView.ScaleType.FIT_CENTER);image.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
   cell.addView(image,new LinearLayout.LayoutParams(dp(host,44),dp(host,44)));images.put(sign,image);
   TextView title=label(host,sign.title,14,INK,true);title.setMaxLines(Integer.MAX_VALUE);title.setSingleLine(false);
   title.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
   LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(0,-2,1);params.leftMargin=dp(host,8);cell.addView(title,params);
   cell.setContentDescription(sign.title);cell.setFocusable(true);cell.setOnClickListener(v->{mask=HermesSymptoms.toggle(mask,sign);refresh();changed.accept(mask);});
   LinearLayout.LayoutParams w=new LinearLayout.LayoutParams(0,-2,1);if(cols==2&&i%2==0)w.rightMargin=dp(host,6);row.addView(cell,w);buttons.put(sign,cell);
  }
  TextView when=label(host,"Когда проявляется?",15,INK,true);when.setAccessibilityHeading(true);add(root,when,10);
  LinearLayout timingRow=new LinearLayout(host);boolean wide=host.getResources().getConfiguration().screenWidthDp>=360&&host.getResources().getConfiguration().fontScale<1.25f;
  timingRow.setOrientation(wide?LinearLayout.HORIZONTAL:LinearLayout.VERTICAL);
  for(HermesTiming value:HermesTiming.values()){
   if(value==HermesTiming.NOTHING)continue;
   TextView chip=label(host,value.title,13,INK,true);chip.setGravity(Gravity.CENTER);pad(chip,5,6);chip.setMinHeight(dp(host,48));chip.setFocusable(true);
   LinearLayout.LayoutParams lp=wide?new LinearLayout.LayoutParams(0,-2,1):new LinearLayout.LayoutParams(-1,-2);
   if(wide&&timingRow.getChildCount()>0)lp.leftMargin=dp(host,4);
   if(!wide&&timingRow.getChildCount()>0)lp.topMargin=dp(host,3);
   timingRow.addView(chip,lp);timingButtons.put(value,chip);
   chip.setOnClickListener(v->{timing=HermesTiming.choose(timing,value);refresh();timingChanged.accept(timing);});
  }
  add(root,timingRow,4);
  topics=label(host,"",13,MUTED,false);topics.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);add(root,topics,8);
  TextView clear=label(host,"Очистить выбор",13,ACCENT,true);clear.setGravity(Gravity.CENTER);clear.setMinHeight(dp(host,48));clear.setFocusable(true);
  clear.setOnClickListener(v->{mask=0;timing=HermesTiming.NOTHING;refresh();changed.accept(mask);timingChanged.accept(timing);});add(root,clear,4);
  refresh();
 }
 private void refresh(){
  for(HermesSymptoms.Sign sign:HermesSymptoms.Sign.values()){
   LinearLayout cell=buttons.get(sign);boolean selected=HermesSymptoms.has(mask,sign);
   selectedSurface(cell,selected);cell.setSelected(selected);ImageView art=images.get(sign);LivePalette.bind(art,"hermes-observation-art",v->paintIcon((ImageView)v,sign,ThemeStore.palette(host)));
   cell.setContentDescription(sign.title);
  }
  for(HermesTiming value:timingButtons.keySet()){TextView chip=timingButtons.get(value);boolean selected=timing==value;selectedSurface(chip,selected);chip.setSelected(selected);chip.setContentDescription(value.title);}
  count.setText(HermesSymptoms.codes(mask).isEmpty()?(timing==HermesTiming.NOTHING?"Ничего не отмечено":"Симптомы не отмечены"):("Отмечено: "+HermesSymptoms.codes(mask).size()));
  topics.setText(HermesSymptoms.topics(mask).isEmpty()?"Без отметок нельзя делать вывод об исправности.":"Направления для проверки (не диагноз): "+String.join(" · ",HermesSymptoms.topics(mask)));
  caution.setVisibility(HermesSymptoms.caution(mask)?View.VISIBLE:View.GONE);
 }
 private void selectedSurface(View v,boolean selected){
  if(!selected){MenuSurface.flatControl(v);return;}
  LivePalette.bind(v,"background",w->{ThemePalette t=ThemeStore.palette(host);android.graphics.drawable.GradientDrawable d=new android.graphics.drawable.GradientDrawable();d.setColor(t.tint);d.setCornerRadius(dp(host,12));d.setStroke(dp(host,2),t.accentText);w.setBackground(d);});
 }
 private static void paintIcon(ImageView art,HermesSymptoms.Sign sign,ThemePalette theme){
  // Public icon set only; keep monochrome contrast on all palettes.
  art.setColorFilter(sign==HermesSymptoms.Sign.HOT||sign==HermesSymptoms.Sign.BRAKE||sign==HermesSymptoms.Sign.SMOKE||sign==HermesSymptoms.Sign.WARNING?theme.accentText:theme.icon,android.graphics.PorterDuff.Mode.SRC_IN);
 }
 View view(){return root;}
}
