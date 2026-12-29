package org.microcore.genesis.lab;
import android.app.*;
import android.graphics.Color;
import android.graphics.drawable.*;
import android.os.Bundle;
import android.view.*;
import android.widget.*;
import static org.microcore.genesis.lab.HomeStyle.*;
/** The approved three-step presentation. Only final explicit Continue persists. */
final class FirstSetupDialog {
 interface Save {boolean accept(FirstSetupFlow choice);}
 private static final ThemePalette.Theme[] THEMES={ThemePalette.Theme.GRAPHITE,ThemePalette.Theme.BRAND,ThemePalette.Theme.CERAMIC,ThemePalette.Theme.HARMONY_1,ThemePalette.Theme.HARMONY_2};
 private static final String[] THEME_NAMES={"Тёмный графит","Фирменная Карета","Светлая керамика","Малахит","Фиалка"};
 private static final String[] DETAILS={"Мой автомобиль","Заказы и расписание","Команда и заявки","Товары и склад"};
 private static final String[] ICONS={"ms_person","ms_tools","ms_building","ms_shop"};
 private final Activity host;private Dialog dialog;private FirstSetupFlow flow;private Save save;private Runnable intro;private boolean consumed;private ScrollView shownScroll;private int renderedStep;private int restoredScroll;
 FirstSetupDialog(Activity a,Bundle saved){host=a;
  restoredScroll=saved==null?0:Math.max(0,saved.getInt("scroll",0));
  flow=saved==null?new FirstSetupFlow(1,FirstSetupFlow.CLIENT,ThemePalette.Theme.GRAPHITE,BodyFontStore.current(host)):
   new FirstSetupFlow(saved.getInt("step",1),saved.getInt("role",0),ThemePalette.Theme.parse(saved.getString("theme","GRAPHITE")),BodyFont.restore(saved.getString("font")));
 }
 Bundle state(){Bundle b=new Bundle();b.putInt("step",flow.step);b.putInt("role",flow.role);b.putString("theme",flow.theme.name());b.putString("font",flow.font.name());b.putInt("scroll",shownScroll==null?restoredScroll:shownScroll.getScrollY());return b;}
 void dismiss(){if(dialog!=null){Dialog d=dialog;dialog=null;d.dismiss();}}
 private ThemePalette p(){return ThemePalette.select(flow.theme);}
 private TextView txt(String s,int sp,int color,boolean bold){TextView t=new TextView(host);t.setText(s);t.setTextColor(color);t.setTextSize(sp);t.setTypeface(BodyFontStore.face(host,flow.font,bold));return t;}
 private TextView head(String s,int sp,int color){TextView t=txt(s,sp,color,true);t.setTypeface(BrandTypography.heading(host));t.setAccessibilityHeading(true);return t;}
 private GradientDrawable shape(int color,int radius,int stroke){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(host,radius));if(stroke!=0)d.setStroke(dp(host,1),stroke);return d;}
 private LinearLayout col(){LinearLayout l=new LinearLayout(host);l.setOrientation(LinearLayout.VERTICAL);return l;}
 private LinearLayout row(){LinearLayout l=new LinearLayout(host);l.setGravity(Gravity.CENTER_VERTICAL);return l;}
 private ImageView art(String name,int color){ImageView v=new ImageView(host);int id=host.getResources().getIdentifier(name,"drawable",host.getPackageName());if(id!=0)v.setImageResource(id);if(color!=0)v.setColorFilter(color);v.setScaleType(ImageView.ScaleType.FIT_CENTER);v.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);return v;}
 private TextView tick(boolean active){TextView t=txt(active?"✓":"○",20,active?p().accentText:p().muted,true);t.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);t.setGravity(Gravity.CENTER);t.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);return t;}
 private void action(View v,String desc,boolean selected,Runnable run){v.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);v.setContentDescription(desc);v.setSelected(selected);v.setFocusable(true);v.setOnClickListener(w->{if(!consumed&&dialog!=null&&dialog.isShowing()&&w.isAttachedToWindow())run.run();});}
 private void chosen(View v,boolean active){v.setBackground(shape(active?p().tint:p().paper,12,active?p().accentText:0));}
 private void side(LinearLayout row,View v,int width){row.addView(v,new LinearLayout.LayoutParams(dp(host,width),-2));}
 private void gap(LinearLayout row,int n){row.addView(new View(host),new LinearLayout.LayoutParams(dp(host,n),1));}
 private void preview(LinearLayout body,boolean fonts){
  TextView previewTitle=txt(fonts?"ФИРМЕННЫЕ ШРИФТЫ СОХРАНЯЮТСЯ":"ЖИВОЙ ПРЕДПРОСМОТР",12,p().accentText,true);pad(previewTitle,12,0);add(body,previewTitle,16);
  LinearLayout box=col();pad(box,12,10);box.setBackground(shape(p().paper,12,0));add(box,head("МОЙ АВТОМОБИЛЬ",18,p().ink),0);
  LinearLayout line=row();ImageView car=art("ms_car",p().ink);
  if(!fonts){line.addView(car,new LinearLayout.LayoutParams(0,dp(host,94),1));LinearLayout words=col();add(words,txt("Обслуживание",15,p().ink,true),2);add(words,txt("История",15,p().ink,true),8);line.addView(words,new LinearLayout.LayoutParams(0,-2,1));}
  else{LinearLayout words=col();add(words,txt("Следующее ТО",15,p().muted,false),4);add(words,txt("12 500 км",24,p().ink,true),0);line.addView(words,new LinearLayout.LayoutParams(0,-2,1));line.addView(art("ms_activity",p().accentText),new LinearLayout.LayoutParams(dp(host,56),dp(host,56)));}
  add(box,line,8);add(body,box,6);
 }
 void show(Save save,Runnable intro){
  if(host.isFinishing()||host.isDestroyed()||dialog!=null)return;
  this.save=save;this.intro=intro;consumed=false;
  Dialog d=new Dialog(host){@Override public void onBackPressed(){goBack();}};
  d.requestWindowFeature(Window.FEATURE_NO_TITLE);d.setCancelable(false);dialog=d;
  try{render();d.show();styleWindow();}catch(WindowManager.BadTokenException e){dismiss();}
 }
 private void styleWindow(){if(dialog==null)return;Window w=dialog.getWindow();if(w==null)return;w.setBackgroundDrawable(new ColorDrawable(p().background));w.setLayout(-1,-1);w.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);ThemeStore.presentationBars(w,host,p());
 }
 private void goBack(){if(consumed||dialog==null)return;if(flow.step==1){dismiss();intro.run();}else{flow=flow.back();render();}}
 private void forward(){if(consumed||dialog==null)return;if(!flow.ready()){flow=flow.next();render();return;}
   if(save.accept(flow)){consumed=true;dismiss();}else Toast.makeText(host,"Не удалось подтвердить сохранение. Перезапустите приложение для повторной попытки.",Toast.LENGTH_LONG).show();
 }
 private void render(){
  if(dialog==null)return;final int priorY=shownScroll!=null&&renderedStep==flow.step?shownScroll.getScrollY():shownScroll==null?restoredScroll:0;restoredScroll=0;renderedStep=flow.step;ThemePalette c=p();LinearLayout root=col();root.setBackgroundColor(c.background);pad(root,0,10);
  LinearLayout header=row();pad(header,12,0);ImageView brand=art(host.getResources().getIdentifier("kareta_logo_icon","drawable",host.getPackageName())!=0?"kareta_logo_icon":"kareta_placeholder",0);header.addView(brand,new LinearLayout.LayoutParams(dp(host,40),dp(host,40)));gap(header,8);
  LinearLayout words=col();TextView logo=txt("KARETA.KZ",22,c.dark?0xfffc6606:c.accentText,true);logo.setTypeface(BrandTypography.wordmark(host));logo.setSingleLine(true);logo.setAutoSizeTextTypeUniformWithConfiguration(8,22,1,android.util.TypedValue.COMPLEX_UNIT_SP);add(words,logo,0);TextView service=head("СЕРВИС УСЛУГ",11,c.ink);service.setSingleLine(true);service.setAutoSizeTextTypeUniformWithConfiguration(6,11,1,android.util.TypedValue.COMPLEX_UNIT_SP);add(words,service,0);header.addView(words,new LinearLayout.LayoutParams(0,-2,1));
  side(header,txt(flow.step+" / 3",13,c.accentText,true),48);add(root,header,0);
  LinearLayout progress=row();pad(progress,12,0);for(int i=1;i<=3;i++){View v=new View(host);v.setBackground(shape(i<=flow.step?c.accentText:c.border,2,0));LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,dp(host,4),1);if(i>1)lp.leftMargin=dp(host,4);progress.addView(v,lp);}add(root,progress,10);
  ScrollView scroll=new ScrollView(host);scroll.setFillViewport(true);LinearLayout body=col();pad(body,0,12);scroll.addView(body,new ScrollView.LayoutParams(-1,-2));root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
  LinearLayout title=col();pad(title,12,0);add(title,head(flow.step==1?"КТО ВЫ?":flow.step==2?"ОФОРМЛЕНИЕ":"ШРИФТ",25,c.ink),0);add(title,txt(flow.step==1?"Выберите, с чего хотите начать.":flow.step==2?"Тема меняется сразу.":"Выберите удобный для чтения.",15,c.muted,false),4);add(body,title,6);
  if(flow.step==1){
   int columns=FirstSetupLayout.columns(host.getResources().getConfiguration().screenWidthDp,host.getResources().getConfiguration().fontScale);
   for(int i=0;i<FirstSetupFlow.COUNT;){LinearLayout pair=row();pair.setGravity(Gravity.TOP);pair.setBaselineAligned(false);for(int j=0;j<columns&&i<FirstSetupFlow.COUNT;j++,i++){final int role=i;LinearLayout card=col();pad(card,12,12);card.setMinimumHeight(dp(host,FirstSetupLayout.ROLE_MIN_HEIGHT));chosen(card,flow.role==i);LinearLayout icons=row();icons.addView(art(ICONS[i],flow.role==i?c.accentText:c.ink),new LinearLayout.LayoutParams(dp(host,49),dp(host,49)));icons.addView(new View(host),new LinearLayout.LayoutParams(0,1,1));side(icons,tick(flow.role==i),26);add(card,icons,0);add(card,txt(FirstSetupFlow.ROLES[i],19,c.ink,true),14);add(card,txt(DETAILS[i],13,c.muted,false),3);action(card,FirstSetupFlow.ROLES[i]+". "+DETAILS[i],flow.role==i,()->{flow=flow.role(role);render();});if(j>0)gap(pair,4);pair.addView(card,new LinearLayout.LayoutParams(0,FirstSetupLayout.ROLE_CARD_HEIGHT,1));}add(body,pair,6);}
   LinearLayout note=col();pad(note,12,0);add(note,txt("Один аккаунт",17,c.ink,true),0);add(note,txt("Выбор сохраняет предпочтение. Кабинеты других ролей будут подключены отдельно.",13,c.muted,false),3);add(note,txt("Пока доступен клиентский интерфейс. Выбор роли не выдаёт права доступа.",13,c.muted,false),10);add(body,note,14);
  }else if(flow.step==2){
   for(int i=0;i<THEMES.length;i++){final ThemePalette.Theme t=THEMES[i];ThemePalette demo=ThemePalette.select(t);LinearLayout line=row();pad(line,12,8);line.setMinimumHeight(dp(host,60));chosen(line,t==flow.theme);
    LinearLayout sw=col();pad(sw,6,6);sw.setBackground(shape(demo.background,6,demo.border));View p1=new View(host);p1.setBackground(shape(demo.paper,3,0));sw.addView(p1,new LinearLayout.LayoutParams(-1,dp(host,10)));View p2=new View(host);p2.setBackground(shape(FirstSetupLayout.swatch(demo),3,0));sw.addView(p2,new LinearLayout.LayoutParams(dp(host,34),dp(host,13)));line.addView(sw,new LinearLayout.LayoutParams(dp(host,66),dp(host,44)));gap(line,12);line.addView(txt(THEME_NAMES[i],16,c.ink,true),new LinearLayout.LayoutParams(0,-2,1));side(line,tick(t==flow.theme),28);action(line,THEME_NAMES[i],t==flow.theme,()->{flow=flow.theme(t);render();});add(body,line,4);}
   preview(body,false);
  }else{
   for(BodyFont f:BodyFont.values()){LinearLayout line=row();pad(line,12,8);line.setMinimumHeight(dp(host,66));chosen(line,f==flow.font);LinearLayout copy=col();TextView name=txt(f.label,16,c.ink,false);name.setTypeface(BodyFontStore.face(host,f,false));TextView sample=txt("Мой автомобиль · 12 500 ₸",14,c.muted,false);sample.setTypeface(BodyFontStore.face(host,f,false));add(copy,name,0);add(copy,sample,3);line.addView(copy,new LinearLayout.LayoutParams(0,-2,1));side(line,tick(f==flow.font),28);action(line,f.label,f==flow.font,()->{flow=flow.font(f);render();});add(body,line,4);}
   preview(body,true);
  }
  LinearLayout footer=col();pad(footer,12,4);TextView hint=txt(flow.step==1?"Настройте внешний вид на следующем шаге":flow.step==2?"Выбор можно изменить в настройках":"Сохранить роль, тему и шрифт",12,c.muted,false);hint.setGravity(Gravity.CENTER);add(footer,hint,0);LinearLayout buttons=row();ImageView back=art("ms_chevron",c.ink);back.setRotation(180f);back.setMinimumHeight(dp(host,48));back.setPadding(dp(host,8),dp(host,8),dp(host,8),dp(host,8));buttons.addView(back,new LinearLayout.LayoutParams(dp(host,48),dp(host,48)));action(back,"Назад",false,this::goBack);gap(buttons,4);
  TextView next=txt(flow.step==3?"К разрешениям":"Продолжить",17,FirstSetupLayout.primaryText(c),true);next.setGravity(Gravity.CENTER);next.setMinHeight(dp(host,48));next.setBackground(shape(FirstSetupLayout.primary(c),10,0));buttons.addView(next,new LinearLayout.LayoutParams(0,-2,1));action(next,next.getText().toString(),false,this::forward);add(footer,buttons,6);
  if(FirstAccessLayout.pinActions(host.getResources().getConfiguration().screenWidthDp,host.getResources().getConfiguration().screenHeightDp,host.getResources().getConfiguration().fontScale))add(root,footer,4);else add(body,footer,8);
  dialog.setContentView(root);shownScroll=scroll;scroll.post(()->{if(shownScroll==scroll&&dialog!=null)scroll.scrollTo(0,priorY);});styleWindow();
 }
}
