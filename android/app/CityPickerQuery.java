package org.microcore.genesis.lab;
import java.util.Locale;
/** Fixed queries; historical and abandoned records are not suggested as current places. */
final class CityPickerQuery {
    static final String WHERE="feature_class='P' AND status='reference_only' AND search_text LIKE ? ESCAPE '\\'";
    static final String ORDER="CASE WHEN geoname_id=1520316 THEN 0 WHEN feature_code IN ('PPLC','PPLA') THEN 1 ELSE 2 END,name,geoname_id";
    static String[] args(String q,int limit){return new String[]{NationalRegistryQuery.like(q),Integer.toString(Math.max(1,Math.min(40,limit)))};}
    private static String normal(String s){return CatalogSnapshot.query(s).toLowerCase(Locale.ROOT).replace('ё','е');}
    static String display(long id,String name,String aliases,String query){
        if(id==1520316){
            if("усть-каменогорск".equals(normal(name)))return "Усть-Каменогорск";
            if(aliases!=null)for(String alias:aliases.split(","))if("усть-каменогорск".equals(normal(alias)))return "Усть-Каменогорск";
        }
        String q=CatalogSnapshot.query(query).toLowerCase(Locale.ROOT).replace('ё','е');
        if(aliases!=null&&!q.isEmpty())for(String a:aliases.split(","))if(a.toLowerCase(Locale.ROOT).replace('ё','е').equals(q)&&!a.isEmpty())return a;
        return name==null?"":name;
    }
}
