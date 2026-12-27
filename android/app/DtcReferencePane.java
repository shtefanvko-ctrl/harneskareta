package org.microcore.genesis.lab;
import android.app.Activity;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.os.*;
import android.view.*;
import android.widget.*;
import android.text.InputFilter;
import java.util.*;
import java.util.concurrent.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import static org.microcore.genesis.lab.HomeStyle.*;
/** Publisher-authored source reference, not diagnosis or local price. */
final class DtcReferencePane{
 private static final String BASE="obdex-mobile", DIGEST="10cffaee412a03ca27e62f9ab855ea68574e28e7c7d99cd18093f8dbc30d45ab";
 private static final long SIZE=47607808;
 private static final ExecutorService IO=Executors.newSingleThreadExecutor();
 private final Activity host;private final CatalogReaderBridge bridge;private final Runnable exit;private final Handler ui=new Handler(Looper.getMainLooper());private final RegistryQueryEpoch epoch=new RegistryQueryEpoch();
 private String query;private int page,total;private boolean closed,pidMode;
 private EditText input;private TextView status,provenance,licence;private LinearLayout rows;private Button prev,next;
 DtcReferencePane(Activity a,Bundle b,Runnable exit){host=a;bridge=new CatalogReaderBridge(a);this.exit=exit;query=b==null?"":DtcReferenceQuery.normalize(b.getString("query"));page=b==null?0:b.getInt("page");pidMode=b!=null&&b.getBoolean("pid_mode");}
 Bundle save(){Bundle b=new Bundle();b.putString("query",query);b.putInt("page",page);b.putBoolean("pid_mode",pidMode);return b;}
 void close(){closed=true;epoch.advance();}
 View create(){
  ScrollView scroll=new ScrollView(host);scroll.setFillViewport(true);scroll.setClipToPadding(true);scroll.setBackgroundColor(ThemeStore.background(host,BACK));
  LinearLayout root=new LinearLayout(host);root.setOrientation(LinearLayout.VERTICAL);pad(root,16,10);root.setBackgroundColor(ThemeStore.background(root.getContext(),BACK));root.setFocusableInTouchMode(true);root.setClipChildren(false);root.setClipToPadding(false);
  LinearLayout heading=sectionHeader(host,"Коды неисправностей OBD-II","OBD-II · справочный источник",exit);DashboardSurface.card(heading,20,false);add(root,heading,0);
  add(root,label(host,"Описания издателя на EN/DE, а не диагноз или цена Кареты. Марочные расшифровки уточняются по документации автомобиля.",13,MUTED,false),6);
  Button mode=referenceButton(pidMode?"Параметры PID · перейти к ошибкам":"Коды ошибок · перейти к PID","activity",true);mode.setOnClickListener(v->{pidMode=!pidMode;query="";page=0;input.setText("");input.setHint(pidMode?"Например 01 0D или speed":"Введите код (например P0300) или текст");mode.setText(pidMode?"Параметры PID · перейти к ошибкам":"Коды ошибок · перейти к PID");load();});add(root,mode,4);
  input=new EditText(host);input.setText(query);input.setHint(pidMode?"Например 01 0D или speed":"Введите код (например P0300) или текст");input.setSingleLine(true);input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(60)});input.setMinHeight(dp(host,48));input.setTextColor(ThemeStore.foreground(host,INK));input.setHintTextColor(ThemeStore.foreground(host,MUTED));DashboardSurface.card(input,16,false);pad(input,12,9);icon(input,"search",ThemeStore.foreground(host,MUTED));add(root,input,6);
  Button find=referenceButton("Найти код","search",true);find.setOnClickListener(v->{query=DtcReferenceQuery.normalize(input.getText().toString());page=0;load();});add(root,find,3);
  provenance=label(host,"Источник проверяется…",13,MUTED,true);DashboardSurface.card(provenance,16,false);pad(provenance,12,9);add(root,provenance,6);
  Button info=referenceButton("Источник и лицензия","orders",false);add(root,info,3);
  licence=label(host,"Проверка источника ещё не завершена.",12,MUTED,false);licence.setTextIsSelectable(true);DashboardSurface.card(licence,16,false);pad(licence,12,9);licence.setVisibility(View.GONE);add(root,licence,3);
  info.setOnClickListener(v->licence.setVisibility(licence.getVisibility()==View.GONE?View.VISIBLE:View.GONE));
  status=label(host,"",13,MUTED,true);status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);DashboardSurface.card(status,16,false);pad(status,12,9);add(root,status,6);
  LinearLayout nav=new LinearLayout(host);nav.setOrientation(LinearLayout.HORIZONTAL);prev=referenceButton("Назад","",false);next=referenceButton("Далее","chevron",false);prev.setOnClickListener(v->{if(page>0){page--;load();}});next.setOnClickListener(v->{if((page+1)*40<total){page++;load();}});LinearLayout.LayoutParams previousButtonLayout=new LinearLayout.LayoutParams(0,-2,1);previousButtonLayout.rightMargin=dp(host,6);nav.addView(prev,previousButtonLayout);nav.addView(next,new LinearLayout.LayoutParams(0,-2,1));add(root,nav,3);
  rows=new LinearLayout(host);rows.setOrientation(LinearLayout.VERTICAL);rows.setClipChildren(false);rows.setClipToPadding(false);add(root,rows,6);scroll.addView(root,new ScrollView.LayoutParams(-1,-2));
  // Clip to the actual system/IME viewport, consistently with ELM and catalog.
  // Embedded ArchivePane already receives its safe viewport from MainActivity.
  if(host instanceof DtcReferenceActivity)scroll.setOnApplyWindowInsetsListener((view,insets)->{
   ThemeStore.protectNavigation(view,insets);
   int left=insets.getSystemWindowInsetLeft(),top=insets.getSystemWindowInsetTop(),right=insets.getSystemWindowInsetRight(),bottom=insets.getSystemWindowInsetBottom();
   if(Build.VERSION.SDK_INT>=30){android.graphics.Insets safe=insets.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout()|WindowInsets.Type.ime());left=safe.left;top=safe.top;right=safe.right;bottom=safe.bottom;}
   view.setPadding(left,top,right,bottom);return insets.consumeSystemWindowInsets();
  });
  load();return scroll;
 }
 /** Same native button and existing guarded action; visual roles only. */
 private Button referenceButton(String text,String symbol,boolean primary){
  Button button=new Button(host);button.setAllCaps(false);button.setText(text);button.setTextSize(15);
  button.setMinHeight(dp(host,48));button.setSingleLine(false);button.setGravity(Gravity.CENTER);
  int active=ThemeStore.foreground(host,primary?ACCENT:INK),inactive=ThemeStore.foreground(host,MUTED);
  android.content.res.ColorStateList colors=new android.content.res.ColorStateList(new int[][]{new int[]{-android.R.attr.state_enabled},new int[]{}},new int[]{inactive,active});
  button.setTextColor(colors);DashboardSurface.card(button,16,true);pad(button,10,9);
  if(!symbol.isEmpty()){int id=host.getResources().getIdentifier("ms_"+symbol,"drawable",host.getPackageName());
   if(id!=0){android.graphics.drawable.Drawable mark=host.getDrawable(id).mutate();mark.setTintList(colors);mark.setBounds(0,0,dp(host,20),dp(host,20));button.setCompoundDrawablesRelative(mark,null,null,null);button.setCompoundDrawablePadding(dp(host,8));}}
  return button;
 }
 private void icon(TextView view,String symbol,int color){
  int id=host.getResources().getIdentifier("ms_"+symbol,"drawable",host.getPackageName());
  if(id!=0){android.graphics.drawable.Drawable mark=host.getDrawable(id).mutate();mark.setTint(color);mark.setBounds(0,0,dp(host,20),dp(host,20));view.setCompoundDrawablesRelative(mark,null,null,null);view.setCompoundDrawablePadding(dp(host,8));}
 }
 private File file()throws Exception{return CatalogSealedArchive.open(host,BASE,SIZE,DIGEST);}
 private String readText(CatalogReadSelection.Selected chosen,String id)throws IOException{
  ByteArrayOutputStream result=new ByteArrayOutputStream();
  try(InputStream in=bridge.openCompanion(chosen,id)){
   byte[] buffer=new byte[4096];int count=0;for(int n;(n=in.read(buffer))!=-1;){
    count+=n;if(count>65536)throw new IOException("attribution too large");result.write(buffer,0,n);
   }
  }
  // Bundled family pins both original license files, not merely non-empty text.
  byte[] raw=result.toByteArray();
  if(chosen.source==CatalogReadSelection.Source.BUNDLED_ARCHIVE)try{
   String expected="obdex-attribution".equals(id)?"4cfe65fc60080169de774da8956435c2177ada607f96e545d3c0225334ceb1c3":"2f0d80d2bf20d5637b0077983b503efec8ed943222d8ca14cc1b1295f9eaab3c";
   StringBuilder sha=new StringBuilder();for(byte b:java.security.MessageDigest.getInstance("SHA-256").digest(raw))sha.append(String.format(Locale.ROOT,"%02x",b&255));
   if(!expected.equals(sha.toString()))throw new IOException("archive licence mismatch");
  }catch(java.security.GeneralSecurityException e){throw new IOException("archive licence verification",e);}
  // Strict UTF-8; invalid/truncated metadata is not an acceptable family.
  try{return StandardCharsets.UTF_8.newDecoder().decode(java.nio.ByteBuffer.wrap(raw)).toString();}
  catch(java.nio.charset.CharacterCodingException e){throw new IOException("attribution invalid",e);}
 }
 private SQLiteDatabase open(CatalogReadSelection.Selected chosen)throws Exception{
  if(chosen.source==CatalogReadSelection.Source.BUNDLED_ARCHIVE)return SQLiteDatabase.openDatabase(file().getAbsolutePath(),null,SQLiteDatabase.OPEN_READONLY);
  return bridge.openSignedDatabase(chosen,BASE);
 }
 private void load(){
  if(closed)return;int ticket=epoch.advance();String q=query;int p=page;boolean byPid=pidMode;rows.removeAllViews();status.setText("Читаю справочник…");provenance.setText("Источник проверяется…");licence.setText("Проверка источника ещё не завершена.");licence.setVisibility(View.GONE);prev.setEnabled(false);next.setEnabled(false);
  IO.execute(()->{if(!epoch.isCurrent(ticket))return;List<String[]> hits=new ArrayList<>();int n=0;String problem="",source="",licenceText="";
   try{
    CatalogReadSelection.Selected chosen=bridge.select(BASE);
    if(chosen.source==CatalogReadSelection.Source.UNAVAILABLE)throw new IOException("catalog unavailable");
    String att=readText(chosen,"obdex-attribution"),lic=readText(chosen,"obdex-license-data");
    if(att.trim().isEmpty()||lic.trim().isEmpty())throw new IOException("attribution missing");
    licenceText=att+"\n\n"+lic;
    source=chosen.source==CatalogReadSelection.Source.BUNDLED_ARCHIVE?"Встроенный архив · OBDex":
      (chosen.source==CatalogReadSelection.Source.SIGNED_PREVIOUS?"Предыдущий проверенный снимок · ":"Подписанный снимок · ")+chosen.generation+" · "+chosen.manifestDigest.substring(0,12);
    try(SQLiteDatabase db=open(chosen)){
    if(byPid){
     String pattern=DtcReferenceQuery.pattern(q);String where=" WHERE mode||' '||pid LIKE ? ESCAPE '\\' OR title_en LIKE ? ESCAPE '\\' OR title_de LIKE ? ESCAPE '\\'";String[] args={pattern,pattern,pattern};
     try(Cursor c=db.rawQuery("SELECT count(*) FROM pid"+where,args)){if(c.moveToFirst())n=c.getInt(0);}
     try(Cursor c=db.rawQuery("SELECT mode,pid,title_en,title_de,unit,byte_count,sources_json FROM pid"+where+" ORDER BY mode,pid LIMIT ? OFFSET ?",new String[]{pattern,pattern,pattern,"40",String.valueOf(DtcReferenceQuery.offset(p))})){
      while(c.moveToNext())hits.add(new String[]{c.getString(0)+" "+c.getString(1),"pid",c.getString(2),c.getString(3),c.getString(4),c.getString(5),c.getString(6)});
     }
    }else if(DtcReferenceQuery.exact(q)){
     try(Cursor c=db.rawQuery("SELECT code,category,title_en,title_de,description_en,description_de,reviewed,source_count FROM dtc WHERE code=?",new String[]{q})){
      if(c.moveToFirst()){StringBuilder sources=new StringBuilder();try(Cursor x=db.rawQuery("SELECT url FROM dtc_sources WHERE code=? ORDER BY url",new String[]{q})){while(x.moveToNext())sources.append(x.getString(0)).append('\n');}
       hits.add(new String[]{c.getString(0),c.getString(1),c.getString(2),c.getString(3),c.getString(4),c.getString(5),c.getString(6),c.getString(7),sources.toString()});n=1;}
     }
    }else{
     String pattern=DtcReferenceQuery.pattern(q);String where=" WHERE code LIKE ? ESCAPE '\\' OR title_en LIKE ? ESCAPE '\\' OR title_de LIKE ? ESCAPE '\\'";String[] args={pattern,pattern,pattern};
     try(Cursor c=db.rawQuery("SELECT count(*) FROM dtc"+where,args)){if(c.moveToFirst())n=c.getInt(0);}
     try(Cursor c=db.rawQuery("SELECT code,category,title_en,title_de FROM dtc"+where+" ORDER BY code LIMIT ? OFFSET ?",new String[]{pattern,pattern,pattern,"40",String.valueOf(DtcReferenceQuery.offset(p))})){while(c.moveToNext())hits.add(new String[]{c.getString(0),c.getString(1),c.getString(2),c.getString(3)});}
    }
    }
    bridge.requireStillSelected(chosen,BASE);
   }catch(Exception e){hits.clear();n=0;source="Источник недоступен";licenceText="";problem="storage".equals(e.getMessage())?"Недостаточно места для копии справочника.":"Справочник недоступен или не прошёл проверку. Загрузите проверенный снимок или повторите запрос.";}
   int count=n;String err=problem,verifiedSource=source,verifiedLicence=licenceText;ui.post(()->{if(closed||host.isDestroyed()||!epoch.isCurrent(ticket))return;rows.removeAllViews();total=count;provenance.setText(verifiedSource);licence.setText(verifiedLicence.isEmpty()?"Лицензия недоступна: проверенный справочник не загружен.":verifiedLicence);status.setText(err.isEmpty()?(count==0?"Совпадений нет":"Записей: "+count):err);prev.setEnabled(err.isEmpty()&&p>0);next.setEnabled(err.isEmpty()&&(p+1)*40<count);
    if(!err.isEmpty())return;for(String[] h:hits){LinearLayout card=new LinearLayout(host);card.setOrientation(LinearLayout.VERTICAL);pad(card,12,10);DashboardSurface.card(card,16,!byPid&&h.length==4);add(card,label(host,h[0]+" · "+(byPid?"PID":DtcReferenceQuery.category(h[1])),16,INK,true),0);add(card,label(host,h[2],14,INK,false),4);add(card,label(host,h[3],13,MUTED,false),3);
     if(byPid){add(card,label(host,"Единица: "+h[4]+" · Байты: "+h[5],13,MUTED,true),6);TextView t=label(host,h[6],12,MUTED,false);t.setTextIsSelectable(true);add(card,t,4);}
     else if(h.length>4){add(card,label(host,"Описание EN: "+h[4],14,INK,false),8);add(card,label(host,"Описание DE: "+h[5],13,MUTED,false),6);add(card,label(host,"Проверка издателем: "+h[6]+" · источников: "+h[7],12,MUTED,true),6);TextView t=label(host,h[8],12,MUTED,false);t.setTextIsSelectable(true);add(card,t,5);}
     else{card.setFocusable(true);card.setOnClickListener(v->{query=h[0];input.setText(query);page=0;load();});}add(rows,card,7);
    }
   });
  });
 }
}
