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

/** Source registry, not vehicle fitment. Bounded paginated read-only queries on a separate verified database. */
final class RawVehiclePane {
    private static final int PAGE=RawVehicleQuery.PAGE;
    private static final ExecutorService IO=Executors.newSingleThreadExecutor();
    private final Activity host;private final Runnable exit;private final Handler ui=new Handler(Looper.getMainLooper());
    private LinearLayout rows;private TextView state,prev,next;
    private final RegistryQueryEpoch generation=new RegistryQueryEpoch();
    private String query="";private int page,total;
    private boolean closed;
    private Runnable pending;
    RawVehiclePane(Activity host,Bundle b,Runnable exit){this.host=host;this.exit=exit;if(b!=null){query=CatalogSnapshot.query(b.getString("query"));page=Math.max(0,Math.min(1000,b.getInt("page")));}}
    Bundle save(){Bundle b=new Bundle();b.putString("query",query);b.putInt("page",page);return b;}
    void close(){closed=true;generation.advance();if(pending!=null)ui.removeCallbacks(pending);}
    View create(){
        LinearLayout root=new LinearLayout(host);root.setOrientation(LinearLayout.VERTICAL);pad(root,16,8);root.setBackgroundColor(BACK);root.setFocusableInTouchMode(true);
        add(root,sectionHeader(host,"Сырой реестр","NHTSA vPIC · все типы транспорта",exit),0);
        add(root,label(host,"Исходные записи моделей. Тип, поколение, двигатель и совместимость конкретной записи не подтверждены.",13,MUTED,false),7);
        EditText input=new EditText(host);input.setHint("Марка, модель или ID");input.setText(query);input.setTextSize(14);input.setSingleLine(true);input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(120)});pad(input,12,8);input.setMinHeight(dp(host,48));surface(input,PAPER,20,BORDER,false);add(root,input,7);
        state=label(host,"Открываю реестр…",13,MUTED,false);add(root,state,6);
        ScrollView scroll=new ScrollView(host);rows=new LinearLayout(host);rows.setOrientation(LinearLayout.VERTICAL);scroll.addView(rows);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout bar=new LinearLayout(host);bar.setGravity(Gravity.CENTER_VERTICAL);
        prev=button("‹ Назад",()->{if(page>0){page--;load();}});next=button("Далее ›",()->{if((page+1)*PAGE<total){page++;load();}});bar.addView(prev,new LinearLayout.LayoutParams(0,-2,1));bar.addView(next,new LinearLayout.LayoutParams(0,-2,1));add(root,bar,5);
        input.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence s,int a,int c,int f){}public void onTextChanged(CharSequence s,int a,int b,int c){query=CatalogSnapshot.query(s.toString());page=0;generation.advance();if(pending!=null)ui.removeCallbacks(pending);pending=()->load();ui.postDelayed(pending,250);}public void afterTextChanged(Editable e){}});
        root.requestFocus();load();return root;
    }
    private TextView button(String caption,Runnable action){TextView t=label(host,caption,14,ACCENT,true);pad(t,10,10);t.setMinHeight(dp(host,48));t.setGravity(Gravity.CENTER);surface(t,TINT,14,0,true);t.setOnClickListener(v->action.run());return t;}
    private static String hash(File file)throws Exception{
        MessageDigest m=MessageDigest.getInstance("SHA-256");try(InputStream in=new FileInputStream(file)){byte[] buf=new byte[8192];int n;while((n=in.read(buf))!=-1)m.update(buf,0,n);}
        StringBuilder s=new StringBuilder();for(byte b:m.digest())s.append(String.format(Locale.ROOT,"%02x",b&255));return s.toString();
    }
    private File checkedFile()throws Exception{
        String digest;
        try(InputStream in=host.getAssets().open("vpic-raw.sha256")){byte[] b=new byte[128];int n=in.read(b);digest=new String(b,0,n,StandardCharsets.UTF_8).trim();}
        if(!digest.matches("[a-f0-9]{64}"))throw new IOException("Raw checksum");
        File file=new File(host.getFilesDir(),"vpic-raw-"+digest.substring(0,16)+".sqlite");
        if(!file.isFile()||!digest.equals(hash(file))){
            File temp=File.createTempFile("vpic-raw-",".tmp",host.getFilesDir());
            try{try(InputStream in=host.getAssets().open("vpic-raw.sqlite");FileOutputStream out=new FileOutputStream(temp)){byte[] b=new byte[8192];int n;long total=0;while((n=in.read(b))!=-1){total+=n;if(total>12*1024*1024)throw new IOException("Raw DB size");out.write(b,0,n);}out.getFD().sync();}
                if(!digest.equals(hash(temp))||!temp.renameTo(file))throw new IOException("Raw DB checksum/copy");
            }finally{if(temp.exists())temp.delete();}
        }
        return file;
    }
    private void load(){
        if(closed)return;int request=generation.advance(),requestedPage=page;String q=query;state.setText("Читаю реестр…");prev.setEnabled(false);next.setEnabled(false);
        IO.execute(()->{
            if(!generation.isCurrent(request))return;
            ArrayList<String[]> found=new ArrayList<>();int count=0;String failure="";
            try{File f=checkedFile();if(!generation.isCurrent(request))return;try(SQLiteDatabase db=SQLiteDatabase.openDatabase(f.getAbsolutePath(),null,SQLiteDatabase.OPEN_READONLY)){
                String where=RawVehicleQuery.WHERE;
                String[] args=RawVehicleQuery.args(q);
                try(Cursor c=db.rawQuery("SELECT COUNT(*) FROM vehicle_model_raw WHERE "+where,args)){if(c.moveToFirst())count=c.getInt(0);}
                int offset=RawVehicleQuery.page(requestedPage,count)*PAGE;
                String[] a=Arrays.copyOf(args,6);a[4]=Integer.toString(PAGE);a[5]=Integer.toString(offset);
                try(Cursor c=db.rawQuery("SELECT make_name,model_name,make_id,model_id FROM vehicle_model_raw WHERE "+where+" ORDER BY make_name COLLATE NOCASE,model_name COLLATE NOCASE,model_id LIMIT ? OFFSET ?",a)){while(c.moveToNext())found.add(new String[]{c.getString(0),c.getString(1),c.getString(2),c.getString(3)});}
            }}catch(Exception e){failure="Исходный реестр не установлен или не прошёл проверку.";}
            int n=count;String error=failure;
            ui.post(()->{if(closed||!generation.isCurrent(request)||host.isDestroyed())return;total=n;page=RawVehicleQuery.page(requestedPage,n);rows.removeAllViews();state.setText(error.isEmpty()?n+" записей · страница "+(page+1)+" / "+Math.max(1,(n+PAGE-1)/PAGE)+" · снимок 24.12.2026":error);
                for(String[] x:found){LinearLayout row=new LinearLayout(host);row.setOrientation(LinearLayout.VERTICAL);pad(row,12,9);surface(row,PAPER,15,BORDER,false);add(row,label(host,x[0]+" "+x[1],16,INK,true),0);add(row,label(host,"Make ID "+x[2]+" · Model ID "+x[3],12,MUTED,false),3);add(rows,row,6);}
                if(found.isEmpty()&&error.isEmpty())add(rows,label(host,"Нет совпадений.",14,MUTED,false),10);
                prev.setEnabled(page>0);next.setEnabled((page+1)*PAGE<total);
            });
        });
    }
}
