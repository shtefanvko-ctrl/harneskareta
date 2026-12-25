package org.microcore.genesis.lab;
import android.app.Activity;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.os.*;
import android.view.*;
import android.widget.*;
import android.text.*;
import java.io.*;

import java.util.*;
import java.util.concurrent.*;
import static org.microcore.genesis.lab.HomeStyle.*;

/** Source registry, not vehicle fitment. Bounded paginated read-only queries on a separate verified database. */
final class ProductRegistryPane {
    private static final int PAGE=NationalRegistryQuery.PAGE;
    static final String KZ="kz-food-products-mobile",WORLD="global-products-mobile",KZ_SHA="a98de941c2e9fe076b48f743c49fb2f6adb17802dbb211bdca72b9954b779e6d",WORLD_SHA="f9a0445c4705980d923e5cbae24b5531b28a14eb17dd0d141983b61e3c7a70b9";
    private static final long KZ_SIZE=135168,WORLD_SIZE=30433280;
    private static final ExecutorService IO=Executors.newSingleThreadExecutor();
    private final Activity host;private final CatalogReaderBridge bridge;private final Runnable exit;private final Handler ui=new Handler(Looper.getMainLooper());
    private LinearLayout rows;private TextView state,prev,next,provenance;
    private final RegistryQueryEpoch generation=new RegistryQueryEpoch();
    private String query="";private int page,total;private boolean worldwide;private TextView notice;
    private boolean closed;
    private Runnable pending;
    ProductRegistryPane(Activity host,Bundle b,Runnable exit){this.host=host;bridge=new CatalogReaderBridge(host);this.exit=exit;if(b!=null){query=CatalogSnapshot.query(b.getString("query"));page=Math.max(0,b.getInt("page"));worldwide=b.getBoolean("worldwide",false);}}
    Bundle save(){Bundle b=new Bundle();b.putString("query",query);b.putInt("page",page);b.putBoolean("worldwide",worldwide);return b;}
    void close(){closed=true;generation.advance();if(pending!=null)ui.removeCallbacks(pending);}
    View create(){
        LinearLayout root=new LinearLayout(host);root.setOrientation(LinearLayout.VERTICAL);pad(root,16,8);root.setBackgroundColor(ThemeStore.background(root.getContext(),BACK));root.setFocusableInTouchMode(true);
        add(root,sectionHeader(host,"Товарный реестр","Open Food Facts / Open Prices",exit),0);
        LinearLayout tabs=new LinearLayout(host);tabs.addView(button("Казахстан",()->switchMode(false)),new LinearLayout.LayoutParams(0,-2,1));tabs.addView(button("Мировой реестр",()->switchMode(true)),new LinearLayout.LayoutParams(0,-2,1));add(root,tabs,4);notice=label(host,notice(),13,MUTED,false);add(root,notice,7);
        EditText input=new EditText(host);input.setHint("Штрихкод, товар, бренд");input.setText(query);input.setTextSize(14);input.setSingleLine(true);input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(120)});pad(input,12,8);input.setMinHeight(dp(host,48));surface(input,PAPER,20,BORDER,false);add(root,input,7);
        provenance=label(host,"Источник проверяется…",13,MUTED,true);add(root,provenance,4);
        state=label(host,"Открываю реестр…",13,MUTED,false);add(root,state,6);
        ScrollView scroll=new ScrollView(host);rows=new LinearLayout(host);rows.setOrientation(LinearLayout.VERTICAL);scroll.addView(rows);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout bar=new LinearLayout(host);bar.setGravity(Gravity.CENTER_VERTICAL);
        prev=button("‹ Назад",()->{if(page>0){page--;load();}});next=button("Далее ›",()->{if((page+1)*PAGE<total){page++;load();}});bar.addView(prev,new LinearLayout.LayoutParams(0,-2,1));bar.addView(next,new LinearLayout.LayoutParams(0,-2,1));add(root,bar,5);
        input.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence s,int a,int c,int f){}public void onTextChanged(CharSequence s,int a,int b,int c){query=CatalogSnapshot.query(s.toString());page=0;generation.advance();if(pending!=null)ui.removeCallbacks(pending);pending=()->load();ui.postDelayed(pending,250);}public void afterTextChanged(Editable e){}});
        root.requestFocus();load();return root;
    }
    private String notice(){return worldwide?"© Open Food Facts / Open Prices · ODbL. Мировой поисковый набор; полный поиск по штрихкоду — отдельный раздел. Не наличие в Казахстане.":"© Open Food Facts / Open Prices · ODbL. Карточки с привязкой к Казахстану либо наблюдением цены; не обещание наличия.";}
    private void switchMode(boolean other){if(worldwide==other)return;worldwide=other;page=0;notice.setText(notice());load();}
    private TextView button(String caption,Runnable action){TextView t=label(host,caption,14,ACCENT,true);pad(t,10,10);t.setMinHeight(dp(host,48));t.setGravity(Gravity.CENTER);surface(t,TINT,14,0,true);t.setOnClickListener(v->action.run());return t;}
    private SQLiteDatabase open(CatalogReadSelection.Selected chosen,boolean world)throws Exception{ return openRead(host,bridge,chosen,world); }
    static SQLiteDatabase openRead(Activity host,CatalogReaderBridge bridge,CatalogReadSelection.Selected chosen,boolean world)throws Exception{
        String id=world?WORLD:KZ;
        if(chosen.source==CatalogReadSelection.Source.BUNDLED_ARCHIVE)return SQLiteDatabase.openDatabase(CatalogSealedArchive.open(host,id,world?WORLD_SIZE:KZ_SIZE,world?WORLD_SHA:KZ_SHA).getAbsolutePath(),null,SQLiteDatabase.OPEN_READONLY);
        return bridge.openSignedDatabase(chosen,id);
    }
    private void load(){
        if(closed)return;int request=generation.advance(),requestedPage=page;String q=query;boolean world=worldwide;state.setText("Читаю реестр…");provenance.setText("Источник проверяется…");rows.removeAllViews();prev.setEnabled(false);next.setEnabled(false);
        IO.execute(()->{
            if(!generation.isCurrent(request))return;
            ArrayList<String[]> found=new ArrayList<>();int count=0;String failure="",source="";
            try{String id=world?WORLD:KZ;CatalogReadSelection.Selected chosen=bridge.select(id);
                if(chosen.source==CatalogReadSelection.Source.UNAVAILABLE)throw new IOException("catalog unavailable");
                source=CatalogReaderSource.label(chosen,world?"Open Food Facts · мир":"Open Food Facts / Open Prices · Казахстан");
                if(!generation.isCurrent(request))return;try(SQLiteDatabase db=open(chosen,world)){
                String where="search_text LIKE ? ESCAPE '\\'";
                String[] args={NationalRegistryQuery.like(q)};
                try(Cursor c=db.rawQuery("SELECT COUNT(*) FROM products WHERE "+where,args)){if(c.moveToFirst())count=c.getInt(0);}
                int offset=NationalRegistryQuery.page(requestedPage,count)*PAGE;
                String[] a=Arrays.copyOf(args,3);a[1]=Integer.toString(PAGE);a[2]=Integer.toString(offset);
                try(Cursor c=db.rawQuery("SELECT code,name,brand,quantity,category FROM products WHERE "+where+" ORDER BY CASE WHEN name='' THEN 1 ELSE 0 END,code LIMIT ? OFFSET ?",a)){while(c.moveToNext()){String[] row=new String[5];for(int i=0;i<5;i++)row[i]=c.isNull(i)?"":c.getString(i);found.add(row);}}
            }bridge.requireStillSelected(chosen,id);
            }catch(Exception e){found.clear();count=0;source="Источник недоступен";failure="storage".equals(e.getMessage())?"Недостаточно места для локальной копии.":"Товарный реестр не установлен, изменился или не прошёл проверку. Результат неизвестен.";}
            int n=count;String error=failure,verifiedSource=source;
            ui.post(()->{if(closed||!generation.isCurrent(request)||host.isDestroyed())return;total=n;page=NationalRegistryQuery.page(requestedPage,n);rows.removeAllViews();provenance.setText(verifiedSource);state.setText(error.isEmpty()?n+" записей · страница "+(page+1)+" / "+Math.max(1,(n+PAGE-1)/PAGE)+" · справочные записи":error);
                for(String[] x:found){LinearLayout row=new LinearLayout(host);row.setOrientation(LinearLayout.VERTICAL);pad(row,12,9);surface(row,PAPER,15,BORDER,false);TextView title=label(host,x[1].isEmpty()?"Название не указано":x[1],15,INK,true);title.setMaxLines(2);title.setEllipsize(android.text.TextUtils.TruncateAt.END);add(row,title,0);add(row,label(host,x[0]+" · "+x[2]+" · "+x[3],12,MUTED,false),3);row.setOnClickListener(v->{row.setOnClickListener(null);title.setMaxLines(Integer.MAX_VALUE);add(row,label(host,x[4]+"\nOpen Food Facts / Open Prices · ODbL",12,MUTED,false),3);});add(rows,row,6);}
                if(found.isEmpty()&&error.isEmpty())add(rows,label(host,"Нет совпадений.",14,MUTED,false),10);
                prev.setEnabled(error.isEmpty()&&page>0);next.setEnabled(error.isEmpty()&&(page+1)*PAGE<total);
            });
        });
    }
}
