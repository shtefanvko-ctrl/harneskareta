package org.microcore.genesis.lab;

import android.app.Activity;
import android.os.*;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.text.*;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;
import java.util.concurrent.*;
import static org.microcore.genesis.lab.HomeStyle.*;

/** Local-only factual TSB index. Not repair instructions or VIN applicability. */
final class TsbRegistryPane {
    private static final int PAGE=40;
    private static final ExecutorService IO=Executors.newSingleThreadExecutor();
    private final Activity host;private final Runnable exit;private final Handler ui=new Handler(Looper.getMainLooper());
    private final RegistryQueryEpoch epoch=new RegistryQueryEpoch();
    private String query="";private int page,total,vehicleId;private boolean closed;private Runnable pending;private File checked;
    private LinearLayout rows;private TextView state,prev,next;private EditText input;
    TsbRegistryPane(Activity a,Bundle b,Runnable exit){host=a;this.exit=exit;if(b!=null){query=CatalogSnapshot.query(b.getString("query"));vehicleId=Math.max(0,b.getInt("vehicle"));page=Math.max(0,Math.min(10000,b.getInt("page")));}}
    Bundle save(){Bundle b=new Bundle();b.putString("query",query);b.putInt("vehicle",vehicleId);b.putInt("page",page);return b;}
    boolean back(){if(vehicleId==0)return false;vehicleId=0;page=0;load();return true;}
    void close(){closed=true;epoch.advance();if(pending!=null)ui.removeCallbacks(pending);}
    View create(){
        LinearLayout root=new LinearLayout(host);root.setOrientation(LinearLayout.VERTICAL);pad(root,16,8);root.setBackgroundColor(BACK);root.setFocusableInTouchMode(true);
        add(root,sectionHeader(host,"Техбюллетени","NHTSA · реестр документов",()->{if(!back())exit.run();}),0);
        add(root,label(host,"262 671 документов, 5 910 727 связей. США; не OEM, не инструкции и не гарантия совместимости по VIN.",12,MUTED,false),5);
        input=new EditText(host);input.setHint("Марка, модель, год (например Toyota Camry 2015)");input.setText(query);input.setTextSize(14);input.setSingleLine(true);input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(120)});pad(input,12,8);input.setMinHeight(dp(host,48));surface(input,PAPER,20,BORDER,false);add(root,input,5);
        state=label(host,"Открываю реестр…",13,MUTED,false);add(root,state,6);
        ScrollView scroll=new ScrollView(host);rows=new LinearLayout(host);rows.setOrientation(LinearLayout.VERTICAL);scroll.addView(rows);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout bar=new LinearLayout(host);prev=button("‹ Назад",()->{if(page>0){page--;load();}});next=button("Далее ›",()->{if((page+1)*PAGE<total){page++;load();}});bar.addView(prev,new LinearLayout.LayoutParams(0,-2,1));bar.addView(next,new LinearLayout.LayoutParams(0,-2,1));add(root,bar,4);
        input.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence s,int a,int c,int f){}public void onTextChanged(CharSequence s,int a,int b,int c){query=CatalogSnapshot.query(s.toString());vehicleId=0;page=0;epoch.advance();if(pending!=null)ui.removeCallbacks(pending);pending=()->load();ui.postDelayed(pending,300);}public void afterTextChanged(Editable e){}});
        root.requestFocus();load();return root;
    }
    private TextView button(String caption,Runnable action){TextView t=label(host,caption,14,ACCENT,true);pad(t,10,10);t.setMinHeight(dp(host,48));t.setGravity(Gravity.CENTER);surface(t,TINT,14,0,true);t.setOnClickListener(v->action.run());return t;}
    private static String checksum(File file)throws Exception{MessageDigest m=MessageDigest.getInstance("SHA-256");try(InputStream in=new FileInputStream(file)){byte[] buf=new byte[8192];int n;while((n=in.read(buf))!=-1)m.update(buf,0,n);}StringBuilder s=new StringBuilder();for(byte b:m.digest())s.append(String.format(Locale.ROOT,"%02x",b&255));return s.toString();}
    private File checkedFile()throws Exception{
        if(checked!=null&&checked.isFile())return checked;String base="nhtsa-tsb-packed",digest;
        try(InputStream in=host.getAssets().open(base+".sha256")){byte[] b=new byte[128];int n=in.read(b);digest=new String(b,0,n,StandardCharsets.UTF_8).trim();}
        if(!digest.matches("[a-f0-9]{64}"))throw new IOException("TSB digest");
        File f=new File(host.getFilesDir(),base+"-"+digest.substring(0,16)+".sqlite");
        if(!f.isFile()||!digest.equals(checksum(f))){
            File temp=File.createTempFile(base,".tmp",host.getFilesDir());
            try{try(InputStream in=host.getAssets().open(base+".sqlite");FileOutputStream out=new FileOutputStream(temp)){byte[] b=new byte[8192];int n;long bytes=0;while((n=in.read(b))!=-1){bytes+=n;if(bytes>64L*1024*1024)throw new IOException("TSB size limit");out.write(b,0,n);}out.getFD().sync();}
            if(!digest.equals(checksum(temp))||!temp.renameTo(f))throw new IOException("TSB copy");}finally{if(temp.exists())temp.delete();}
        }checked=f;return f;
    }
    private static String text(Cursor c,int col){return c.isNull(col)?"":c.getString(col);}
    private void load(){
        if(closed)return;int ticket=epoch.advance(),requested=page,selected=vehicleId;String q=query;state.setText("Читаю реестр…");prev.setEnabled(false);next.setEnabled(false);
        IO.execute(()->{if(!epoch.isCurrent(ticket))return;ArrayList<String[]> found=new ArrayList<>();int count=0;String failure="",vehicle="";
            try{File f=checkedFile();if(!epoch.isCurrent(ticket))return;
                try(SQLiteDatabase db=SQLiteDatabase.openDatabase(f.getAbsolutePath(),null,SQLiteDatabase.OPEN_READONLY)){
                    if(selected==0){
                        String where="v.search_text LIKE ? ESCAPE '\\'";String[] params={NationalRegistryQuery.like(q)};
                        try(Cursor c=db.rawQuery("SELECT COUNT(*) FROM vehicles v WHERE "+where,params)){if(c.moveToFirst())count=c.getInt(0);}
                        int offset=NationalRegistryQuery.page(requested,count)*PAGE;
                        try(Cursor c=db.rawQuery("SELECT v.id,v.make,v.model,v.model_year,p.bulletin_count,p.association_count FROM vehicles v JOIN packed_links p ON p.vehicle_id=v.id WHERE "+where+" ORDER BY v.make,v.model,v.model_year,v.id LIMIT ? OFFSET ?",new String[]{params[0],Integer.toString(PAGE),Integer.toString(offset)})){
                            while(c.moveToNext())found.add(new String[]{text(c,0),text(c,1)+" "+text(c,2)+" "+text(c,3),text(c,4)+" бюллетеней · "+text(c,5)+" связей",""});
                        }
                    }else{
                        List<TsbPackedLinks.Entry> links=Collections.emptyList();
                        try(Cursor c=db.rawQuery("SELECT v.make,v.model,v.model_year,p.association_count,p.bulletin_count,p.payload FROM vehicles v JOIN packed_links p ON p.vehicle_id=v.id WHERE v.id=?",new String[]{Integer.toString(selected)})){
                            if(c.moveToFirst()){vehicle=text(c,0)+" "+text(c,1)+" "+text(c,2);links=TsbPackedLinks.decode(c.getBlob(5),c.getInt(3),c.getInt(4));count=links.size();}
                        }
                        if(!epoch.isCurrent(ticket))return;
                        int from=NationalRegistryQuery.page(requested,count)*PAGE,to=Math.min(count,from+PAGE);
                        HashMap<Integer,String> components=new HashMap<>();
                        try(Cursor c=db.rawQuery("SELECT id,name FROM components",null)){while(c.moveToNext())components.put(c.getInt(0),text(c,1));}
                        for(int i=from;i<to;i++){
                            TsbPackedLinks.Entry entry=links.get(i);if(!epoch.isCurrent(ticket))return;
                            try(Cursor c=db.rawQuery("SELECT nhtsa_id,document_id,communication_date,communication_type FROM bulletins WHERE id=?",new String[]{Integer.toString(entry.bulletin)})){
                                if(!c.moveToFirst())throw new IOException("missing bulletin");
                                List<String> names=new ArrayList<>();for(int id:entry.components){String name=components.get(id);if(name!=null&&!name.isEmpty())names.add(name);}
                                found.add(new String[]{text(c,0),text(c,1).isEmpty()?"NHTSA "+text(c,0):text(c,1),text(c,2)+" · "+text(c,3),String.join(" · ",names)});
                            }
                        }
                    }
                }
            }catch(Exception ex){failure="Реестр недоступен или не прошёл проверку.";}
            int n=count;String error=failure,name=vehicle;
            ui.post(()->{if(closed||!epoch.isCurrent(ticket)||host.isDestroyed())return;total=n;page=NationalRegistryQuery.page(requested,n);rows.removeAllViews();state.setText(error.isEmpty()?(selected==0?"Автомобили: ":name+" · бюллетени: ")+n+" · "+(page+1)+"/"+Math.max(1,(n+PAGE-1)/PAGE):error);
                if(selected!=0)add(rows,button("‹ К автомобилям",()->back()),5);
                for(String[] x:found){LinearLayout row=new LinearLayout(host);row.setOrientation(LinearLayout.VERTICAL);pad(row,12,9);surface(row,PAPER,15,BORDER,false);TextView title=label(host,x[1],15,INK,true);title.setMaxLines(2);title.setEllipsize(TextUtils.TruncateAt.END);add(row,title,0);add(row,label(host,x[2],12,MUTED,false),3);
                    if(selected==0)row.setOnClickListener(v->{vehicleId=Integer.parseInt(x[0]);page=0;load();});
                    else row.setOnClickListener(v->{row.setOnClickListener(null);title.setMaxLines(Integer.MAX_VALUE);add(row,label(host,"NHTSA ID "+x[0]+"\n"+x[3]+"\nИсточник: NHTSA, 24.12.2026. Применимость к VIN не подтверждена.",12,MUTED,false),5);});
                    add(rows,row,6);}
                if(found.isEmpty()&&error.isEmpty())add(rows,label(host,"Нет совпадений.",14,MUTED,false),10);
                prev.setEnabled(page>0);next.setEnabled((page+1)*PAGE<total);
            });
        });
    }
}
