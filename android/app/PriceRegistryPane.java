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
final class PriceRegistryPane {
    private static final int PAGE=NationalRegistryQuery.PAGE;
    private static final ExecutorService IO=Executors.newSingleThreadExecutor();
    private final Activity host;private final CatalogReaderBridge bridge;private final Runnable exit;private final Handler ui=new Handler(Looper.getMainLooper());
    private LinearLayout rows;private TextView state,prev,next,notice;private CheckBox city;
    private final RegistryQueryEpoch generation=new RegistryQueryEpoch();
    private String query="";private int page,total;private boolean cityOnly=true;private int mode;
    private boolean closed;
    private Runnable pending;
    PriceRegistryPane(Activity host,Bundle b,Runnable exit){this.host=host;bridge=new CatalogReaderBridge(host);this.exit=exit;if(b!=null){query=CatalogSnapshot.query(b.getString("query"));page=Math.max(0,Math.min(1000,b.getInt("page")));cityOnly=b.getBoolean("cityOnly",true);mode=Math.max(0,Math.min(2,b.getInt("mode")));}}
    Bundle save(){Bundle b=new Bundle();b.putString("query",query);b.putInt("page",page);b.putBoolean("cityOnly",cityOnly);b.putInt("mode",mode);return b;}
    void close(){closed=true;generation.advance();if(pending!=null)ui.removeCallbacks(pending);}
    View create(){
        LinearLayout root=new LinearLayout(host);root.setOrientation(LinearLayout.VERTICAL);pad(root,16,8);root.setBackgroundColor(ThemeStore.background(root.getContext(),BACK));root.setFocusableInTouchMode(true);
        add(root,sectionHeader(host,"Цены","Независимые источники и даты",exit),0);
        LinearLayout tabs=new LinearLayout(host);tabs.addView(button("БНС",()->switchMode(0)),new LinearLayout.LayoutParams(0,-2,1));tabs.addView(button("Open Prices",()->switchMode(1)),new LinearLayout.LayoutParams(0,-2,1));tabs.addView(button("Архив",()->switchMode(2)),new LinearLayout.LayoutParams(0,-2,1));add(root,tabs,4);notice=label(host,notice(),13,MUTED,false);add(root,notice,7);
        city=new CheckBox(host);city.setText("Только Усть-Каменогорск");city.setChecked(cityOnly);add(root,city,3);
        EditText input=new EditText(host);input.setHint("Товар, услуга, город или месяц");input.setText(query);input.setTextSize(14);input.setSingleLine(true);input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(120)});pad(input,12,8);input.setMinHeight(dp(host,48));surface(input,PAPER,20,BORDER,false);add(root,input,7);
        state=label(host,"Открываю реестр…",13,MUTED,false);add(root,state,6);
        ScrollView scroll=new ScrollView(host);rows=new LinearLayout(host);rows.setOrientation(LinearLayout.VERTICAL);scroll.addView(rows);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout bar=new LinearLayout(host);bar.setGravity(Gravity.CENTER_VERTICAL);
        prev=button("‹ Назад",()->{if(page>0){page--;load();}});next=button("Далее ›",()->{if((page+1)*PAGE<total){page++;load();}});bar.addView(prev,new LinearLayout.LayoutParams(0,-2,1));bar.addView(next,new LinearLayout.LayoutParams(0,-2,1));add(root,bar,5);
        input.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence s,int a,int c,int f){}public void onTextChanged(CharSequence s,int a,int b,int c){query=CatalogSnapshot.query(s.toString());page=0;generation.advance();if(pending!=null)ui.removeCallbacks(pending);pending=()->load();ui.postDelayed(pending,250);}public void afterTextChanged(Editable e){}});
        city.setOnCheckedChangeListener((v,checked)->{cityOnly=checked;page=0;load();});root.requestFocus();load();return root;
    }
    private String notice(){return mode==2?"Архивные наблюдения, не текущие предложения. Ошибочная географическая применимость исключена из местного сравнения; источник и история сохраняются.":mode==1?"Open Prices · © Open Food Facts contributors · ODbL. Исторические наблюдения, не актуальные ценники.":"Средние розничные цены и тарифы БНС за месяц, не предложение конкретного продавца или цена KARETA.";}
    private void switchMode(int other){if(mode==other)return;mode=other;page=0;notice.setText(notice());if(cityOnly){city.setChecked(false);}else load();}
    private TextView button(String caption,Runnable action){TextView t=label(host,caption,14,ACCENT,true);pad(t,10,10);t.setMinHeight(dp(host,48));t.setGravity(Gravity.CENTER);surface(t,TINT,14,0,true);t.setOnClickListener(v->action.run());return t;}
    private static String hash(File file)throws Exception{
        MessageDigest m=MessageDigest.getInstance("SHA-256");try(InputStream in=new FileInputStream(file)){byte[] buf=new byte[8192];int n;while((n=in.read(buf))!=-1)m.update(buf,0,n);}
        StringBuilder s=new StringBuilder();for(byte b:m.digest())s.append(String.format(Locale.ROOT,"%02x",b&255));return s.toString();
    }
    private String base(int mode){return mode==2?"archive-reference-prices":mode==1?"open-observed-prices":"national-prices";}
    private File checkedFile(int mode)throws Exception{
        // Sealed .85 fallback only. New/revised archives enter through signed snapshots.
        if(mode==0)return CatalogSealedArchive.open(host,base(mode),19755008L,"177219f6b44c29e71e6f068cbb0a388c128ef006580d1c703c071b7be166f97e");
        if(mode==1)return CatalogSealedArchive.open(host,base(mode),241664L,"a739a3ee24d4192d08107c82064894dead599f5c7b5a3536ff5bdcb2c9ea4ae5");
        return CatalogSealedArchive.open(host,base(mode),364544L,ArchivePricePolicy.ORIGINAL);
    }
    private void load(){
        if(closed)return;int request=generation.advance(),requestedPage=page;String q=query;boolean local=cityOnly;int selectedMode=mode;boolean obs=selectedMode==1;rows.removeAllViews();state.setText("Читаю реестр…");prev.setEnabled(false);next.setEnabled(false);
        IO.execute(()->{
            if(!generation.isCurrent(request))return;
            ArrayList<String[]> found=new ArrayList<>();int count=0;String failure="",source="";
            try{
                String base=base(selectedMode);CatalogReadSelection.Selected chosen=bridge.select(base);
                if(chosen.source==CatalogReadSelection.Source.UNAVAILABLE)throw new IOException("источник недоступен");
                boolean bundled=chosen.source==CatalogReadSelection.Source.BUNDLED_ARCHIVE;
                File f=bundled?checkedFile(selectedMode):chosen.signedPath(base).toFile();
                if(!generation.isCurrent(request))return;
                source=bundled?"Встроенный архив":(chosen.source==CatalogReadSelection.Source.SIGNED_PREVIOUS?"Предыдущий проверенный снимок ":"Подписанный снимок ")+chosen.generation+" · "+chosen.manifestDigest.substring(0,12);
                try(SQLiteDatabase db=bundled?SQLiteDatabase.openDatabase(f.getAbsolutePath(),null,SQLiteDatabase.OPEN_READONLY):bridge.openSignedDatabase(chosen,base)){
                String where="search_text LIKE ? ESCAPE '\\'"+(local?" AND city=?":"");
                ArchivePricePolicy policy=selectedMode==2?ArchivePricePolicy.inspect(db,hash(f)):null;
                if(local&&policy!=null)where+=policy.localWhere();
                String like=NationalRegistryQuery.like(q);String[] args=local?new String[]{like,"Усть-Каменогорск"}:new String[]{like};
                try(Cursor c=db.rawQuery("SELECT COUNT(*) FROM prices p WHERE "+where,args)){if(c.moveToFirst())count=c.getInt(0);}
                int offset=NationalRegistryQuery.page(requestedPage,count)*PAGE;
                String[] a=Arrays.copyOf(args,args.length+2);a[args.length]=Integer.toString(PAGE);a[args.length+1]=Integer.toString(offset);
                try(Cursor c=db.rawQuery("SELECT item,price_kzt,city,period,unit_note,publication_date,footnote,source_url,"+(policy==null?"''":policy.warningColumn())+" FROM prices p WHERE "+where+" ORDER BY period DESC,city,item LIMIT ? OFFSET ?",a)){while(c.moveToNext()){String[] x=new String[9];for(int i=0;i<x.length;i++)x[i]=c.getString(i);found.add(x);}}
                }
                bridge.requireStillSelected(chosen,base);
            }catch(Exception e){found.clear();count=0;source="Источник недоступен";failure="локальная применимость архива не подтверждена".equals(e.getMessage())?"Локальная применимость архива не подтверждена. Отключите фильтр города для истории.":"База цен не установлена или не прошла проверку.";}
            int n=count;String error=failure,verifiedSource=source;
            ui.post(()->{if(closed||!generation.isCurrent(request)||host.isDestroyed())return;total=n;page=NationalRegistryQuery.page(requestedPage,n);rows.removeAllViews();state.setText(error.isEmpty()?n+" записей · страница "+(page+1)+" / "+Math.max(1,(n+PAGE-1)/PAGE)+" · "+(selectedMode==2?"архивные цены":obs?"Open Prices":"средние цены БНС")+" · "+verifiedSource:error);
                for(String[] x:found){LinearLayout row=new LinearLayout(host);row.setOrientation(LinearLayout.VERTICAL);pad(row,12,9);surface(row,PAPER,15,BORDER,false);TextView title=label(host,x[0],15,INK,true);title.setMaxLines(2);title.setEllipsize(android.text.TextUtils.TruncateAt.END);add(row,title,0);add(row,label(host,x[1]+(selectedMode==2?"":" ₸")+" · "+(x[2].isEmpty()?"Город не указан":x[2])+" · "+x[3],14,ACCENT,true),3);add(row,label(host,x[4],12,MUTED,false),3);if(x[8]!=null&&!x[8].isEmpty())add(row,label(host,x[8],12,WARNING,true),4);row.setOnClickListener(v->{row.setOnClickListener(null);title.setMaxLines(Integer.MAX_VALUE);add(row,label(host,(selectedMode==2?"Источник: ":obs?"Магазин: ":"Публикация: ")+x[5]+"\n"+(obs?"Штрихкод: ":"")+x[6]+"\n"+x[7],12,MUTED,false),3);});add(rows,row,6);}
                if(found.isEmpty()&&error.isEmpty())add(rows,label(host,"Нет совпадений.",14,MUTED,false),10);
                prev.setEnabled(page>0);next.setEnabled((page+1)*PAGE<total);
            });
        });
    }
}
