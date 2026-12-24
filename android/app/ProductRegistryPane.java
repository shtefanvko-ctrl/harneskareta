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
final class ProductRegistryPane {
    private static final int PAGE=NationalRegistryQuery.PAGE;
    private static final ExecutorService IO=Executors.newSingleThreadExecutor();
    private final Activity host;private final Runnable exit;private final Handler ui=new Handler(Looper.getMainLooper());
    private LinearLayout rows;private TextView state,prev,next;
    private final RegistryQueryEpoch generation=new RegistryQueryEpoch();
    private String query="";private int page,total;private boolean worldwide;private TextView notice;
    private boolean closed;
    private Runnable pending;
    ProductRegistryPane(Activity host,Bundle b,Runnable exit){this.host=host;this.exit=exit;if(b!=null){query=CatalogSnapshot.query(b.getString("query"));page=Math.max(0,b.getInt("page"));worldwide=b.getBoolean("worldwide",false);}}
    Bundle save(){Bundle b=new Bundle();b.putString("query",query);b.putInt("page",page);b.putBoolean("worldwide",worldwide);return b;}
    void close(){closed=true;generation.advance();if(pending!=null)ui.removeCallbacks(pending);}
    View create(){
        LinearLayout root=new LinearLayout(host);root.setOrientation(LinearLayout.VERTICAL);pad(root,16,8);root.setBackgroundColor(BACK);root.setFocusableInTouchMode(true);
        add(root,sectionHeader(host,"Товарный реестр","Open Food Facts / Open Prices",exit),0);
        LinearLayout tabs=new LinearLayout(host);tabs.addView(button("Казахстан",()->switchMode(false)),new LinearLayout.LayoutParams(0,-2,1));tabs.addView(button("Мировой реестр",()->switchMode(true)),new LinearLayout.LayoutParams(0,-2,1));add(root,tabs,4);notice=label(host,notice(),13,MUTED,false);add(root,notice,7);
        EditText input=new EditText(host);input.setHint("Штрихкод, товар, бренд");input.setText(query);input.setTextSize(14);input.setSingleLine(true);input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(120)});pad(input,12,8);input.setMinHeight(dp(host,48));surface(input,PAPER,20,BORDER,false);add(root,input,7);
        state=label(host,"Открываю реестр…",13,MUTED,false);add(root,state,6);
        ScrollView scroll=new ScrollView(host);rows=new LinearLayout(host);rows.setOrientation(LinearLayout.VERTICAL);scroll.addView(rows);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout bar=new LinearLayout(host);bar.setGravity(Gravity.CENTER_VERTICAL);
        prev=button("‹ Назад",()->{if(page>0){page--;load();}});next=button("Далее ›",()->{if((page+1)*PAGE<total){page++;load();}});bar.addView(prev,new LinearLayout.LayoutParams(0,-2,1));bar.addView(next,new LinearLayout.LayoutParams(0,-2,1));add(root,bar,5);
        input.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence s,int a,int c,int f){}public void onTextChanged(CharSequence s,int a,int b,int c){query=CatalogSnapshot.query(s.toString());page=0;generation.advance();if(pending!=null)ui.removeCallbacks(pending);pending=()->load();ui.postDelayed(pending,250);}public void afterTextChanged(Editable e){}});
        root.requestFocus();load();return root;
    }
    private String notice(){return worldwide?"© Open Food Facts / Open Prices · ODbL. Мировые товарные коды, не наличие в Казахстане.":"© Open Food Facts / Open Prices · ODbL. Карточки с привязкой к Казахстану либо наблюдением цены; не обещание наличия.";}
    private void switchMode(boolean other){if(worldwide==other)return;worldwide=other;page=0;notice.setText(notice());load();}
    private TextView button(String caption,Runnable action){TextView t=label(host,caption,14,ACCENT,true);pad(t,10,10);t.setMinHeight(dp(host,48));t.setGravity(Gravity.CENTER);surface(t,TINT,14,0,true);t.setOnClickListener(v->action.run());return t;}
    private static String hash(File file)throws Exception{
        MessageDigest m=MessageDigest.getInstance("SHA-256");try(InputStream in=new FileInputStream(file)){byte[] buf=new byte[8192];int n;while((n=in.read(buf))!=-1)m.update(buf,0,n);}
        StringBuilder s=new StringBuilder();for(byte b:m.digest())s.append(String.format(Locale.ROOT,"%02x",b&255));return s.toString();
    }
    private File checkedFile(boolean world)throws Exception{
        String base=world?"global-products-mobile":"kz-food-products-mobile",digest;
        try(InputStream in=host.getAssets().open(base+".sha256")){byte[] b=new byte[128];int n=in.read(b);digest=new String(b,0,n,StandardCharsets.UTF_8).trim();}
        if(!digest.matches("[a-f0-9]{64}"))throw new IOException("Raw checksum");
        File file=new File(host.getFilesDir(),base+"-"+digest.substring(0,16)+".sqlite");
        if(!file.isFile()||!digest.equals(hash(file))){
            File temp=File.createTempFile(base+"-",".tmp",host.getFilesDir());
            try{try(InputStream in=host.getAssets().open(base+".sqlite");FileOutputStream out=new FileOutputStream(temp)){byte[] b=new byte[8192];int n;long total=0;while((n=in.read(b))!=-1){total+=n;if(total>40*1024*1024)throw new IOException("Raw DB size");out.write(b,0,n);}out.getFD().sync();}
                if(!digest.equals(hash(temp))||!temp.renameTo(file))throw new IOException("Raw DB checksum/copy");
            }finally{if(temp.exists())temp.delete();}
        }
        return file;
    }
    private void load(){
        if(closed)return;int request=generation.advance(),requestedPage=page;String q=query;boolean world=worldwide;state.setText("Читаю реестр…");prev.setEnabled(false);next.setEnabled(false);
        IO.execute(()->{
            if(!generation.isCurrent(request))return;
            ArrayList<String[]> found=new ArrayList<>();int count=0;String failure="";
            try{File f=checkedFile(world);if(!generation.isCurrent(request))return;try(SQLiteDatabase db=SQLiteDatabase.openDatabase(f.getAbsolutePath(),null,SQLiteDatabase.OPEN_READONLY)){
                String where="search_text LIKE ? ESCAPE '\\'";
                String[] args={NationalRegistryQuery.like(q)};
                try(Cursor c=db.rawQuery("SELECT COUNT(*) FROM products WHERE "+where,args)){if(c.moveToFirst())count=c.getInt(0);}
                int offset=NationalRegistryQuery.page(requestedPage,count)*PAGE;
                String[] a=Arrays.copyOf(args,3);a[1]=Integer.toString(PAGE);a[2]=Integer.toString(offset);
                try(Cursor c=db.rawQuery("SELECT code,name,brand,quantity,category FROM products WHERE "+where+" ORDER BY CASE WHEN name='' THEN 1 ELSE 0 END,code LIMIT ? OFFSET ?",a)){while(c.moveToNext()){String[] row=new String[5];for(int i=0;i<5;i++)row[i]=c.getString(i);found.add(row);}}
            }}catch(Exception e){failure="Товарный реестр не установлен или не прошёл проверку.";}
            int n=count;String error=failure;
            ui.post(()->{if(closed||!generation.isCurrent(request)||host.isDestroyed())return;total=n;page=NationalRegistryQuery.page(requestedPage,n);rows.removeAllViews();state.setText(error.isEmpty()?n+" записей · страница "+(page+1)+" / "+Math.max(1,(n+PAGE-1)/PAGE)+" · справочные записи":error);
                for(String[] x:found){LinearLayout row=new LinearLayout(host);row.setOrientation(LinearLayout.VERTICAL);pad(row,12,9);surface(row,PAPER,15,BORDER,false);TextView title=label(host,x[1].isEmpty()?"Название не указано":x[1],15,INK,true);title.setMaxLines(2);title.setEllipsize(android.text.TextUtils.TruncateAt.END);add(row,title,0);add(row,label(host,x[0]+" · "+x[2]+" · "+x[3],12,MUTED,false),3);row.setOnClickListener(v->{row.setOnClickListener(null);title.setMaxLines(Integer.MAX_VALUE);add(row,label(host,x[4]+"\nOpen Food Facts / Open Prices · ODbL",12,MUTED,false),3);});add(rows,row,6);}
                if(found.isEmpty()&&error.isEmpty())add(rows,label(host,"Нет совпадений.",14,MUTED,false),10);
                prev.setEnabled(page>0);next.setEnabled((page+1)*PAGE<total);
            });
        });
    }
}
