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
 private final Activity host;private final Runnable exit;private final Handler ui=new Handler(Looper.getMainLooper());private final RegistryQueryEpoch epoch=new RegistryQueryEpoch();
 private String query;private int page,total;private boolean closed,pidMode;private File ready;
 private EditText input;private TextView status;private LinearLayout rows;private Button prev,next;
 DtcReferencePane(Activity a,Bundle b,Runnable exit){host=a;this.exit=exit;query=b==null?"":DtcReferenceQuery.normalize(b.getString("query"));page=b==null?0:b.getInt("page");pidMode=b!=null&&b.getBoolean("pid_mode");}
 Bundle save(){Bundle b=new Bundle();b.putString("query",query);b.putInt("page",page);b.putBoolean("pid_mode",pidMode);return b;}
 void close(){closed=true;epoch.advance();}
 View create(){
  LinearLayout root=new LinearLayout(host);root.setOrientation(LinearLayout.VERTICAL);pad(root,16,10);root.setBackgroundColor(BACK);root.setFocusableInTouchMode(true);
  add(root,sectionHeader(host,"Коды неисправностей OBD-II","OBDex · 9 533 кода · 132 PID",exit),0);
  add(root,label(host,"Открытый справочник CC0. Описания издателя на EN/DE, а не диагноз или цена Кареты. Марочные расшифровки уточняются по документации автомобиля.",13,MUTED,false),6);
  Button mode=new Button(host);mode.setText(pidMode?"Параметры PID · перейти к ошибкам":"Коды ошибок · перейти к PID");mode.setOnClickListener(v->{pidMode=!pidMode;query="";page=0;input.setText("");input.setHint(pidMode?"Например 01 0D или speed":"Введите код (например P0300) или текст");mode.setText(pidMode?"Параметры PID · перейти к ошибкам":"Коды ошибок · перейти к PID");load();});add(root,mode,4);
  input=new EditText(host);input.setText(query);input.setHint(pidMode?"Например 01 0D или speed":"Введите код (например P0300) или текст");input.setSingleLine(true);input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(60)});input.setMinHeight(dp(host,48));add(root,input,6);
  Button find=new Button(host);find.setText("Найти код");find.setOnClickListener(v->{query=DtcReferenceQuery.normalize(input.getText().toString());page=0;load();});add(root,find,3);
  status=label(host,"",13,MUTED,true);add(root,status,6);
  LinearLayout nav=new LinearLayout(host);nav.setOrientation(LinearLayout.HORIZONTAL);prev=new Button(host);next=new Button(host);prev.setText("Назад");next.setText("Далее");prev.setOnClickListener(v->{if(page>0){page--;load();}});next.setOnClickListener(v->{if((page+1)*40<total){page++;load();}});nav.addView(prev,new LinearLayout.LayoutParams(0,-2,1));nav.addView(next,new LinearLayout.LayoutParams(0,-2,1));add(root,nav,3);
  ScrollView scroll=new ScrollView(host);rows=new LinearLayout(host);rows.setOrientation(LinearLayout.VERTICAL);scroll.addView(rows);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));load();return root;
 }
 private File file()throws Exception{
  if(ready!=null&&ready.isFile()&&ready.length()==SIZE)return ready;
  File dst=new File(host.getFilesDir(),BASE+"-"+DIGEST.substring(0,16)+".sqlite");
  if(dst.isFile()&&dst.length()==SIZE&&DIGEST.equals(ReferenceCacheInspector.checksum(dst))){ready=dst;return dst;}
  if(host.getFilesDir().getUsableSpace()<SIZE+8*1024*1024)throw new IOException("storage");
  File tmp=File.createTempFile(BASE,".tmp",host.getFilesDir());
  try{try(InputStream in=host.getAssets().open(BASE+".sqlite");FileOutputStream out=new FileOutputStream(tmp)){
   byte[] b=new byte[8192];long total=0;for(int n;(n=in.read(b))!=-1;){total+=n;if(total>SIZE)throw new IOException("size");out.write(b,0,n);}if(total!=SIZE)throw new IOException("size");out.getFD().sync();
  }if(!DIGEST.equals(ReferenceCacheInspector.checksum(tmp))||!tmp.renameTo(dst))throw new IOException("integrity");}
  finally{if(tmp.exists())tmp.delete();}ready=dst;return dst;
 }
 private void load(){
  if(closed)return;int ticket=epoch.advance();String q=query;int p=page;boolean byPid=pidMode;rows.removeAllViews();status.setText("Читаю справочник…");prev.setEnabled(false);next.setEnabled(false);
  IO.execute(()->{List<String[]> hits=new ArrayList<>();int n=0;String problem="";
   try(SQLiteDatabase db=SQLiteDatabase.openDatabase(file().getAbsolutePath(),null,SQLiteDatabase.OPEN_READONLY)){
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
   }catch(Exception e){problem="storage".equals(e.getMessage())?"Недостаточно места для копии справочника.":"Справочник недоступен или не прошёл проверку.";}
   int count=n;String err=problem;ui.post(()->{if(closed||host.isDestroyed()||!epoch.isCurrent(ticket))return;rows.removeAllViews();total=count;status.setText(err.isEmpty()?(count==0?"Совпадений нет":"Записей: "+count):err);prev.setEnabled(err.isEmpty()&&p>0);next.setEnabled(err.isEmpty()&&(p+1)*40<count);
    if(!err.isEmpty())return;for(String[] h:hits){LinearLayout card=new LinearLayout(host);card.setOrientation(LinearLayout.VERTICAL);pad(card,12,10);surface(card,PAPER,14,BORDER,true);add(card,label(host,h[0]+" · "+(byPid?"PID":DtcReferenceQuery.category(h[1])),16,INK,true),0);add(card,label(host,h[2],14,INK,false),4);add(card,label(host,h[3],13,MUTED,false),3);
     if(byPid){add(card,label(host,"Единица: "+h[4]+" · Байты: "+h[5],13,MUTED,true),6);TextView t=label(host,h[6],12,MUTED,false);t.setTextIsSelectable(true);add(card,t,4);}
     else if(h.length>4){add(card,label(host,"Описание EN: "+h[4],14,INK,false),8);add(card,label(host,"Описание DE: "+h[5],13,MUTED,false),6);add(card,label(host,"Проверка издателем: "+h[6]+" · источников: "+h[7],12,MUTED,true),6);TextView t=label(host,h[8],12,MUTED,false);t.setTextIsSelectable(true);add(card,t,5);}
     else{card.setFocusable(true);card.setOnClickListener(v->{query=h[0];input.setText(query);page=0;load();});}add(rows,card,7);
    }
   });
  });
 }
}
