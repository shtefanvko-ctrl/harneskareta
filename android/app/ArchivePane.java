package org.microcore.genesis.lab;

import android.app.Activity;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.*;
import android.text.*;
import android.graphics.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;
import static org.microcore.genesis.lab.HomeStyle.*;

/** Offline reference catalogs in the shared shell. No fabricated sellers, offers or bookings. */
final class ArchivePane {
    private static final ExecutorService IO=Executors.newSingleThreadExecutor();
    private static final String[] KINDS={ArchiveCatalog.SERVICES,ArchiveCatalog.PRODUCTS,ArchiveCatalog.OEM,ArchiveCatalog.STORES,ArchiveCatalog.WORKSHOPS,ArchiveCatalog.VEHICLES};
    private static final String[] LABELS={"Услуги","Товары","OEM","Магазины","Мастерские","Автомобили"};
    private final Activity host;private final Runnable exit;
    private final Bundle restored;
    private String kind,query="",selected;
    private int limit=ArchiveCatalog.PAGE;
    private boolean closed,loading=true;
    private String issue="";
    private ArchiveCatalog catalog=ArchiveCatalog.empty();
    private LinearLayout root,content,filters;
    private FrameLayout frame;
    private ScrollView scroll;
    private EditText input;
    private RawVehiclePane rawPane;
    private NationalRegistryPane nationalPane;
    private PriceRegistryPane pricePane;
    private ProductRegistryPane productPane;
    private KnowledgeRegistryPane knowledgePane;
    private RecallRegistryPane recallPane;
    private EpaRegistryPane epaPane;
    private TextView state;
    ArchivePane(Activity host,String kind,Bundle state,Runnable exit){this.host=host;this.kind=valid(kind)?kind:ArchiveCatalog.SERVICES;this.restored=state;this.exit=exit;}
    private static boolean valid(String s){return Arrays.asList(KINDS).contains(s);}
    View view(){return frame;}
    void close(){closed=true;if(rawPane!=null)rawPane.close();if(nationalPane!=null)nationalPane.close();if(pricePane!=null)pricePane.close();if(productPane!=null)productPane.close();if(knowledgePane!=null)knowledgePane.close();if(recallPane!=null)recallPane.close();if(epaPane!=null)epaPane.close();}
    boolean back(){if(epaPane!=null){epaPane.close();epaPane=null;frame.removeAllViews();frame.addView(root,new FrameLayout.LayoutParams(-1,-1));return true;}if(recallPane!=null){recallPane.close();recallPane=null;frame.removeAllViews();frame.addView(root,new FrameLayout.LayoutParams(-1,-1));return true;}if(knowledgePane!=null){knowledgePane.close();knowledgePane=null;frame.removeAllViews();frame.addView(root,new FrameLayout.LayoutParams(-1,-1));return true;}if(productPane!=null){productPane.close();productPane=null;frame.removeAllViews();frame.addView(root,new FrameLayout.LayoutParams(-1,-1));return true;}if(pricePane!=null){pricePane.close();pricePane=null;frame.removeAllViews();frame.addView(root,new FrameLayout.LayoutParams(-1,-1));return true;}if(nationalPane!=null){nationalPane.close();nationalPane=null;frame.removeAllViews();frame.addView(root,new FrameLayout.LayoutParams(-1,-1));return true;}if(rawPane!=null){rawPane.close();rawPane=null;frame.removeAllViews();frame.addView(root,new FrameLayout.LayoutParams(-1,-1));return true;}if(selected==null)return false;selected=null;render();return true;}
    Bundle saveState(){Bundle b=new Bundle();b.putString("kind",kind);b.putString("query",query);b.putString("selected",selected);b.putInt("limit",limit);b.putInt("scroll",scroll==null?0:scroll.getScrollY());if(rawPane!=null)b.putBundle("raw",rawPane.save());if(nationalPane!=null)b.putBundle("national",nationalPane.save());if(pricePane!=null)b.putBundle("prices",pricePane.save());if(productPane!=null)b.putBundle("products",productPane.save());if(knowledgePane!=null)b.putBundle("knowledge",knowledgePane.save());if(recallPane!=null)b.putBundle("recall",recallPane.save());if(epaPane!=null)b.putBundle("epa",epaPane.save());return b;}
    View create(){
        if(restored!=null){String k=restored.getString("kind");if(valid(k))kind=k;query=CatalogSnapshot.query(restored.getString("query"));selected=restored.getString("selected");limit=Math.max(ArchiveCatalog.PAGE,Math.min(2000,restored.getInt("limit",ArchiveCatalog.PAGE)));}
        frame=new FrameLayout(host);root=new LinearLayout(host);root.setOrientation(LinearLayout.VERTICAL);pad(root,16,7);root.setBackgroundColor(BACK);root.setFocusableInTouchMode(true);
        add(root,sectionHeader(host,"Справочники","Архив и открытые данные",()->{if(!back())exit.run();}),0);
        filters=new LinearLayout(host);filters.setGravity(Gravity.CENTER_VERTICAL);
        HorizontalScrollView tabs=new HorizontalScrollView(host);tabs.setHorizontalScrollBarEnabled(false);tabs.addView(filters);add(root,tabs,6);
        input=new EditText(host);input.setSingleLine(true);input.setTextSize(14);input.setTextColor(INK);input.setHint("Название, артикул, OEM");input.setHintTextColor(MUTED);input.setText(query);
        input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(120)});input.setMinHeight(dp(host,48));pad(input,12,7);surface(input,PAPER,20,BORDER,false);add(root,input,6);
        state=label(host,"Читаю локальные справочники…",13,MUTED,false);add(root,state,6);
        scroll=new ScrollView(host);scroll.setFillViewport(false);content=new LinearLayout(host);content.setOrientation(LinearLayout.VERTICAL);pad(content,1,3);scroll.addView(content);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        frame.addView(root,new FrameLayout.LayoutParams(-1,-1));root.requestFocus();
        input.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int a,int c,int f){}
            public void onTextChanged(CharSequence s,int a,int b,int c){query=CatalogSnapshot.query(s.toString());limit=ArchiveCatalog.PAGE;selected=null;render();scroll.scrollTo(0,0);}
            public void afterTextChanged(Editable e){}
        });
        render();if(restored!=null&&restored.getBundle("raw")!=null)showRaw(restored.getBundle("raw"));else if(restored!=null&&restored.getBundle("national")!=null)showNational(restored.getBundle("national"));else if(restored!=null&&restored.getBundle("prices")!=null)showPrices(restored.getBundle("prices"));else if(restored!=null&&restored.getBundle("products")!=null)showProducts(restored.getBundle("products"));else if(restored!=null&&restored.getBundle("knowledge")!=null)showKnowledge(restored.getBundle("knowledge"));else if(restored!=null&&restored.getBundle("recall")!=null)showRecalls(restored.getBundle("recall"));else if(restored!=null&&restored.getBundle("epa")!=null)showEpa(restored.getBundle("epa"));IO.execute(()->{
            ArchiveCatalog result=ArchiveCatalog.empty();String error="";
            try{String base=asset("kareta-offline-seed.json"),geo=asset("osk-open-places.json");
                result=ArchiveCatalog.parse(base,geo);if(base==null&&geo==null)error="Архивный пакет не установлен.";
            }catch(Exception e){error="Не удалось прочитать проверенный архив.";}
            ArchiveCatalog data=result;String message=error;
            host.runOnUiThread(()->{if(closed||host.isDestroyed())return;catalog=data;issue=message;loading=false;render();if(restored!=null)scroll.post(()->scroll.scrollTo(0,restored.getInt("scroll")));});
        });return frame;
    }
    private String asset(String name)throws IOException{
        try(InputStream in=host.getAssets().open(name);ByteArrayOutputStream out=new ByteArrayOutputStream()){
            byte[] b=new byte[8192];int n;while((n=in.read(b))!=-1){if(out.size()+n>4*1024*1024)throw new IOException("Archive too large");out.write(b,0,n);}return new String(out.toByteArray(),StandardCharsets.UTF_8);
        }catch(FileNotFoundException missing){return null;}
    }
    private void render(){
        if(closed||content==null)return;
        filters.removeAllViews();
        for(int i=0;i<KINDS.length;i++){final String k=KINDS[i];TextView tab=label(host,LABELS[i],13,k.equals(kind)?PAPER:INK,true);pad(tab,10,8);tab.setMinHeight(dp(host,44));tab.setGravity(Gravity.CENTER);surface(tab,k.equals(kind)?GRAPHITE:PAPER,20,BORDER,true);
            LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-2,-2);p.rightMargin=dp(host,6);filters.addView(tab,p);tab.setFocusable(true);tab.setOnClickListener(v->{kind=k;selected=null;limit=ArchiveCatalog.PAGE;render();scroll.scrollTo(0,0);});}
        TextView raw=label(host,"Сырой реестр",13,ACCENT,true);pad(raw,10,8);raw.setMinHeight(dp(host,44));surface(raw,TINT,20,0,true);raw.setGravity(Gravity.CENTER);raw.setFocusable(true);raw.setOnClickListener(v->showRaw(null));filters.addView(raw,new LinearLayout.LayoutParams(-2,-2));TextView national=label(host,"Казахстан",13,ACCENT,true);pad(national,10,8);national.setMinHeight(dp(host,44));surface(national,TINT,20,0,true);national.setGravity(Gravity.CENTER);national.setOnClickListener(v->showNational(null));filters.addView(national,new LinearLayout.LayoutParams(-2,-2));TextView prices=label(host,"Цены",13,ACCENT,true);pad(prices,10,8);prices.setMinHeight(dp(host,44));surface(prices,TINT,20,0,true);prices.setGravity(Gravity.CENTER);prices.setOnClickListener(v->showPrices(null));filters.addView(prices,new LinearLayout.LayoutParams(-2,-2));TextView products=label(host,"Товарный реестр",13,ACCENT,true);pad(products,10,8);products.setMinHeight(dp(host,44));surface(products,TINT,20,0,true);products.setGravity(Gravity.CENTER);products.setOnClickListener(v->showProducts(null));filters.addView(products,new LinearLayout.LayoutParams(-2,-2));TextView knowledge=label(host,"База знаний",13,ACCENT,true);pad(knowledge,10,8);knowledge.setMinHeight(dp(host,44));surface(knowledge,TINT,20,0,true);knowledge.setGravity(Gravity.CENTER);knowledge.setOnClickListener(v->showKnowledge(null));filters.addView(knowledge,new LinearLayout.LayoutParams(-2,-2));TextView recalls=label(host,"Запчасти NHTSA",13,ACCENT,true);pad(recalls,10,8);recalls.setMinHeight(dp(host,44));surface(recalls,TINT,20,0,true);recalls.setGravity(Gravity.CENTER);recalls.setOnClickListener(v->showRecalls(null));filters.addView(recalls,new LinearLayout.LayoutParams(-2,-2));TextView epa=label(host,"Авто EPA",13,ACCENT,true);pad(epa,10,8);epa.setMinHeight(dp(host,44));surface(epa,TINT,20,0,true);epa.setGravity(Gravity.CENTER);epa.setOnClickListener(v->showEpa(null));filters.addView(epa,new LinearLayout.LayoutParams(-2,-2));
        content.removeAllViews();if(loading){state.setText("Читаю локальные справочники…");return;}
        if(!issue.isEmpty()){state.setText(issue);return;}
        ArchiveCatalog.Item item=catalog.find(kind,selected);
        if(item!=null){state.setText("Справочная карточка · не заявка и не оферта");detail(item);return;}
        selected=null;List<ArchiveCatalog.Item> shown=catalog.filtered(kind,query);
        state.setText(shown.size()+" записей · "+((ArchiveCatalog.STORES.equals(kind)||ArchiveCatalog.WORKSHOPS.equals(kind))?"© OpenStreetMap, ODbL · справочные точки":"архивные данные, не текущие предложения"));
        for(int i=0;i<Math.min(limit,shown.size());i++){ArchiveCatalog.Item x=shown.get(i);LinearLayout row=new LinearLayout(host);row.setGravity(Gravity.CENTER_VERTICAL);pad(row,10,9);surface(row,PAPER,16,BORDER,true);
            LinearLayout badge=new LinearLayout(host);badge.setGravity(Gravity.CENTER);surface(badge,TINT,13,0,false);
            badge.addView(new HomeStyle.Icon(host,icon(kind),BRAND),new LinearLayout.LayoutParams(dp(host,24),dp(host,24)));
            row.addView(badge,new LinearLayout.LayoutParams(dp(host,40),dp(host,40)));
            LinearLayout copy=new LinearLayout(host);copy.setOrientation(LinearLayout.VERTICAL);pad(copy,9,0);
            TextView title=label(host,x.title,15,INK,true);title.setMaxLines(2);title.setEllipsize(android.text.TextUtils.TruncateAt.END);add(copy,title,0);
            if(!x.detail.isEmpty()){TextView hint=label(host,x.detail,12,MUTED,false);hint.setMaxLines(2);hint.setEllipsize(android.text.TextUtils.TruncateAt.END);add(copy,hint,3);}
            row.addView(copy,new LinearLayout.LayoutParams(0,-2,1));row.setContentDescription(x.title);row.setFocusable(true);row.setOnClickListener(v->{selected=x.id;render();scroll.scrollTo(0,0);});add(content,row,6);}
        if(shown.isEmpty())add(content,label(host,"В этой подборке пока нет совпадений.",14,MUTED,false),12);
        if(shown.size()>limit)add(content,action("Показать ещё",()->{int y=scroll.getScrollY();limit=Math.min(shown.size(),limit+ArchiveCatalog.PAGE);render();scroll.post(()->scroll.scrollTo(0,y));}),8);
    }
    private void showEpa(Bundle state){if(epaPane!=null)return;epaPane=new EpaRegistryPane(host,state,()->back());frame.removeAllViews();frame.addView(epaPane.create(),new FrameLayout.LayoutParams(-1,-1));}
    private void showRecalls(Bundle state){if(recallPane!=null)return;recallPane=new RecallRegistryPane(host,state,()->back());frame.removeAllViews();frame.addView(recallPane.create(),new FrameLayout.LayoutParams(-1,-1));}
    private void showKnowledge(Bundle state){if(knowledgePane!=null)return;knowledgePane=new KnowledgeRegistryPane(host,state,()->back());frame.removeAllViews();frame.addView(knowledgePane.create(),new FrameLayout.LayoutParams(-1,-1));}
    private void showProducts(Bundle state){if(productPane!=null)return;productPane=new ProductRegistryPane(host,state,()->back());frame.removeAllViews();frame.addView(productPane.create(),new FrameLayout.LayoutParams(-1,-1));}
    private void showPrices(Bundle state){if(pricePane!=null)return;pricePane=new PriceRegistryPane(host,state,()->back());frame.removeAllViews();frame.addView(pricePane.create(),new FrameLayout.LayoutParams(-1,-1));}
    private void showNational(Bundle state){if(nationalPane!=null)return;nationalPane=new NationalRegistryPane(host,state,()->back());frame.removeAllViews();frame.addView(nationalPane.create(),new FrameLayout.LayoutParams(-1,-1));}
    private void showRaw(Bundle state){
        if(rawPane!=null)return;
        rawPane=new RawVehiclePane(host,state,()->back());
        frame.removeAllViews();frame.addView(rawPane.create(),new FrameLayout.LayoutParams(-1,-1));
    }
    private String icon(String k){return ArchiveCatalog.SERVICES.equals(k)||ArchiveCatalog.WORKSHOPS.equals(k)?"tools":ArchiveCatalog.STORES.equals(k)?"shop":ArchiveCatalog.OEM.equals(k)?"search":"car";}
    private TextView action(String text,Runnable run){TextView t=label(host,text,14,ACCENT,true);pad(t,12,12);t.setGravity(Gravity.CENTER);t.setMinHeight(dp(host,48));surface(t,TINT,16,0,true);t.setFocusable(true);t.setOnClickListener(v->run.run());return t;}
    private void detail(ArchiveCatalog.Item x){
        add(content,action("‹ К списку",this::back),4);
        LinearLayout card=new LinearLayout(host);card.setOrientation(LinearLayout.VERTICAL);pad(card,14,12);surface(card,PAPER,16,BORDER,false);
        add(card,label(host,x.title,21,INK,true),0);if(!x.detail.isEmpty())add(card,label(host,x.detail,14,INK,false),6);
        if(x.located()){
            String coords=String.format(Locale.ROOT,"%.6f, %.6f",x.lat,x.lon);
            add(card,label(host,"Координаты: "+coords,14,INK,false),8);
            add(card,action("Скопировать координаты",()->{
                android.content.ClipboardManager clipboard=(android.content.ClipboardManager)host.getSystemService(Activity.CLIPBOARD_SERVICE);
                if(clipboard!=null)clipboard.setPrimaryClip(android.content.ClipData.newPlainText("Координаты",coords));
            }),8);
            double[] xy=CityProjection.normalized(x.lat,x.lon);
            if(xy!=null){View map=new View(host){
                final Bitmap image=CityMapPane.bitmap(host);
                final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
                @Override protected void onDraw(Canvas canvas){super.onDraw(canvas);canvas.drawBitmap(image,null,new RectF(0,0,getWidth(),getHeight()),paint);
                    float px=(float)(xy[0]*getWidth()),py=(float)(xy[1]*getHeight());paint.setColor(PAPER);canvas.drawCircle(px,py,dp(host,9),paint);paint.setColor(BRAND);canvas.drawCircle(px,py,dp(host,6),paint);}
            };map.setContentDescription("Отмеченное место на карте");card.addView(map,new LinearLayout.LayoutParams(-1,dp(host,170)));
            add(card,label(host,"© OpenStreetMap contributors · ODbL",11,MUTED,false),3);}
            add(card,label(host,"Публичная геоточка, не зарегистрированный исполнитель. Адрес и часы работы уточняются.",13,MUTED,false),6);
        }else if(ArchiveCatalog.VEHICLES.equals(kind))add(card,label(host,"Справочная марка/модель. Поколение, двигатель, VIN и применимость запчастей требуют отдельной проверки.",13,MUTED,false),8);
        else add(card,label(host,"Справочник. Цена, наличие, совместимость и доступность не подтверждены.",13,MUTED,false),8);
        if(!x.priceHistory.isEmpty()){
            add(card,label(host,"История цен · не актуальная оферта",14,INK,true),10);
            add(card,label(host,x.priceHistory,13,MUTED,false),4);
        }
        add(card,label(host,"Источник: "+x.source+(x.date.isEmpty()?"":"\nСнимок: "+x.date),12,MUTED,false),8);
        add(content,card,8);
    }
}
