package org.microcore.genesis.lab;
import android.app.Activity;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.os.*;
import android.view.*;
import android.widget.*;
import android.text.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;
import java.util.concurrent.*;
import static org.microcore.genesis.lab.HomeStyle.*;
/** Original US historical guide ratings; not current prices, fitment or local vehicles. */
final class HistoricalFuelPane {
 private static final int PAGE=HistoricalFuelQuery.PAGE;
 private static final ExecutorService IO=Executors.newSingleThreadExecutor();
 private final Activity host;private final Runnable exit;private final Handler ui=new Handler(Looper.getMainLooper());
 private final RegistryQueryEpoch generation=new RegistryQueryEpoch();
 private LinearLayout rows;private TextView state,prev,next;private File checked;private Runnable pending;
 private String query="";private int page,total;private boolean closed;
 HistoricalFuelPane(Activity host,Bundle b,Runnable exit){this.host=host;this.exit=exit;if(b!=null){query=CatalogSnapshot.query(b.getString("query"));page=Math.max(0,b.getInt("page"));}}
 Bundle save(){Bundle b=new Bundle();b.putString("query",query);b.putInt("page",page);return b;}
 void close(){closed=true;generation.advance();if(pending!=null)ui.removeCallbacks(pending);}
 private TextView button(String caption,Runnable action){TextView t=label(host,caption,14,ACCENT,true);pad(t,10,10);t.setMinHeight(dp(host,48));t.setGravity(Gravity.CENTER);surface(t,TINT,14,0,true);t.setOnClickListener(v->action.run());return t;}
 View create(){
  LinearLayout root=new LinearLayout(host);root.setOrientation(LinearLayout.VERTICAL);pad(root,16,8);root.setBackgroundColor(BACK);root.setFocusableInTouchMode(true);
  add(root,sectionHeader(host,"Исторические автомобили EPA","Расход топлива · 1978–2001",exit),0);
  add(root,label(host,"Исторический справочник США. Исходные оценки расхода (US MPG), не актуальный расход владельца, цена или совместимость по VIN.",12,MUTED,false),5);
  EditText input=new EditText(host);input.setHint("Марка, модель, год, например Toyota Camry 1997");input.setText(query);input.setTextSize(14);input.setSingleLine(true);input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(120)});input.setMinHeight(dp(host,48));pad(input,12,8);surface(input,PAPER,20,BORDER,false);add(root,input,5);
  state=label(host,"Открываю справочник…",13,MUTED,false);add(root,state,5);
  ScrollView scroll=new ScrollView(host);rows=new LinearLayout(host);rows.setOrientation(LinearLayout.VERTICAL);scroll.addView(rows);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
  LinearLayout bar=new LinearLayout(host);prev=button("‹ Назад",()->{if(page>0){page--;load();}});next=button("Далее ›",()->{if((page+1)*PAGE<total){page++;load();}});bar.addView(prev,new LinearLayout.LayoutParams(0,-2,1));bar.addView(next,new LinearLayout.LayoutParams(0,-2,1));add(root,bar,4);
  input.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence s,int a,int c,int f){}public void onTextChanged(CharSequence s,int a,int b,int c){query=CatalogSnapshot.query(s.toString());page=0;generation.advance();if(pending!=null)ui.removeCallbacks(pending);pending=()->load();ui.postDelayed(pending,250);}public void afterTextChanged(Editable e){}});
  root.requestFocus();load();return root;
 }
 private static String hash(File f)throws Exception{MessageDigest m=MessageDigest.getInstance("SHA-256");try(InputStream in=new FileInputStream(f)){byte[] b=new byte[8192];int n;while((n=in.read(b))!=-1)m.update(b,0,n);}StringBuilder out=new StringBuilder();for(byte b:m.digest())out.append(String.format(Locale.ROOT,"%02x",b&255));return out.toString();}
 private File file()throws Exception{
  if(checked!=null&&checked.isFile())return checked;String base="historical-fuel-guide-mobile",digest;
  try(InputStream in=host.getAssets().open(base+".sha256")){byte[] b=new byte[128];int n=in.read(b);digest=new String(b,0,n,StandardCharsets.UTF_8).trim();}
  if(!digest.matches("[a-f0-9]{64}"))throw new IOException("digest");
  File dst=new File(host.getFilesDir(),base+"-"+digest.substring(0,16)+".sqlite");
  if(!dst.isFile()||!digest.equals(hash(dst))){File temp=File.createTempFile(base,".tmp",host.getFilesDir());try{try(InputStream in=host.getAssets().open(base+".sqlite");FileOutputStream out=new FileOutputStream(temp)){byte[] b=new byte[8192];int n;long size=0;while((n=in.read(b))!=-1){size+=n;if(size>32L*1024*1024)throw new IOException("size");out.write(b,0,n);}out.getFD().sync();}if(!digest.equals(hash(temp))||!temp.renameTo(dst))throw new IOException("verification");}finally{if(temp.exists())temp.delete();}}
  checked=dst;return dst;
 }
 private static String unknown(String s){return s.isEmpty()?"—":s;}
 private void load(){
  if(closed)return;int ticket=generation.advance(),requested=page;String q=query;state.setText("Читаю данные…");prev.setEnabled(false);next.setEnabled(false);
  IO.execute(()->{if(!generation.isCurrent(ticket))return;List<String[]> found=new ArrayList<>();int count=0;String error="";
   try{File f=file();if(!generation.isCurrent(ticket))return;try(SQLiteDatabase d=SQLiteDatabase.openDatabase(f.getAbsolutePath(),null,SQLiteDatabase.OPEN_READONLY)){
    String[] args=HistoricalFuelQuery.args(q);String where=HistoricalFuelQuery.where(args);
    try(Cursor c=d.rawQuery("SELECT COUNT(*) FROM "+HistoricalFuelQuery.FROM+" WHERE "+where,args)){if(c.moveToFirst())count=c.getInt(0);}
    int offset=NationalRegistryQuery.page(requested,count)*PAGE;String[] p=Arrays.copyOf(args,args.length+2);p[args.length]=Integer.toString(PAGE);p[args.length+1]=Integer.toString(offset);
    try(Cursor c=d.rawQuery("SELECT "+HistoricalFuelQuery.SELECT+" FROM "+HistoricalFuelQuery.FROM+" WHERE "+where+" ORDER BY "+HistoricalFuelQuery.ORDER+" LIMIT ? OFFSET ?",p)){while(c.moveToNext()){String[] r=new String[15];for(int i=0;i<r.length;i++)r[i]=c.isNull(i)?"":c.getString(i);found.add(r);}}
   }}catch(Exception e){error="Историческая база не установлена или не прошла проверку.";}
   int n=count;String failure=error;ui.post(()->{if(closed||host.isDestroyed()||!generation.isCurrent(ticket))return;total=n;page=NationalRegistryQuery.page(requested,n);rows.removeAllViews();state.setText(failure.isEmpty()?n+" записей · страница "+(page+1)+"/"+Math.max(1,(n+PAGE-1)/PAGE):failure);
    for(String[] x:found){LinearLayout row=new LinearLayout(host);row.setOrientation(LinearLayout.VERTICAL);pad(row,12,9);surface(row,PAPER,15,BORDER,false);TextView t=label(host,x[2]+" "+x[3]+" · "+x[0],15,INK,true);add(row,t,0);
     add(row,label(host,x[1]+" · "+unknown(x[4])+" "+x[5]+" · "+unknown(x[6])+" цил. · "+unknown(x[7]),12,MUTED,false),3);
     add(row,label(host,"US MPG · город "+unknown(x[10])+" / трасса "+unknown(x[11])+" / комб. "+unknown(x[12]),13,INK,false),3);
     row.setMinimumHeight(dp(host,48));row.setFocusable(true);row.setOnClickListener(v->{row.setOnClickListener(null);add(row,label(host,"Источник EPA · "+x[13]+"\n"+x[14],12,MUTED,false),4);});add(rows,row,5);}
    if(found.isEmpty()&&failure.isEmpty())add(rows,label(host,"Нет совпадений.",14,MUTED,false),10);prev.setEnabled(page>0);next.setEnabled((page+1)*PAGE<total);
   });
  });
 }
}
