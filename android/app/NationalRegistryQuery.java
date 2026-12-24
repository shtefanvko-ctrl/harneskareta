package org.microcore.genesis.lab;
import java.util.*;
/** Fixed schema and bounded paging; no user text is SQL syntax. */
final class NationalRegistryQuery {
    static final int PAGE=40;
    static final String[] GEO_FILTERS={"Все города","Усть-Каменогорск","Магазины","Точки услуг","Город не указан","Общественные объекты","Населённые места и территории"};
    static final String[] CLASS_FILTERS={"Все справочники","SKU","KPVED","OKED","SKPP","SKUVT","SVMSP","NKIPC","SKPSH","CPC3"};
    static String search(String q){return CatalogSnapshot.query(q).toLowerCase(Locale.ROOT).replace('ё','е');}
    static String like(String q){return "%"+search(q).replace("\\","\\\\").replace("%","\\%").replace("_","\\_")+"%";}
    static int filter(boolean geo,int f){return Math.max(0,Math.min(f,(geo?GEO_FILTERS:CLASS_FILTERS).length-1));}
    static boolean territories(boolean geo,int f){return geo&&f==6;}
    static String where(boolean geo,int requested){int f=filter(geo,requested);if(f==0||territories(geo,f))return "search_text LIKE ? ESCAPE '\\'";if(geo){String[] clauses={"","city=?","kind=?","kind=?","city=''","kind=?"};return "search_text LIKE ? ESCAPE '\\' AND "+clauses[f];}return "search_text LIKE ? ESCAPE '\\' AND source_id=?";}
    static String[] args(boolean geo,int requested,String q){int f=filter(geo,requested);String like=like(q);if(f==0||geo&&f==4||territories(geo,f))return new String[]{like};String value=geo?(f==1?"Усть-Каменогорск":f==2?"store":f==5?"facility":"service"):CLASS_FILTERS[f];return new String[]{like,value};}
    static String whereExtra(int f){return "search_text LIKE ? ESCAPE '\\'"+(f>0&&f<=3?" AND source_id=?":"");}
    static String[] argsExtra(int f,String q){String l=like(q);String[] ids={"","KARETA_TO","KARETA_CANDIDATE","KARETA_GENERATION"};return f>0&&f<=3?new String[]{l,ids[f]}:new String[]{l};}
    static int page(int requested,int total){return Math.max(0,Math.min(requested,Math.max(0,(total-1)/PAGE)));}
}
