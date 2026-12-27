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
    private static final String[] KINDS=CatalogDirectory.BASIC;
    private static final String[] LABELS={"Услуги","Товары","OEM","Магазины","Мастерские","Автомобили"};
    private final Activity host;private final Runnable exit;private final java.util.function.Consumer<String> online;
    private final Bundle restored;
    private final boolean mainDomains;
    private boolean domainLanding;
    private ServiceDomain serviceDomain;
    private View professionPicker;
    private ScrollView professionList;
    private MasterPane professionPane;
    private int professionScroll;
    private String kind,query="",selected,categoryId="";
    private int limit=ArchiveCatalog.PAGE;
    private boolean closed,loading=true,directory,directoryParent,contextReturn,unified,unifiedReturn;
    private String seedIssue="",geoIssue="",seedSource="",geoSource="",seedKey="",geoKey="",geoAttribution="";
    private static boolean geoKind(String k){return ArchiveCatalog.STORES.equals(k)||ArchiveCatalog.WORKSHOPS.equals(k);}
    private String issue(String k){return geoKind(k)?geoIssue:seedIssue;}
    private String source(String k){return geoKind(k)?geoSource:seedSource;}
    private String key(String k){return geoKind(k)?geoKey:seedKey;}
    private ArchiveCatalog catalog=ArchiveCatalog.empty();
    private LinearLayout root,content,filters,searchRow;
    private KaretaModal categoryModal;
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
    private TsbRegistryPane tsbPane;
    private HistoricalFuelPane historyPane;
    private PackedBarcodePane barcodePane;
    private DtcReferencePane dtcPane;
    private TextView state,categoryButton,moreReference;
    private UnifiedReferenceSection referenceSection;
    ArchivePane(Activity host,String kind,Bundle state,Runnable exit){this(host,kind,state,exit,null);}
    ArchivePane(Activity host,String kind,Bundle state,Runnable exit,java.util.function.Consumer<String> online){this(host,kind,state,exit,online,false);}
    ArchivePane(Activity host,String kind,Bundle state,Runnable exit,java.util.function.Consumer<String> online,boolean mainDomains){this.host=host;this.kind=valid(kind)?kind:ArchiveCatalog.SERVICES;this.restored=state;this.exit=exit;this.online=online;this.mainDomains=mainDomains;this.domainLanding=mainDomains;}
    private static boolean valid(String s){return Arrays.asList(KINDS).contains(s);}
    View view(){return frame;}
    void close(){closed=true;if(professionPane!=null)professionPane.close();if(categoryModal!=null)categoryModal.dismiss();if(dtcPane!=null)dtcPane.close();if(barcodePane!=null)barcodePane.close();if(referenceSection!=null)referenceSection.cancel();if(historyPane!=null)historyPane.close();if(tsbPane!=null)tsbPane.close();if(rawPane!=null)rawPane.close();if(nationalPane!=null)nationalPane.close();if(pricePane!=null)pricePane.close();if(productPane!=null)productPane.close();if(knowledgePane!=null)knowledgePane.close();if(recallPane!=null)recallPane.close();if(epaPane!=null)epaPane.close();}
    boolean back(){if(professionPane!=null){if(professionPane.back())return true;professionPane.close();professionPane=null;frame.removeAllViews();frame.addView(professionPicker,new FrameLayout.LayoutParams(-1,-1));return true;}if(professionPicker!=null){professionPicker=null;professionList=null;int y=professionScroll;returnRoot();scroll.post(()->scroll.scrollTo(0,y));return true;}if(dtcPane!=null){String last=dtcPane.save().getString("query");dtcPane.close();dtcPane=null;restoreSearch(last);returnRoot();return true;}if(barcodePane!=null){String last=barcodePane.save().getString("query");barcodePane.close();barcodePane=null;restoreSearch(last);returnRoot();return true;}if(historyPane!=null){String last=historyPane.save().getString("query");historyPane.close();historyPane=null;restoreSearch(last);returnRoot();return true;}if(tsbPane!=null){if(tsbPane.back())return true;String last=tsbPane.save().getString("query");tsbPane.close();tsbPane=null;restoreSearch(last);returnRoot();return true;}if(epaPane!=null){String last=epaPane.save().getString("query");epaPane.close();epaPane=null;restoreSearch(last);returnRoot();return true;}if(recallPane!=null){String last=recallPane.save().getString("query");recallPane.close();recallPane=null;restoreSearch(last);returnRoot();return true;}if(knowledgePane!=null){String last=knowledgePane.save().getString("query");knowledgePane.close();knowledgePane=null;restoreSearch(last);returnRoot();return true;}if(productPane!=null){String last=productPane.save().getString("query");productPane.close();productPane=null;restoreSearch(last);returnRoot();return true;}if(pricePane!=null){String last=pricePane.save().getString("query");pricePane.close();pricePane=null;restoreSearch(last);returnRoot();return true;}if(nationalPane!=null){String last=nationalPane.save().getString("query");nationalPane.close();nationalPane=null;restoreSearch(last);returnRoot();return true;}if(rawPane!=null){String last=rawPane.save().getString("query");rawPane.close();rawPane=null;restoreSearch(last);returnRoot();return true;}if(selected!=null){selected=null;render();return true;}if(!directory&&!unified&&ArchiveCatalog.SERVICES.equals(kind)&&!categoryId.isEmpty()&&query.isEmpty()){categoryId="";limit=ArchiveCatalog.PAGE;render();scroll.scrollTo(0,0);return true;}if(!directory&&directoryParent){showSources();return true;}if(unifiedReturn){unifiedReturn=false;unified=true;directory=false;directoryParent=false;selected=null;categoryId="";render();return true;}if(mainDomains&&!domainLanding){showDomainLanding();return true;}return false;}
    Bundle saveState(){Bundle b=new Bundle();if(professionPicker!=null){b.putBoolean("profession_picker",true);b.putInt("profession_scroll",professionScroll);if(professionList!=null)b.putInt("profession_picker_scroll",professionList.getScrollY());if(professionPane!=null)b.putBundle("profession_master",professionPane.saveState());}b.putBoolean("domain_landing",domainLanding);if(serviceDomain!=null)b.putString("domain_key",serviceDomain.key);b.putBoolean("directory",directory);b.putBoolean("unified",unified);b.putBoolean("unified_return",unifiedReturn);b.putBoolean("directory_parent",directoryParent);b.putBoolean("context_return",contextReturn);b.putString("category_id",categoryId);b.putString("kind",kind);b.putString("query",query);b.putString("selected",selected);b.putString("archive_binding",key(kind));b.putInt("limit",limit);b.putInt("scroll",scroll==null?0:scroll.getScrollY());if(rawPane!=null)b.putBundle("raw",rawPane.save());if(nationalPane!=null)b.putBundle("national",nationalPane.save());if(pricePane!=null)b.putBundle("prices",pricePane.save());if(productPane!=null)b.putBundle("products",productPane.save());if(knowledgePane!=null)b.putBundle("knowledge",knowledgePane.save());if(recallPane!=null)b.putBundle("recall",recallPane.save());if(epaPane!=null)b.putBundle("epa",epaPane.save());if(tsbPane!=null)b.putBundle("tsb",tsbPane.save());if(historyPane!=null)b.putBundle("historical_fuel",historyPane.save());if(barcodePane!=null)b.putBundle("packed_barcode",barcodePane.save());if(dtcPane!=null)b.putBundle("dtc_reference",dtcPane.save());return b;}
    View create(){
        if(restored!=null){directory=restored.getBoolean("directory");unified=restored.getBoolean("unified");unifiedReturn=restored.getBoolean("unified_return");directoryParent=restored.getBoolean("directory_parent");contextReturn=restored.getBoolean("context_return");categoryId=restored.getString("category_id","");String k=restored.getString("kind");if(valid(k))kind=k;query=CatalogSnapshot.query(restored.getString("query"));selected=restored.getString("selected");limit=Math.max(ArchiveCatalog.PAGE,Math.min(2000,restored.getInt("limit",ArchiveCatalog.PAGE)));}
        if(mainDomains&&restored!=null){
            domainLanding=restored.getBoolean("domain_landing",!directory&&!unified&&!directoryParent&&ArchiveCatalog.SERVICES.equals(kind)&&categoryId.isEmpty()&&query.isEmpty()&&selected==null);
            serviceDomain=ServiceDomain.restore(restored.getString("domain_key"));
            if(domainLanding||!ArchiveCatalog.SERVICES.equals(kind)||directory||unified)serviceDomain=null;
        }
        frame=new FrameLayout(host);root=new LinearLayout(host);root.setOrientation(LinearLayout.VERTICAL);root.setClipChildren(true);root.setClipToPadding(true);pad(root,16,7);root.setBackgroundColor(ThemeStore.background(root.getContext(),BACK));root.setFocusableInTouchMode(true);
        add(root,sectionHeader(host,"Каталоги","Архив и открытые данные",()->{if(!back())exit.run();}),0);
        // Keep controls and results in one scrollable column so a short display cannot allocate zero result height.
        LinearLayout scrollBody=new LinearLayout(host);scrollBody.setOrientation(LinearLayout.VERTICAL);scrollBody.setClipChildren(false);scrollBody.setClipToPadding(false);
        filters=new LinearLayout(host);filters.setGravity(Gravity.CENTER_VERTICAL);
        HorizontalScrollView tabs=new HorizontalScrollView(host);tabs.setHorizontalScrollBarEnabled(false);tabs.setFillViewport(true);tabs.addView(filters);add(scrollBody,tabs,6);
        input=new EditText(host);input.setSingleLine(true);input.setTextSize(14);input.setTextColor(ThemeStore.foreground(input.getContext(),INK));input.setHint(unified?"Что нужно найти?":"Поиск в выбранном источнике");input.setHintTextColor(ThemeStore.foreground(input.getContext(),MUTED));input.setText(query);
        input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(120)});input.setMinHeight(dp(host,48));pad(input,6,7);input.setBackgroundColor(Color.TRANSPARENT);
        searchRow=new LinearLayout(host);searchRow.setGravity(Gravity.CENTER_VERTICAL);pad(searchRow,10,0);
        DashboardSurface.card(searchRow,20,false);
        searchRow.addView(new HomeStyle.Icon(host,"search",MUTED),new LinearLayout.LayoutParams(dp(host,24),dp(host,24)));
        searchRow.addView(input,new LinearLayout.LayoutParams(0,-2,1));
        input.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH|android.view.inputmethod.EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING);
        TextView find=label(host,"Найти",14,ACCENT,true);find.setGravity(Gravity.CENTER);pad(find,12,8);find.setMinHeight(dp(host,48));find.setFocusable(true);
        // White on the contrast-checked accent; outline, elevation and ripple remain tactile.
        android.graphics.drawable.GradientDrawable fill=new android.graphics.drawable.GradientDrawable();fill.setCornerRadius(dp(host,14));fill.setColor(ThemeStore.palette(host).accentFill);
        find.setBackground(new android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(0x33ffffff),fill,null));find.setTextColor(Color.WHITE);
        find.setElevation(dp(host,2));find.setOnClickListener(v->finishSearch());
        searchRow.addView(find,new LinearLayout.LayoutParams(-2,-2));
        input.setOnEditorActionListener((v,id,event)->{if(id!=android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH)return false;finishSearch();return true;});
        add(scrollBody,searchRow,6);
        // Show the real availability of the reference data before its actions.
        state=label(host,"Читаю локальные справочники…",13,MUTED,false);
        state.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        LinearLayout stateRow=new LinearLayout(host);stateRow.setGravity(Gravity.CENTER_VERTICAL);pad(stateRow,10,6);
        DashboardSurface.card(stateRow,16,false);
        LinearLayout statusBadge=new LinearLayout(host);statusBadge.setGravity(Gravity.CENTER);
        DashboardSurface.badge(statusBadge,11,false);
        statusBadge.addView(new HomeStyle.Icon(host,"grid",BRAND),new LinearLayout.LayoutParams(dp(host,22),dp(host,22)));
        stateRow.addView(statusBadge,new LinearLayout.LayoutParams(dp(host,32),dp(host,32)));
        LinearLayout.LayoutParams stateSize=new LinearLayout.LayoutParams(0,-2,1);stateSize.leftMargin=dp(host,8);
        stateRow.addView(state,stateSize);add(scrollBody,stateRow,6);
        categoryButton=action("Все категории",this::showCategories);actionIcon(categoryButton,"grid");add(scrollBody,categoryButton,4);
        moreReference=action("Дополнительный справочник",this::openContextReference);actionIcon(moreReference,"search");add(scrollBody,moreReference,4);
        // The fixed section title is outside the scroll viewport. Card elevation
        // and unclipped inner layouts must never draw over that sibling title.
        scroll=new ScrollView(host);scroll.setFillViewport(false);scroll.setClipChildren(true);scroll.setClipToPadding(true);content=new LinearLayout(host);content.setOrientation(LinearLayout.VERTICAL);content.setClipChildren(false);content.setClipToPadding(false);pad(content,4,4);add(scrollBody,content,0);scroll.addView(scrollBody);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        frame.addView(root,new FrameLayout.LayoutParams(-1,-1));root.requestFocus();
        input.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int a,int c,int f){}
            public void onTextChanged(CharSequence s,int a,int b,int c){query=CatalogSnapshot.query(s.toString());limit=ArchiveCatalog.PAGE;selected=null;render();scroll.scrollTo(0,0);}
            public void afterTextChanged(Editable e){}
        });
        render();if(restored!=null&&restored.getBoolean("profession_picker")&&professionContext()){
            professionScroll=Math.max(0,restored.getInt("profession_scroll"));showProfessionPicker();
            if(professionList!=null){ScrollView list=professionList;list.post(()->list.scrollTo(0,Math.max(0,restored.getInt("profession_picker_scroll"))));}
            Bundle master=restored.getBundle("profession_master");if(master!=null)showProfessionMaster(master);
        }else if(restored!=null&&restored.getBundle("raw")!=null)showRaw(restored.getBundle("raw"));else if(restored!=null&&restored.getBundle("national")!=null)showNational(restored.getBundle("national"));else if(restored!=null&&restored.getBundle("prices")!=null)showPrices(restored.getBundle("prices"));else if(restored!=null&&restored.getBundle("products")!=null)showProducts(restored.getBundle("products"));else if(restored!=null&&restored.getBundle("knowledge")!=null)showKnowledge(restored.getBundle("knowledge"));else if(restored!=null&&restored.getBundle("recall")!=null)showRecalls(restored.getBundle("recall"));else if(restored!=null&&restored.getBundle("epa")!=null)showEpa(restored.getBundle("epa"));else if(restored!=null&&restored.getBundle("tsb")!=null)showTsb(restored.getBundle("tsb"));else if(restored!=null&&restored.getBundle("historical_fuel")!=null)showHistorical(restored.getBundle("historical_fuel"));else if(restored!=null&&restored.getBundle("packed_barcode")!=null)showBarcode(restored.getBundle("packed_barcode"));else if(restored!=null&&restored.getBundle("dtc_reference")!=null)showDtc(restored.getBundle("dtc_reference"));IO.execute(()->{
            CatalogReaderBridge bridge=new CatalogReaderBridge(host);
            ArchiveCatalog seed=ArchiveCatalog.empty(),geo=ArchiveCatalog.empty();String se="",ge="",ss="",gs="",sk="",gk="",at="";
            try{CatalogSeedReader.Read data=CatalogSeedReader.read(bridge);seed=ArchiveCatalog.parse(data.raw,null);ss=data.source;sk=data.key;}
            catch(Exception e){se="Начальный архив недоступен; результат неизвестен.";}
            try{
                CatalogReadSelection.Selected chosen=bridge.select(CatalogGeoFamily.ID);if(!chosen.includes(CatalogGeoFamily.ID))throw new IOException("geo unavailable");
                String attribution=CatalogGeoFamily.verifyAttribution(bridge,chosen);
                byte[] bytes=CatalogGeoFamily.companion(bridge,chosen,"osk-open-places");
                String raw=StandardCharsets.UTF_8.newDecoder().decode(java.nio.ByteBuffer.wrap(bytes)).toString();
                CatalogCompanionSpec.places(raw);
                ArchiveCatalog checked=ArchiveCatalog.parse(null,raw);bridge.requireStillSelected(chosen,CatalogGeoFamily.ID);
                geo=checked;gs=CatalogReaderSource.label(chosen,"OSM · публичные точки Усть-Каменогорска");gk=CatalogReaderSource.key(chosen,CatalogGeoFamily.ARCHIVE_SHA);at=attribution;
            }catch(Exception e){ge="Локальный геоархив недоступен; результат неизвестен.";}
            List<ArchiveCatalog.Item> rows=new ArrayList<>(seed.items);rows.addAll(geo.items);ArchiveCatalog data=new ArchiveCatalog(rows);
            String seedError=se,geoError=ge,seedLabel=ss,geoLabel=gs,seedBinding=sk,geoBinding=gk,license=at;
            host.runOnUiThread(()->{if(closed||host.isDestroyed())return;catalog=data;seedIssue=seedError;geoIssue=geoError;seedSource=seedLabel;geoSource=geoLabel;seedKey=seedBinding;geoKey=geoBinding;geoAttribution=license;
                if(restored!=null&&!key(kind).equals(restored.getString("archive_binding",""))){selected=null;categoryId="";}
                loading=false;render();if(restored!=null)scroll.post(()->scroll.scrollTo(0,restored.getInt("scroll")));});
        });return frame;
    }
    private void render(){
        if(closed||content==null)return;
        if(referenceSection!=null)referenceSection.cancel();
        filters.removeAllViews();
        if(mainDomains&&domainLanding){
            searchRow.setVisibility(View.GONE);filters.setVisibility(View.GONE);
            categoryButton.setVisibility(View.GONE);moreReference.setVisibility(View.GONE);
            renderDomains();return;
        }
        searchRow.setVisibility(directory?View.GONE:View.VISIBLE);
        filters.setVisibility(directory?View.GONE:View.VISIBLE);
        boolean group=!directory&&!unified&&(ArchiveCatalog.SERVICES.equals(kind)||ArchiveCatalog.PRODUCTS.equals(kind));
        categoryButton.setVisibility(group?View.VISIBLE:View.GONE);
        boolean categoryReady=!loading&&issue(kind).isEmpty();
        if(categoryButton.isEnabled()!=categoryReady){
            categoryButton.setEnabled(categoryReady);
            if(categoryReady)DashboardSurface.badge(categoryButton,16,true);
            else DashboardSurface.card(categoryButton,16,false);
            categoryButton.setTextColor(ThemeStore.foreground(categoryButton.getContext(),categoryReady?ACCENT:MUTED));categoryButton.setCompoundDrawableTintList(android.content.res.ColorStateList.valueOf(ThemeStore.foreground(host,categoryReady?ACCENT:MUTED)));
        }
        moreReference.setVisibility(group?View.VISIBLE:View.GONE);
        if(group){
            String caption="Все категории";for(ArchiveCatalog.Category c:visibleCategories())if(c.id.equals(categoryId))caption=c.title;
            categoryButton.setText("Категория: "+caption+"  ▾");
            moreReference.setText(ArchiveCatalog.SERVICES.equals(kind)?"Все виды услуг · классификатор":"Товарный реестр · Казахстан и мир");
        }
        if(directory){renderDirectory();return;}
        input.setHint(unified?"Что нужно найти?":"Поиск в выбранном источнике");
        if(unified){renderUnified();return;}
        int chosen=Arrays.asList(KINDS).indexOf(kind);
        TextView selector=label(host,"Все каталоги  ›  "+LABELS[Math.max(0,chosen)],14,INK,true);
        pad(selector,12,9);selector.setMinHeight(dp(host,48));selector.setGravity(Gravity.CENTER_VERTICAL);DashboardSurface.card(selector,18,true);selector.setFocusable(true);selector.setOnClickListener(v->showSources());filters.addView(selector,new LinearLayout.LayoutParams(-1,-2));
        content.removeAllViews();if(loading){state.setText("Читаю локальные справочники…");addProfessions();return;}
        if(!issue(kind).isEmpty()){state.setText(issue(kind));addConnectAction();addProfessions();return;}
        ArchiveCatalog.Item item=catalog.find(kind,selected);
        if(item!=null&&!domainIncludes(item))item=null;
        if(item!=null){state.setText("Справочная карточка · не заявка и не оферта\n"+source(kind));detail(item);return;}
        selected=null;List<ArchiveCatalog.Item> shown=catalog.filtered(kind,query,categoryId);
        if(serviceDomain!=null&&ArchiveCatalog.SERVICES.equals(kind))shown.removeIf(x->!domainIncludes(x));
        state.setText(shown.size()+" записей · "+source(kind)+(serviceDomain==null?"":" · "+serviceDomain.title));
        if(serviceDomain!=null&&shown.isEmpty()&&query.isEmpty()&&categoryId.isEmpty()){
            add(content,label(host,"В проверенном локальном архиве пока нет записей этого направления.",14,MUTED,false),12);
            add(content,action("Все категории и поиск",()->enterDomain(null)),6);
            addProfessions();return;
        }
        if(ArchiveCatalog.SERVICES.equals(kind)&&categoryId.isEmpty()&&query.isEmpty()){
            List<ArchiveCatalog.Category> cats=visibleCategories();
            if(!cats.isEmpty())renderServiceCategories(cats);
            addProfessions();
        }
        if(ArchiveCatalog.SERVICES.equals(kind)){
            renderServiceResults(shown);
        }else for(int i=0;i<Math.min(limit,shown.size());i++){ArchiveCatalog.Item x=shown.get(i);LinearLayout row=new LinearLayout(host);row.setGravity(Gravity.CENTER_VERTICAL);pad(row,10,9);DashboardSurface.card(row,16,true);
            LinearLayout badge=new LinearLayout(host);badge.setGravity(Gravity.CENTER);DashboardSurface.badge(badge,13,false);
            badge.addView(new HomeStyle.Icon(host,icon(kind),BRAND),new LinearLayout.LayoutParams(dp(host,24),dp(host,24)));
            row.addView(badge,new LinearLayout.LayoutParams(dp(host,40),dp(host,40)));
            LinearLayout copy=new LinearLayout(host);copy.setOrientation(LinearLayout.VERTICAL);pad(copy,9,0);
            TextView title=label(host,x.title,15,INK,true);title.setMaxLines(2);title.setEllipsize(android.text.TextUtils.TruncateAt.END);add(copy,title,0);
            if(!x.detail.isEmpty()){TextView hint=label(host,x.detail,12,MUTED,false);hint.setMaxLines(2);hint.setEllipsize(android.text.TextUtils.TruncateAt.END);add(copy,hint,3);}
            row.addView(copy,new LinearLayout.LayoutParams(0,-2,1));row.setContentDescription(x.title);row.setFocusable(true);row.setOnClickListener(v->{selected=x.id;render();scroll.scrollTo(0,0);});add(content,row,6);}
        if(shown.isEmpty())add(content,label(host,"В этой подборке пока нет совпадений.",14,MUTED,false),12);
        if(shown.size()>limit)add(content,action("Показать ещё",()->{int y=scroll.getScrollY();limit=Math.min(shown.size(),limit+ArchiveCatalog.PAGE);render();scroll.post(()->scroll.scrollTo(0,y));}),8);
    }
    private boolean domainIncludes(ArchiveCatalog.Item item){
        return !ArchiveCatalog.SERVICES.equals(item.kind)||ServiceDomain.includes(serviceDomain,item.categoryId,item.categoryTitle);
    }
    private List<ArchiveCatalog.Category> visibleCategories(){
        List<ArchiveCatalog.Category> cats=catalog.categories(kind);
        if(serviceDomain!=null&&ArchiveCatalog.SERVICES.equals(kind))cats.removeIf(c->!ServiceDomain.includes(serviceDomain,c.id,c.title));
        return cats;
    }
    private boolean professionContext(){
        return mainDomains&&!closed&&!domainLanding&&!directory&&!unified&&serviceDomain!=null&&ArchiveCatalog.SERVICES.equals(kind)
            &&query.isEmpty()&&categoryId.isEmpty()&&selected==null;
    }
    private void addProfessions(){
        if(!professionContext())return;
        TextView open=action("Профессии",()->{if(professionContext()){professionScroll=scroll.getScrollY();showProfessionPicker();}});
        actionIcon(open,"tools");add(content,open,8);
    }
    private void showProfessionPicker(){
        if(!professionContext())return;
        final ServiceDomain domain=serviceDomain;
        LinearLayout panel=new LinearLayout(host);panel.setOrientation(LinearLayout.VERTICAL);pad(panel,16,6);
        add(panel,sectionHeader(host,"Профессии",domain.title,()->back()),0);
        ScrollView list=new ScrollView(host);list.setFillViewport(true);
        LinearLayout body=new LinearLayout(host);body.setOrientation(LinearLayout.VERTICAL);body.setClipChildren(false);body.setClipToPadding(false);pad(body,4,4);
        add(body,label(host,"Выберите профессию для поиска мастера",14,MUTED,false),5);
        for(ProfessionTileDesign.Tile item:ProfessionTileDesign.tiles(domain)){
            LinearLayout tile=new LinearLayout(host);tile.setGravity(Gravity.CENTER_VERTICAL);pad(tile,12,7);
            tile.setMinimumHeight(dp(host,56));DashboardSurface.card(tile,14,true);
            tile.addView(new HomeStyle.Icon(host,item.icon,BRAND),new LinearLayout.LayoutParams(dp(host,28),dp(host,28)));
            TextView text=label(host,item.label,15,INK,true);pad(text,9,0);
            tile.addView(text,new LinearLayout.LayoutParams(0,-2,1));
            tile.addView(new HomeStyle.Icon(host,"chevron",MUTED),new LinearLayout.LayoutParams(dp(host,18),dp(host,18)));
            tile.setContentDescription("Найти: "+item.label);tile.setFocusable(true);tile.setOnClickListener(v->{
                if(serviceDomain!=domain||!professionContext()||professionPane!=null)return;
                String term=ProfessionTileDesign.query(domain,item.label);if(term==null)return;
                Bundle state=new Bundle();state.putString("query",term);showProfessionMaster(state);
            });add(body,tile,8);
        }
        list.addView(body);panel.addView(list,new LinearLayout.LayoutParams(-1,0,1));
        professionPicker=panel;professionList=list;frame.removeAllViews();frame.addView(panel,new FrameLayout.LayoutParams(-1,-1));
    }
    private void showProfessionMaster(Bundle state){
        if(!professionContext()||professionPicker==null||professionPane!=null)return;
        // Same real catalog and local search as Masters; never a fabricated roster.
        professionPane=new MasterPane(host,state,false,null,null,()->back());
        frame.removeAllViews();frame.addView(professionPane.create(),new FrameLayout.LayoutParams(-1,-1));
    }
    private void showDomainLanding(){
        if(categoryModal!=null)categoryModal.dismiss();
        domainLanding=true;serviceDomain=null;directory=false;unified=false;directoryParent=false;unifiedReturn=false;contextReturn=false;
        kind=ArchiveCatalog.SERVICES;categoryId="";selected=null;query="";limit=ArchiveCatalog.PAGE;
        if(input!=null&&!input.getText().toString().isEmpty())input.setText("");
        render();scroll.scrollTo(0,0);
    }
    private void enterDomain(ServiceDomain domain){
        if(closed||!mainDomains)return;
        if(categoryModal!=null)categoryModal.dismiss();
        domainLanding=false;serviceDomain=domain;directory=false;unified=false;directoryParent=false;unifiedReturn=false;contextReturn=false;
        kind=ArchiveCatalog.SERVICES;categoryId="";selected=null;query="";limit=ArchiveCatalog.PAGE;
        if(!input.getText().toString().isEmpty())input.setText("");
        render();scroll.scrollTo(0,0);
    }
    private void renderDomains(){
        content.removeAllViews();
        state.setText(loading?"Читаю локальные справочники…":seedIssue.isEmpty()?"Справочник услуг · не активные предложения":seedIssue);
        TextView header=label(host,"Выберите направление",19,INK,true);header.setAccessibilityHeading(true);add(content,header,6);
        for(ServiceDomain domain:ServiceDomain.values()){
            LinearLayout card=new LinearLayout(host);card.setGravity(Gravity.CENTER_VERTICAL);pad(card,14,7);
            card.setMinimumHeight(dp(host,62));DashboardSurface.card(card,14,true);
            card.addView(new HomeStyle.Icon(host,domain.icon,BRAND),new LinearLayout.LayoutParams(dp(host,32),dp(host,32)));
            TextView name=label(host,domain.title,16,INK,true);pad(name,10,0);
            card.addView(name,new LinearLayout.LayoutParams(0,-2,1));
            card.addView(new HomeStyle.Icon(host,"chevron",MUTED),new LinearLayout.LayoutParams(dp(host,20),dp(host,20)));
            card.setContentDescription(domain.title);card.setFocusable(true);card.setOnClickListener(v->enterDomain(domain));add(content,card,8);
        }
        TextView all=action("Все категории и поиск",()->enterDomain(null));actionIcon(all,"search");add(content,all,8);
        if(!loading&&!seedIssue.isEmpty())addConnectAction();
    }
    private void finishSearch(){
        android.view.inputmethod.InputMethodManager keyboard=host.getSystemService(android.view.inputmethod.InputMethodManager.class);
        if(keyboard!=null)keyboard.hideSoftInputFromWindow(input.getWindowToken(),0);
        input.clearFocus();root.requestFocus();
    }
    private int serviceColumns(){
        return ServiceTileDesign.columns(host.getResources().getConfiguration().screenWidthDp,host.getResources().getConfiguration().fontScale);
    }
    private void renderServiceCategories(List<ArchiveCatalog.Category> categories){
        List<ArchiveCatalog.Category> cats=new ArrayList<>(categories);
        cats.sort(Comparator.comparingInt((ArchiveCatalog.Category c)->ServiceTileDesign.rank(c.id)).thenComparing(c->c.title).thenComparing(c->c.id));
        TextView heading=label(host,"Виды услуг",19,INK,true);heading.setAccessibilityHeading(true);add(content,heading,10);
        String shownKind=kind,shownKey=key(kind);int count=Math.min(ArchiveCatalog.CATEGORY_PAGE,cats.size());
        List<View> tiles=new ArrayList<>();
        for(int i=0;i<count;i++){ArchiveCatalog.Category cat=cats.get(i);
            tiles.add(serviceTile(cat.id,cat.title,"",()->{finishSearch();selectCategory(shownKind,shownKey,cat.id);}));
        }
        attachServiceGrid(tiles);
        if(cats.size()>count)add(content,action("Открыть полный список категорий",this::showCategories),6);
    }
    private void renderServiceResults(List<ArchiveCatalog.Item> shown){
        TextView heading=label(host,"Каталог услуг",19,INK,true);heading.setAccessibilityHeading(true);add(content,heading,12);
        List<View> tiles=new ArrayList<>();
        for(int i=0;i<Math.min(limit,shown.size());i++){
            ArchiveCatalog.Item x=shown.get(i);
            // A reference record is not an offer. The detail still exposes the exact source and history.
            tiles.add(serviceTile(x.categoryId,x.title,"Цена не подтверждена",()->{selected=x.id;render();scroll.scrollTo(0,0);}));
        }
        attachServiceGrid(tiles);
    }
    private View serviceTile(String category,String title,String subtitle,Runnable click){
        LinearLayout tile=new LinearLayout(host);tile.setOrientation(LinearLayout.VERTICAL);
        tile.setGravity(Gravity.CENTER);pad(tile,10,12);tile.setMinimumHeight(dp(host,100));
        DashboardSurface.card(tile,16,true);
        int accent=ThemeStore.palette(host).accentText;
        View glyph=ServiceTileDesign.specialIcon(category)?new ServiceCategoryGlyph(host,category,accent):new HomeStyle.Icon(host,ServiceTileDesign.icon(category),ACCENT);
        tile.addView(glyph,new LinearLayout.LayoutParams(dp(host,32),dp(host,32)));
        TextView caption=label(host,title,15,INK,false);caption.setGravity(Gravity.CENTER);caption.setBreakStrategy(android.text.Layout.BREAK_STRATEGY_HIGH_QUALITY);
        add(tile,caption,8);
        if(!subtitle.isEmpty()){TextView sub=label(host,subtitle,12,MUTED,false);sub.setGravity(Gravity.CENTER);add(tile,sub,4);}
        tile.setContentDescription(ServiceTileDesign.accessibleLabel(title,subtitle));tile.setFocusable(true);tile.setOnClickListener(v->click.run());
        return tile;
    }
    private void attachServiceGrid(List<View> tiles){
        final int columns=serviceColumns();
        for(int i=0;i<tiles.size();i+=columns){
            LinearLayout pair=new LinearLayout(host);pair.setGravity(Gravity.TOP);pair.setClipChildren(false);pair.setClipToPadding(false);
            for(int j=0;j<columns;j++){
                LinearLayout.LayoutParams size=new LinearLayout.LayoutParams(0,-1,1f);if(j>0)size.leftMargin=dp(host,10);
                if(i+j<tiles.size())pair.addView(tiles.get(i+j),size);
                else {View gap=new View(host);gap.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);pair.addView(gap,size);}
            }
            add(content,pair,10);
        }
    }
    private void renderUnified(){
        filters.addView(action("Все справочники · "+CatalogDirectory.COUNT,this::showSources),new LinearLayout.LayoutParams(-2,-2));
        if(online!=null)filters.addView(action("Живой каталог",()->online.accept(query)),new LinearLayout.LayoutParams(-2,-2));
        content.removeAllViews();
        if(loading){state.setText("Читаю локальные справочники…");return;}
        state.setText("Поиск по локальному архиву и расширенным справочникам. Не текущие предложения."+(seedIssue.isEmpty()?"":"\n"+seedIssue)+(geoIssue.isEmpty()?"":"\n"+geoIssue));
        if(!seedIssue.isEmpty()||!geoIssue.isEmpty())addConnectAction();
        if(query.isEmpty()){add(content,label(host,"Введите название услуги, товара, мастерской или номер детали.",15,INK,false),8);add(content,action("Найти по штрихкоду",()->{contextReturn=true;showBarcode(new Bundle());}),5);return;}
        if(DtcReferenceQuery.exact(query))add(content,action("Расшифровать код OBD-II",()->{contextReturn=true;showDtc(queryBundle());}),6);
        if(PackedBarcode.validCode(query)&&query.length()>=6)add(content,action("Точный поиск по штрихкоду",()->{contextReturn=true;showBarcode(queryBundle());}),6);
        List<UnifiedCatalogSearch.Group> matches=UnifiedCatalogSearch.find(catalog,query);
        if(matches.isEmpty())add(content,label(host,seedIssue.isEmpty()&&geoIssue.isEmpty()?"В проверенном локальном архиве нет точных совпадений.":"Полный результат локального архива неизвестен.",14,MUTED,false),8);
        String selectedCity=host.getPreferences(Activity.MODE_PRIVATE).getString("city_choice","");
        for(UnifiedCatalogSearch.Group group:matches){
            if(!selectedCity.isEmpty()&&(ArchiveCatalog.STORES.equals(group.kind)||ArchiveCatalog.WORKSHOPS.equals(group.kind)))continue;
            TextView heading=label(host,group.title+" · "+group.total+"\n"+source(group.kind),16,INK,true);heading.setAccessibilityHeading(true);add(content,heading,6);
            for(ArchiveCatalog.Item item:group.preview){
                LinearLayout row=new LinearLayout(host);row.setOrientation(LinearLayout.VERTICAL);pad(row,12,9);DashboardSurface.card(row,16,true);row.setMinimumHeight(dp(host,48));
                add(row,label(host,item.title,15,INK,true),0);
                if(!item.detail.isEmpty())add(row,label(host,item.detail,12,MUTED,false),2);
                add(row,label(host,item.source+(item.date.isEmpty()?"":" · "+item.date),11,MUTED,false),2);
                row.setFocusable(true);row.setOnClickListener(v->openUnifiedGroup(group.kind,item.id));add(content,row,5);
            }
            add(content,action("Все совпадения · "+group.total,()->openUnifiedGroup(group.kind,null)),6);
        }
        if(referenceSection==null)referenceSection=new UnifiedReferenceSection(host);
        add(content,referenceSection.create(query,this::openUnifiedSource),5);
    }
    private void openUnifiedSource(int route,Bundle state){
        if(closed||!unified)return;if(referenceSection!=null)referenceSection.cancel();contextReturn=true;directoryParent=false;
        if(route==7)showNational(state);else if(route==9)showProducts(state);else contextReturn=false;
    }
    private void openUnifiedGroup(String k,String id){
        unified=false;unifiedReturn=true;directory=false;directoryParent=false;contextReturn=false;categoryId="";kind=k;selected=id;limit=ArchiveCatalog.PAGE;render();scroll.scrollTo(0,0);
    }
    private void restoreSearch(String last){if(contextReturn)return;String clean=CatalogSnapshot.query(last);if(!clean.equals(query)){query=clean;selected=null;limit=ArchiveCatalog.PAGE;if(input!=null)input.setText(query);}}
    private Bundle queryBundle(){Bundle state=new Bundle();state.putString("query",query);return state;}
    private void returnRoot(){
        frame.removeAllViews();frame.addView(root,new FrameLayout.LayoutParams(-1,-1));
        if(contextReturn){contextReturn=false;int y=scroll.getScrollY();render();scroll.post(()->scroll.scrollTo(0,y));return;}
        if(directoryParent){directory=true;directoryParent=false;selected=null;}
        render();
        if(directory)scroll.scrollTo(0,0);
    }
    private void showSources(){
        if(unified)unifiedReturn=true;domainLanding=false;serviceDomain=null;unified=false;directory=true;directoryParent=false;contextReturn=false;categoryId="";selected=null;render();scroll.scrollTo(0,0);
    }
    private void renderDirectory(){
        content.removeAllViews();
        state.setText(CatalogDirectory.COUNT+" разделов · данные доступны после проверки или загрузки");
        if(!loading&&(!seedIssue.isEmpty()||!geoIssue.isEmpty()))addConnectAction();
        for(int group=0;group<CatalogDirectory.GROUPS.length;group++){
            TextView heading=label(host,CatalogDirectory.GROUPS[group],16,INK,true);
            heading.setAccessibilityHeading(true);add(content,heading,6);
            for(int i:CatalogDirectory.ROUTES[group]){
            final int route=i;LinearLayout row=new LinearLayout(host);row.setGravity(Gravity.CENTER_VERTICAL);pad(row,10,10);DashboardSurface.card(row,16,true);
            LinearLayout badge=new LinearLayout(host);badge.setGravity(Gravity.CENTER);DashboardSurface.badge(badge,13,false);badge.addView(new HomeStyle.Icon(host,CatalogDirectory.ICONS[i],BRAND),new LinearLayout.LayoutParams(dp(host,24),dp(host,24)));
            row.addView(badge,new LinearLayout.LayoutParams(dp(host,40),dp(host,40)));
            LinearLayout copy=new LinearLayout(host);copy.setOrientation(LinearLayout.VERTICAL);pad(copy,10,0);
            TextView title=label(host,CatalogDirectory.TITLES[i],15,INK,true);title.setMaxLines(2);title.setEllipsize(android.text.TextUtils.TruncateAt.END);add(copy,title,0);
            String base=CatalogDirectory.basic(i);String summary=CatalogDirectory.DETAILS[i];
            if(base!=null&&!loading)summary=issue(base).isEmpty()?catalog.filtered(base,"").size()+" записей · "+summary:"Источник недоступен · "+summary;
            TextView sub=label(host,summary,12,MUTED,false);sub.setMaxLines(2);sub.setEllipsize(android.text.TextUtils.TruncateAt.END);add(copy,sub,3);
            row.addView(copy,new LinearLayout.LayoutParams(0,-2,1));row.addView(label(host,"›",20,ACCENT,true),new LinearLayout.LayoutParams(dp(host,22),-2));
            row.setMinimumHeight(dp(host,58));row.setFocusable(true);row.setContentDescription(CatalogDirectory.TITLES[i]);row.setOnClickListener(v->selectDirectory(route));add(content,row,6);
            }
        }
    }
    private void selectDirectory(int which){
        if(closed||!CatalogDirectory.valid(which))return;
        directory=false;unified=false;directoryParent=true;contextReturn=false;categoryId="";selected=null;limit=ArchiveCatalog.PAGE;
        String basic=CatalogDirectory.basic(which);
        if(basic!=null){kind=basic;render();scroll.scrollTo(0,0);return;}
        Bundle state=queryBundle();render();
        switch(which){case 6:showRaw(state);break;case 7:showNational(state);break;case 8:showPrices(state);break;case 9:showProducts(state);break;case 10:showKnowledge(state);break;case 11:showRecalls(state);break;case 12:showEpa(state);break;case 13:showTsb(state);break;case 14:showHistorical(state);break;case 15:showBarcode(state);break;case 16:showDtc(state);break;default:break;}
    }
    private boolean categoryContext(String shownKind,String shownKey){
        return !closed&&!domainLanding&&!directory&&!unified&&!loading&&
            (ArchiveCatalog.SERVICES.equals(kind)||ArchiveCatalog.PRODUCTS.equals(kind))&&
            shownKind.equals(kind)&&java.util.Objects.equals(shownKey,key(kind))&&issue(kind).isEmpty();
    }
    private void showCategories(){
        final String shownKind=kind,shownKey=key(kind);
        if(!categoryContext(shownKind,shownKey))return;
        List<ArchiveCatalog.Category> cats=visibleCategories();
        int page=0;
        for(int n=0;n<cats.size();n++)if(cats.get(n).id.equals(categoryId)){page=n/ArchiveCatalog.CATEGORY_PAGE;break;}
        showCategoryPage(shownKind,shownKey,page);
    }
    private void showCategoryPage(String shownKind,String shownKey,int requestedPage){
        if(!categoryContext(shownKind,shownKey)){
            if(!closed)Toast.makeText(host,"Справочник изменился. Выберите категорию снова.",Toast.LENGTH_SHORT).show();
            return;
        }
        if(categoryModal==null)categoryModal=new KaretaModal(host);
        List<ArchiveCatalog.Category> cats=visibleCategories();
        int[] bounds=ArchiveCatalog.categoryPage(cats.size(),requestedPage);
        int start=bounds[0],end=bounds[1],last=bounds[2],page=start/ArchiveCatalog.CATEGORY_PAGE;
        List<KaretaModal.Action> choices=new ArrayList<>();
        choices.add(new KaretaModal.Action("grid","Все категории",categoryId.isEmpty()?"Выбрано":"",()->selectCategory(shownKind,shownKey,"")));
        if(page>0)choices.add(new KaretaModal.Action("chevron","Предыдущая страница","",()->showCategoryPage(shownKind,shownKey,page-1)));
        for(int n=start;n<end;n++){
            ArchiveCatalog.Category cat=cats.get(n);
            choices.add(new KaretaModal.Action("grid",cat.title,cat.count+" записей"+(cat.id.equals(categoryId)?" · Выбрано":""),()->selectCategory(shownKind,shownKey,cat.id)));
        }
        if(page<last)choices.add(new KaretaModal.Action("chevron","Следующая страница","",()->showCategoryPage(shownKind,shownKey,page+1)));
        String caption=last==0?"":"Страница "+(page+1)+" из "+(last+1);
        categoryModal.show("grid","Категории",caption,choices.toArray(new KaretaModal.Action[0]));
    }
    private void selectCategory(String shownKind,String shownKey,String selectedId){
        if(closed)return;
        if(!categoryContext(shownKind,shownKey)){
            Toast.makeText(host,"Справочник изменился. Выберите категорию снова.",Toast.LENGTH_SHORT).show();return;
        }
        if(!selectedId.isEmpty()){
            boolean exists=false;for(ArchiveCatalog.Category cat:visibleCategories())if(cat.id.equals(selectedId)){exists=true;break;}
            if(!exists)return;
        }
        if(categoryId.equals(selectedId))return;
        categoryId=selectedId;selected=null;limit=ArchiveCatalog.PAGE;render();scroll.scrollTo(0,0);
    }
    private void openContextReference(){
        if(closed||directory)return;Bundle state=queryBundle();contextReturn=true;
        if(ArchiveCatalog.SERVICES.equals(kind)){state.putBoolean("geo",false);state.putInt("filter",1);showNational(state);}
        else if(ArchiveCatalog.PRODUCTS.equals(kind))showProducts(state);
        else contextReturn=false;
    }
    private void showDtc(Bundle state){if(dtcPane!=null)return;dtcPane=new DtcReferencePane(host,state,()->back());frame.removeAllViews();frame.addView(dtcPane.create(),new FrameLayout.LayoutParams(-1,-1));}
    private void showBarcode(Bundle state){if(barcodePane!=null)return;barcodePane=new PackedBarcodePane(host,state,()->back());frame.removeAllViews();frame.addView(barcodePane.create(),new FrameLayout.LayoutParams(-1,-1));}
    private void showHistorical(Bundle state){if(historyPane!=null)return;historyPane=new HistoricalFuelPane(host,state,()->back());frame.removeAllViews();frame.addView(historyPane.create(),new FrameLayout.LayoutParams(-1,-1));}
    private void showTsb(Bundle state){if(tsbPane!=null)return;tsbPane=new TsbRegistryPane(host,state,()->back());frame.removeAllViews();frame.addView(tsbPane.create(),new FrameLayout.LayoutParams(-1,-1));}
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
    private void addConnectAction(){
        add(content,label(host,"Для загрузки нужен сопряжённый доверенный узел Linux. Список и объём данных подтверждаются отдельно.",12,MUTED,false),5);
        add(content,action("Подключить справочники к Linux",()->{
            if(closed)return;
            if(android.os.Build.VERSION.SDK_INT<31){Toast.makeText(host,"Пилот загрузки доступен с Android 12.",Toast.LENGTH_LONG).show();return;}
            if(host instanceof MainActivity)((MainActivity)host).openCatalogSetup();
            else Toast.makeText(host,"Откройте настройку справочников на главной.",Toast.LENGTH_LONG).show();
        }),7);
    }
    private String icon(String k){return ArchiveCatalog.SERVICES.equals(k)||ArchiveCatalog.WORKSHOPS.equals(k)?"tools":ArchiveCatalog.STORES.equals(k)?"shop":ArchiveCatalog.OEM.equals(k)?"search":"car";}
    private void actionIcon(TextView view,String icon){
        int id=host.getResources().getIdentifier("ms_"+icon,"drawable",host.getPackageName());
        if(id==0)return;android.graphics.drawable.Drawable d=host.getDrawable(id).mutate();d.setBounds(0,0,dp(host,22),dp(host,22));
        view.setCompoundDrawablesRelative(d,null,null,null);view.setCompoundDrawablePadding(dp(host,6));view.setCompoundDrawableTintList(android.content.res.ColorStateList.valueOf(ThemeStore.foreground(host,ACCENT)));
    }
    private TextView action(String text,Runnable run){TextView t=label(host,text,14,ACCENT,true);pad(t,12,12);t.setGravity(Gravity.CENTER);t.setMinHeight(dp(host,48));DashboardSurface.badge(t,16,true);t.setFocusable(true);t.setOnClickListener(v->run.run());return t;}
    private void detail(ArchiveCatalog.Item x){
        // Main Services already has a tagged section Back action with a
        // proven fallback at the top when navigation is hidden. Avoid a second
        // inline button; standalone/other archive entry points stay unchanged.
        if(!mainDomains||!(host instanceof MainActivity))add(content,action("‹ К списку",this::back),4);
        LinearLayout card=new LinearLayout(host);card.setOrientation(LinearLayout.VERTICAL);pad(card,14,12);DashboardSurface.card(card,16,false);
        add(card,label(host,x.title,21,INK,true),0);if(!x.detail.isEmpty())add(card,label(host,x.detail,14,INK,false),6);
        if(x.located()){
            String coords=String.format(Locale.ROOT,"%.6f, %.6f",x.lat,x.lon);
            add(card,label(host,"Координаты: "+coords,14,INK,false),8);
            add(card,action("Скопировать координаты",()->{
                android.content.ClipboardManager clipboard=(android.content.ClipboardManager)host.getSystemService(Activity.CLIPBOARD_SERVICE);
                if(clipboard!=null)clipboard.setPrimaryClip(android.content.ClipData.newPlainText("Координаты",coords));
            }),8);
            double[] xy=CityProjection.normalized(x.lat,x.lon);
            if(xy!=null&&!geoKey.isEmpty()){CatalogMapPreview map=new CatalogMapPreview(host,geoKey,xy);map.setContentDescription("Отмеченное место на проверенной карте");card.addView(map,new LinearLayout.LayoutParams(-1,dp(host,170)));
            add(card,label(host,geoAttribution,11,MUTED,false),3);}
            if(xy==null)add(card,label(host,geoAttribution,11,MUTED,false),3);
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
