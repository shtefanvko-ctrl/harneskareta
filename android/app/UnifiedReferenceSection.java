package org.microcore.genesis.lab;
import android.app.Activity;import android.content.SharedPreferences;import android.database.Cursor;import android.database.sqlite.SQLiteDatabase;import android.os.*;import android.widget.*;import android.view.View;
import java.io.*;import java.util.*;import java.util.concurrent.*;
import static org.microcore.genesis.lab.HomeStyle.*;
/** Bounded async preview from independent verified SQLite sources. Never asserts availability. */
final class UnifiedReferenceSection {
 interface Open {void source(int route,Bundle state);}
 private static final ExecutorService IO=Executors.newSingleThreadExecutor();
 private final Activity host;private final Handler ui=new Handler(Looper.getMainLooper());private final RegistryQueryEpoch epoch=new RegistryQueryEpoch();
 private final CatalogReaderBridge bridge;private Runnable pending;
 UnifiedReferenceSection(Activity host){this.host=host;bridge=new CatalogReaderBridge(host);}
 void cancel(){epoch.advance();if(pending!=null)ui.removeCallbacks(pending);}
 private SQLiteDatabase product(CatalogReadSelection.Selected chosen,boolean world)throws Exception{
  return ProductRegistryPane.openRead(host,bridge,chosen,world);
 }
 private GeoCityScope.Match resolve(SQLiteDatabase db,String selected,String region,long id,String kato){
  String primary="",aliases="";
  if(id>0)try(Cursor c=db.rawQuery("SELECT name,alternate_names,region FROM territories WHERE geoname_id=? AND feature_class='P' AND status='reference_only'",new String[]{Long.toString(id)})){if(!c.moveToFirst())return null;primary=c.getString(0);aliases=c.getString(1);String actual=c.getString(2);if(!GeoCityScope.sameIdentity(selected,region,primary,aliases,actual))return null;region=actual;}
  List<GeoCityScope.Match> pairs=new ArrayList<>();try(Cursor c=db.rawQuery("SELECT DISTINCT city,region FROM places WHERE city<>''",null)){while(c.moveToNext())pairs.add(new GeoCityScope.Match(c.getString(0),c.getString(1)));}
  if(!kato.isEmpty()){
   if(id!=0)return null;
   try(InputStream source=host.getAssets().open(KatoCityIndex.ASSET)){return KatoGeoScope.resolve(KatoCityIndex.read(source),kato,selected,region,pairs);}catch(IOException failure){return null;}
  }
  return GeoCityScope.resolve(selected,region,primary,aliases,pairs);
 }
 private static final class Group{
  String title,note;int count,route;Bundle state;List<String[]> rows=new ArrayList<>();
  Group(String title,String note,int route,Bundle state){this.title=title;this.note=note;this.route=route;this.state=state;}
 }
 private static Group read(SQLiteDatabase d,Group g,String table,String select,String order,UnifiedSourceQuery.Plan p){
  try(Cursor c=d.rawQuery("SELECT COUNT(*) FROM "+table+" WHERE "+p.where,p.args)){if(c.moveToFirst())g.count=c.getInt(0);}
  String[] args=Arrays.copyOf(p.args,p.args.length+1);args[p.args.length]=Integer.toString(UnifiedSourceQuery.PREVIEW);
  try(Cursor c=d.rawQuery("SELECT "+select+" FROM "+table+" WHERE "+p.where+" ORDER BY "+order+" LIMIT ?",args)){while(c.moveToNext()){String[] row=new String[3];for(int i=0;i<3;i++)row[i]=c.isNull(i)?"":c.getString(i);g.rows.add(row);}}
  return g;
 }
 private static Bundle state(String query){Bundle b=new Bundle();b.putString("query",query);return b;}
 View create(String raw,Open open){
  cancel();String q=CatalogSnapshot.query(raw);LinearLayout section=new LinearLayout(host);section.setOrientation(LinearLayout.VERTICAL);
  TextView status=label(host,"Дополняю выдачу по городу и реестрам товаров…",12,MUTED,false);add(section,status,5);
  if(q.isEmpty()){status.setText("Введите запрос для поиска по расширенным источникам.");return section;}
  SharedPreferences prefs=host.getPreferences(Activity.MODE_PRIVATE);String city=prefs.getString("city_choice",""),region=prefs.getString("city_region","");long id=prefs.getLong("city_geoname_id",0);String kato=prefs.getString("city_kato","");
  int ticket=epoch.advance();
  pending=()->IO.execute(()->{
   if(!epoch.isCurrent(ticket))return;List<Group> groups=new ArrayList<>();List<String> notes=new ArrayList<>();Set<String> kzCodes=new HashSet<>();boolean kzOK=false;
   try{
    CatalogReadSelection.Selected geo=bridge.select(CatalogGeoFamily.ID);if(!geo.includes(CatalogGeoFamily.ID))throw new IOException("unavailable");
    String attribution=CatalogGeoFamily.verifyAttribution(bridge,geo);
    List<Group> staged=new ArrayList<>();String scopeNote=null;
    try(SQLiteDatabase d=CatalogGeoFamily.open(host,bridge,geo)){
     GeoCityScope.Match selected=resolve(d,city,region,id,kato);
     if(selected==null)scopeNote=city.isEmpty()?"Выберите город в шапке для поиска местных точек.":"Город не совпал однозначно с картой; местные точки не угадываю.";
     else for(String kind:new String[]{"service","store"}){
      Bundle b=state(q);b.putBoolean("geo",true);b.putInt("filter",kind.equals("store")?8:9);
      Group g=new Group((kind.equals("store")?"Магазины":"Точки услуг")+" · "+selected.name,
       CatalogReaderSource.label(geo,"OSM / GeoNames")+" · публичные точки, не подтверждённые предложения.\n"+attribution,7,b);
      staged.add(read(d,g,"places","name,category,city||' · '||region||' '||address","name,osm_key",UnifiedSourceQuery.geo(q,selected,kind)));
     }
    }
    bridge.requireStillSelected(geo,CatalogGeoFamily.ID);groups.addAll(staged);if(scopeNote!=null)notes.add(scopeNote);
   }catch(Exception e){notes.add("Географический справочник недоступен; не подменяю результат.");}
   if(!epoch.isCurrent(ticket))return;
   try{
    CatalogReadSelection.Selected kz=bridge.select(ProductRegistryPane.KZ);if(!kz.includes(ProductRegistryPane.KZ))throw new IOException("unavailable");
    Group staged;Set<String> candidateCodes=new HashSet<>();
    try(SQLiteDatabase d=product(kz,false)){
     UnifiedSourceQuery.Plan kp=UnifiedSourceQuery.products(q);
     // Bound the dedup set before collecting codes. If too many, do not claim dedup.
     try(Cursor c=d.rawQuery("SELECT DISTINCT code FROM products WHERE "+kp.where+" AND code<>'' LIMIT 900",kp.args)){while(c.moveToNext())candidateCodes.add(c.getString(0));}
     Bundle b=state(q);b.putBoolean("worldwide",false);
     staged=read(d,new Group("Товарные коды Казахстана",CatalogReaderSource.label(kz,"Open Food Facts / Open Prices")+" · не местное наличие.",9,b),"products","CASE WHEN name='' THEN code ELSE name END,brand,code","name,code",kp);
    }
    bridge.requireStillSelected(kz,ProductRegistryPane.KZ);groups.add(staged);kzCodes=candidateCodes;kzOK=true;
   }catch(Exception e){notes.add("Казахстанский товарный реестр недоступен.");}
   if(!epoch.isCurrent(ticket))return;
   try{
    CatalogReadSelection.Selected world=bridge.select(ProductRegistryPane.WORLD);if(!world.includes(ProductRegistryPane.WORLD))throw new IOException("unavailable");
    Group staged;
    try(SQLiteDatabase d=product(world,true)){
     UnifiedSourceQuery.Plan p=UnifiedSourceQuery.products(q);
     boolean excluded=kzOK&&!kzCodes.isEmpty()&&kzCodes.size()<900;
     if(excluded){List<String> a=new ArrayList<>(Arrays.asList(p.args));a.addAll(kzCodes);p=new UnifiedSourceQuery.Plan(p.where+" AND code NOT IN ("+String.join(",",Collections.nCopies(kzCodes.size(),"?"))+")",a.toArray(new String[0]));}
     Bundle b=state(q);b.putBoolean("worldwide",true);
     staged=read(d,new Group("Мировой товарный реестр",CatalogReaderSource.label(world,"Open Food Facts · поисковая выборка")+" · "+(excluded?"исключены совпавшие коды из реестра Казахстана; не наличие в Казахстане.":"возможны совпадения с реестром Казахстана; не наличие в Казахстане."),9,b),"products","CASE WHEN name='' THEN code ELSE name END,brand,code","name,code",p);
    }
    bridge.requireStillSelected(world,ProductRegistryPane.WORLD);groups.add(staged);
   }catch(Exception e){notes.add("Мировой товарный реестр недоступен.");}
   ui.post(()->{if(!epoch.isCurrent(ticket)||host.isDestroyed())return;section.removeAllViews();boolean any=false;
    for(Group g:groups){if(g.count==0)continue;any=true;TextView h=label(host,g.title+" · "+g.count,16,INK,true);h.setAccessibilityHeading(true);add(section,h,5);add(section,label(host,g.note,12,MUTED,false),3);
     for(String[] row:g.rows){LinearLayout item=new LinearLayout(host);item.setOrientation(LinearLayout.VERTICAL);pad(item,12,9);surface(item,PAPER,16,BORDER,false);item.setMinimumHeight(dp(host,48));add(item,label(host,row[0],15,INK,true),0);add(item,label(host,row[1]+" · "+row[2],12,MUTED,false),3);item.setFocusable(true);item.setOnClickListener(v->{if(!epoch.isCurrent(ticket))return;Bundle target=new Bundle(g.state);target.putString("query",g.route==9?row[2]:row[0]);open.source(g.route,target);});add(section,item,5);}
     TextView go=label(host,"Открыть реестр ›",14,ACCENT,true);go.setMinHeight(dp(host,48));pad(go,10,8);surface(go,TINT,14,0,true);go.setFocusable(true);go.setOnClickListener(v->{if(epoch.isCurrent(ticket))open.source(g.route,g.state);});add(section,go,5);
    }
    if(!any)add(section,label(host,notes.isEmpty()?"В проверенных дополнительных справочниках нет совпадений.":groups.isEmpty()?"Полный результат неизвестен.":"В доступных проверенных справочниках нет совпадений; полный результат неизвестен.",13,MUTED,false),5);
    for(String note:notes)add(section,label(host,note,12,MUTED,false),5);
   });
  });ui.postDelayed(pending,300);return section;
 }
}
