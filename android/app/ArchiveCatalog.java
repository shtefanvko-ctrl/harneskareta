package org.microcore.genesis.lab;

import org.json.*;
import java.util.*;

/** Separate, read-only reference data; never overwrites a live catalog or booking. */
final class ArchiveCatalog {
    static final int MAX_ROWS=12000, PAGE=40, CATEGORY_PAGE=24;
    /** Bounded page slice for tactile category dialogs; total stays in the verified catalog. */
    static int[] categoryPage(int count,int requested){
        if(count<0||count>MAX_ROWS)throw new IllegalArgumentException("Invalid category count");
        int last=Math.max(0,(count-1)/CATEGORY_PAGE);
        int page=Math.max(0,Math.min(last,requested));
        int start=page*CATEGORY_PAGE;
        return new int[]{start,Math.min(count,start+CATEGORY_PAGE),last};
    }
    static final String SERVICES="services",PRODUCTS="products",OEM="oem",STORES="stores",WORKSHOPS="workshops",VEHICLES="vehicles";
    static final class Item {
        final String id,kind,title,detail,source,date,priceHistory,categoryId,categoryTitle;
        final double lat,lon;
        Item(String id,String kind,String title,String detail,String source,String date,double lat,double lon){
            this(id,kind,title,detail,source,date,lat,lon,"");
        }
        Item(String id,String kind,String title,String detail,String source,String date,double lat,double lon,String priceHistory){
            this(id,kind,title,detail,source,date,lat,lon,priceHistory,"","");
        }
        Item(String id,String kind,String title,String detail,String source,String date,double lat,double lon,String priceHistory,String categoryId,String categoryTitle){
            this.id=id;this.kind=kind;this.title=title;this.detail=detail;this.source=source;this.date=date;this.lat=lat;this.lon=lon;this.priceHistory=priceHistory;this.categoryId=categoryId;this.categoryTitle=categoryTitle;
        }
        boolean located(){return Double.isFinite(lat)&&Double.isFinite(lon)&&lat>=-90&&lat<=90&&lon>=-180&&lon<=180;}
    }
    final List<Item> items;
    ArchiveCatalog(List<Item> items){this.items=Collections.unmodifiableList(new ArrayList<>(items));}
    static ArchiveCatalog empty(){return new ArchiveCatalog(Collections.emptyList());}
    static ArchiveCatalog parse(String catalog,String geo) throws JSONException {
        List<Item> rows=new ArrayList<>();Set<String> seen=new HashSet<>();
        if(catalog!=null){
            JSONObject d=new JSONObject(catalog);if(d.getInt("schema")!=1)throw new JSONException("Archive schema");
            String sd=d.getString("service_snapshot_date"),pd=d.getString("product_snapshot_date");
            Map<String,String> serviceCats=categories(d.getJSONArray("service_categories"));
            Map<String,String> productCats=categories(d.getJSONArray("product_categories"));
            addCatalog(rows,seen,d.getJSONArray("services"),serviceCats,SERVICES,sd);
            addCatalog(rows,seen,d.getJSONArray("products"),productCats,PRODUCTS,pd);
            JSONArray vehicles=d.optJSONArray("vehicles");
            if(vehicles!=null){limit(vehicles);for(int i=0;i<vehicles.length();i++){
                JSONObject x=vehicles.getJSONObject(i);String id=clean(x,"id",150),title=clean(x,"title",170),source=clean(x,"source",180);
                if(id.isEmpty()||title.isEmpty()||source.isEmpty())throw new JSONException("Vehicle reference identity");
                add(rows,seen,new Item(id,VEHICLES,title,clean(x,"detail",230),source,clean(x,"date",32),Double.NaN,Double.NaN));
            }}
            JSONArray oe=d.optJSONArray("oem");if(oe!=null){
                limit(oe);
                for(int i=0;i<oe.length();i++){
                    JSONObject x=oe.getJSONObject(i);String title=clean(x,"oe_number",100);
                    String id=clean(x,"id",150),source=clean(x,"source_url",400);
                    if(title.isEmpty()||id.isEmpty()||source.isEmpty())throw new JSONException("OE identity");
                    String detail=join(clean(x,"brand",100),clean(x,"vehicle",120),clean(x,"part_title",140),clean(x,"status",150));
                    add(rows,seen,new Item(id,OEM,title,detail,source,clean(x,"date",32),Double.NaN,Double.NaN,clean(x,"price_history",800)));
                }
            }
        }
        if(geo!=null){
            JSONObject d=new JSONObject(geo),meta=d.getJSONObject("meta");
            String date=clean(meta,"snapshot_file_date",32);
            JSONArray places=d.getJSONArray("places");limit(places);
            for(int i=0;i<places.length();i++){
                JSONObject p=places.getJSONObject(i);
                String id=clean(p,"osm_type",12)+"/"+p.getLong("osm_id"),name=clean(p,"name",120),kind=clean(p,"kind",30);
                String source=clean(p,"source_url",400),detail=join(clean(p,"category",100),clean(p,"address",180));
                double lat=p.optDouble("latitude",Double.NaN),lon=p.optDouble("longitude",Double.NaN);
                if(name.isEmpty()||!source.startsWith("https://www.openstreetmap.org/")||!Double.isFinite(lat)||!Double.isFinite(lon)||lat<49||lat>51||lon<81||lon>84)continue;
                if("store".equals(kind)||"store_service".equals(kind))add(rows,seen,new Item(id,STORES,name,detail,source,date,lat,lon));
                if("service".equals(kind)||"store_service".equals(kind))add(rows,seen,new Item(id,WORKSHOPS,name,detail,source,date,lat,lon));
            }
        }
        return new ArchiveCatalog(rows);
    }
    private static Map<String,String> categories(JSONArray a)throws JSONException {
        limit(a);Map<String,String> m=new HashMap<>();
        for(int i=0;i<a.length();i++){JSONObject x=a.getJSONObject(i);String id=clean(x,"id",100),title=clean(x,"title",120);if(id.isEmpty()||title.isEmpty()||m.put(id,title)!=null)throw new JSONException("Category identity");}
        return m;
    }
    private static void addCatalog(List<Item> rows,Set<String> seen,JSONArray a,Map<String,String> cats,String kind,String date)throws JSONException{
        limit(a);for(int i=0;i<a.length();i++){
            JSONObject x=a.getJSONObject(i);String id=clean(x,"id",150),title=clean(x,"title",170),categoryId=clean(x,"category",100),cat=cats.get(categoryId);
            if(id.isEmpty()||title.isEmpty()||cat==null)throw new JSONException("Catalog identity/category");
            String detail=SERVICES.equals(kind)?cat:join(cat,clean(x,"brand",100),clean(x,"sku",100),clean(x,"oem",100));
            add(rows,seen,new Item(id,kind,title,detail,SERVICES.equals(kind)?"KARETA.KZ — сохранённый каталог":"GlobalTuning — сохранённый каталог",date,Double.NaN,Double.NaN,clean(x,"price_history",800),categoryId,cat));
        }
    }
    private static void limit(JSONArray a)throws JSONException{if(a.length()>MAX_ROWS)throw new JSONException("Archive row limit");}
    private static void add(List<Item> rows,Set<String> ids,Item i)throws JSONException {
        if(rows.size()>=MAX_ROWS||!ids.add(i.kind+"\u0000"+i.id))throw new JSONException("Archive duplicate/limit");
        rows.add(i);
    }
    private static String clean(JSONObject o,String key,int max){
        Object v=o.opt(key);if(!(v instanceof String))return "";
        String s=((String)v).replaceAll("[\\p{Cc}\\p{Cf}]"," ").trim();
        return s.substring(0,s.offsetByCodePoints(0,Math.min(max,s.codePointCount(0,s.length()))));
    }
    private static String join(String... values){StringBuilder b=new StringBuilder();for(String s:values)if(s!=null&&!s.isEmpty()){if(b.length()>0)b.append(" · ");b.append(s);}return b.toString();}
    static final class Category{final String id,title;int count;Category(String id,String title){this.id=id;this.title=title;}}
    List<Category> categories(String kind){
        Map<String,Category> groups=new LinkedHashMap<>();for(Item i:items)if(kind.equals(i.kind)&&!i.categoryId.isEmpty()){
            Category c=groups.get(i.categoryId);if(c==null){c=new Category(i.categoryId,i.categoryTitle);groups.put(i.categoryId,c);}c.count++;
        }
        List<Category> out=new ArrayList<>(groups.values());out.sort(Comparator.comparing((Category c)->c.title).thenComparing(c->c.id));return out;
    }
    List<Item> filtered(String kind,String raw){return filtered(kind,raw,"");}
    List<Item> filtered(String kind,String raw,String categoryId){
        String q=CatalogSnapshot.query(raw).toLowerCase(Locale.ROOT).replace('ё','е');
        ArrayList<Item> result=new ArrayList<>();
        for(Item i:items)if(kind.equals(i.kind)&&(categoryId==null||categoryId.isEmpty()||categoryId.equals(i.categoryId))){
            String text=(i.title+" "+i.detail).toLowerCase(Locale.ROOT).replace('ё','е');
            boolean ok=true;for(String word:q.split("\\s+"))if(!text.contains(searchTerm(word))){ok=false;break;}
            if(!ok&&(OEM.equals(kind)||PRODUCTS.equals(kind))&&q.matches("[a-z0-9\\s./-]+")&&q.matches(".*[0-9].*")){String key=number(q);if(key.length()>=3&&number(i.title+" "+i.detail).contains(key))ok=true;}
            if(ok)result.add(i);
        }
        return result;
    }
    Item find(String kind,String id){if(id==null)return null;for(Item i:items)if(kind.equals(i.kind)&&id.equals(i.id))return i;return null;}
    /** Small explicit inflection map, not fuzzy provider or compatibility inference. */
    static String searchTerm(String word){
        switch(word){
            case "масло":case "масла":case "масле":case "маслом":case "масел":return "масл";
            case "фильтр":case "фильтра":case "фильтры":case "фильтров":case "фильтром":return "фильтр";
            case "замена":case "замену":case "заменить":case "заменой":return "замен";
            default:return word;
        }
    }
    private static String number(String s){return s.toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9]","");}
}
