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

/** US EPA configurations/certificates and source test rows. No VIN or engine-code assertions. */
final class EpaRegistryPane {
    private static final int PAGE=40;
    private static final ExecutorService IO=Executors.newSingleThreadExecutor();
    private final Activity host;private final Runnable exit;private final Handler ui=new Handler(Looper.getMainLooper());
    private LinearLayout rows;private TextView state,prev,next,notice;private EditText input;private File checked;
    private final RegistryQueryEpoch generation=new RegistryQueryEpoch();
    private String query="";private int page,total,mode,configId;private boolean closed,updating;private Runnable pending;
    EpaRegistryPane(Activity host,Bundle b,Runnable exit){this.host=host;this.exit=exit;if(b!=null){query=CatalogSnapshot.query(b.getString("query"));mode=Math.max(0,Math.min(2,b.getInt("mode")));configId=Math.max(0,b.getInt("configId"));page=Math.max(0,b.getInt("page"));}}
    Bundle save(){Bundle b=new Bundle();b.putString("query",query);b.putInt("mode",mode);b.putInt("configId",configId);b.putInt("page",page);return b;}
    void close(){closed=true;generation.advance();if(pending!=null)ui.removeCallbacks(pending);}
    View create(){
        LinearLayout root=new LinearLayout(host);root.setOrientation(LinearLayout.VERTICAL);pad(root,16,8);root.setBackgroundColor(BACK);root.setFocusableInTouchMode(true);
        add(root,sectionHeader(host,"Автомобили EPA","Технические конфигурации и тесты",exit),0);
        LinearLayout tabs=new LinearLayout(host);tabs.addView(button("Конфигурации",()->switchMode(0)),new LinearLayout.LayoutParams(0,-2,1));tabs.addView(button("Сертификаты",()->switchMode(1)),new LinearLayout.LayoutParams(0,-2,1));add(root,tabs,5);
        notice=label(host,"",12,MUTED,false);add(root,notice,5);setNotice();
        input=new EditText(host);input.setHint("Марка, модель, год, тестовое семейство");input.setText(query);input.setTextSize(14);input.setSingleLine(true);input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(120)});input.setMinHeight(dp(host,48));pad(input,12,8);surface(input,PAPER,20,BORDER,false);add(root,input,5);
        state=label(host,"Открываю справочник…",13,MUTED,false);add(root,state,5);
        ScrollView scroll=new ScrollView(host);rows=new LinearLayout(host);rows.setOrientation(LinearLayout.VERTICAL);scroll.addView(rows);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout bar=new LinearLayout(host);prev=button("‹ Назад",()->{if(page>0){page--;load();}});next=button("Далее ›",()->{if((page+1)*PAGE<total){page++;load();}});bar.addView(prev,new LinearLayout.LayoutParams(0,-2,1));bar.addView(next,new LinearLayout.LayoutParams(0,-2,1));add(root,bar,4);
        input.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence s,int a,int c,int f){}public void onTextChanged(CharSequence s,int a,int b,int c){if(updating)return;query=CatalogSnapshot.query(s.toString());page=0;if(mode==2){mode=0;configId=0;setNotice();}generation.advance();if(pending!=null)ui.removeCallbacks(pending);pending=()->load();ui.postDelayed(pending,300);}public void afterTextChanged(Editable e){}});
        root.requestFocus();load();return root;
    }
    private void switchMode(int m){mode=m;configId=0;page=0;setNotice();load();}
    private void openConfig(int id){mode=2;configId=id;query="";page=0;updating=true;input.setText("");updating=false;setNotice();load();}
    private void setNotice(){notice.setText("US EPA · сертификация США 2014–2027. Тестовое семейство не является заводским кодом двигателя. Совместимость по VIN не подтверждается."+(mode==2?" Результаты испытаний выбранной конфигурации (значения источника).":""));}
    private TextView button(String caption,Runnable action){TextView t=label(host,caption,14,ACCENT,true);pad(t,9,10);t.setMinHeight(dp(host,48));t.setGravity(Gravity.CENTER);surface(t,TINT,14,0,true);t.setOnClickListener(v->action.run());return t;}
    private static String hash(File file)throws Exception{MessageDigest m=MessageDigest.getInstance("SHA-256");try(InputStream in=new FileInputStream(file)){byte[] buf=new byte[8192];int n;while((n=in.read(buf))!=-1)m.update(buf,0,n);}StringBuilder s=new StringBuilder();for(byte b:m.digest())s.append(String.format(Locale.ROOT,"%02x",b&255));return s.toString();}
    private File checkedFile()throws Exception{
        if(checked!=null&&checked.isFile())return checked;String base="epa-vehicle-mobile",digest;
        try(InputStream in=host.getAssets().open(base+".sha256")){byte[] b=new byte[128];int n=in.read(b);digest=new String(b,0,n,StandardCharsets.UTF_8).trim();}
        if(!digest.matches("[a-f0-9]{64}"))throw new IOException("EPA checksum");File file=new File(host.getFilesDir(),base+"-"+digest.substring(0,16)+".sqlite");
        if(!file.isFile()||!digest.equals(hash(file))){
            File temp=File.createTempFile(base,".tmp",host.getFilesDir());
            try{try(InputStream in=host.getAssets().open(base+".sqlite");FileOutputStream out=new FileOutputStream(temp)){byte[] b=new byte[8192];int n;long total=0;while((n=in.read(b))!=-1){total+=n;if(total>64L*1024*1024)throw new IOException("EPA DB size");out.write(b,0,n);}out.getFD().sync();}
                if(!digest.equals(hash(temp))||!temp.renameTo(file))throw new IOException("EPA DB checksum/copy");
            }finally{if(temp.exists())temp.delete();}
        }checked=file;return file;
    }
    private static String join(String[] r,int... idx){StringBuilder b=new StringBuilder();for(int i:idx)if(!r[i].isEmpty()){if(b.length()>0)b.append(" · ");b.append(r[i]);}return b.toString();}
    private void load(){
        if(closed)return;int ticket=generation.advance(),requested=page,m=mode,id=configId;String q=query;state.setText("Читаю данные…");prev.setEnabled(false);next.setEnabled(false);
        IO.execute(()->{
            if(!generation.isCurrent(ticket))return;
            ArrayList<String[]> found=new ArrayList<>();int count=0;String failure="";
            try{File file=checkedFile();if(!generation.isCurrent(ticket))return;try(SQLiteDatabase db=SQLiteDatabase.openDatabase(file.getAbsolutePath(),null,SQLiteDatabase.OPEN_READONLY)){
                String from,where,select,order;ArrayList<String> args=new ArrayList<>();
                if(m==2){from="tests t LEFT JOIN dimension p ON p.id=t.procedure LEFT JOIN dimension f ON f.id=t.fuel LEFT JOIN dimension r ON r.id=t.region LEFT JOIN dimension e ON e.id=t.emission";where="t.config_id=?";args.add(Integer.toString(id));select="CAST(t.row_no AS TEXT),COALESCE(e.value,''),t.result,t.cert_level,t.standard,COALESCE(p.value,''),COALESCE(f.value,''),COALESCE(r.value,''),'','','','',''";order="t.row_no";}
                else{from=m==0?"configs":"certificates";where="search_text LIKE ? ESCAPE '\\'";args.add(NationalRegistryQuery.like(q));select=m==0?"CAST(id AS TEXT),make,model,CAST(model_year AS TEXT),COALESCE(CAST(displacement_l AS TEXT),''),drive,transmission,gears,fuel,hybrid,vehicle_class,testgroup,CAST(tests_count AS TEXT)":"CAST(id AS TEXT),manufacturer,carline,CAST(model_year AS TEXT),division,engine_family,certificate,exhaust_standard,evap_standard,'','','',''";order=m==0?"make,model,model_year,id":"manufacturer,carline,model_year,id";}
                try(Cursor c=db.rawQuery("SELECT COUNT(*) FROM "+from+" WHERE "+where,args.toArray(new String[0]))){if(c.moveToFirst())count=c.getInt(0);}
                args.add(Integer.toString(PAGE));args.add(Integer.toString(NationalRegistryQuery.page(requested,count)*PAGE));
                try(Cursor c=db.rawQuery("SELECT "+select+" FROM "+from+" WHERE "+where+" ORDER BY "+order+" LIMIT ? OFFSET ?",args.toArray(new String[0]))){while(c.moveToNext()){String[] row=new String[13];for(int i=0;i<13;i++)row[i]=c.isNull(i)?"":c.getString(i);found.add(row);}}
            }}catch(Exception ex){failure="Справочник не установлен или не прошёл проверку.";}
            int n=count;String error=failure;
            ui.post(()->{if(closed||!generation.isCurrent(ticket)||host.isDestroyed())return;total=n;page=NationalRegistryQuery.page(requested,n);rows.removeAllViews();state.setText(error.isEmpty()?n+" записей · страница "+(page+1)+" / "+Math.max(1,(n+PAGE-1)/PAGE):error);
                for(String[] x:found){LinearLayout row=new LinearLayout(host);row.setOrientation(LinearLayout.VERTICAL);pad(row,12,9);surface(row,PAPER,15,BORDER,false);TextView title=label(host,m==2?x[1]:join(x,1,2,3),15,INK,true);title.setMaxLines(2);title.setEllipsize(android.text.TextUtils.TruncateAt.END);add(row,title,0);
                    String detail=m==0?(x[4].isEmpty()?"":x[4]+" л · ")+join(x,5,6,7,8):m==1?join(x,4,5,6):"Измерение: "+x[2]+" g/mi · "+join(x,5,6,7);add(row,label(host,detail,12,MUTED,false),3);
                    if(m==0){add(row,label(host,"Семейство "+x[11]+" · "+x[12]+" строк испытаний",12,MUTED,false),3);row.setOnClickListener(v->openConfig(Integer.parseInt(x[0])));}
                    else row.setOnClickListener(v->{row.setOnClickListener(null);title.setMaxLines(Integer.MAX_VALUE);add(row,label(host,(m==2?"Сертификационный уровень: "+x[3]+" · стандарт: "+x[4]:join(x,7,8))+"\nhttps://www.epa.gov/compliance-and-fuel-economy-data/annual-certification-data-vehicles-engines-and-equipment",12,MUTED,false),5);});add(rows,row,6);}
                if(found.isEmpty()&&error.isEmpty())add(rows,label(host,"Нет совпадений.",14,MUTED,false),10);
                prev.setEnabled(page>0);next.setEnabled((page+1)*PAGE<total);
            });
        });
    }
}
