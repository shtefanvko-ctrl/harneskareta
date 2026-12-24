package org.microcore.genesis.lab;
/** Escape LIKE wildcards; search is bound as parameters, not interpolated SQL. */
final class RawVehicleQuery {
    static final int PAGE=40;
    static final String WHERE="make_name LIKE ? ESCAPE '\\' OR model_name LIKE ? ESCAPE '\\' OR CAST(make_id AS TEXT) LIKE ? ESCAPE '\\' OR CAST(model_id AS TEXT) LIKE ? ESCAPE '\\'";
    static String[] args(String query){String n="%"+CatalogSnapshot.query(query).replace("\\","\\\\").replace("%","\\%").replace("_","\\_")+"%";return new String[]{n,n,n,n};}
    static int page(int requested,int total){return Math.max(0,Math.min(requested,Math.max(0,(total-1)/PAGE)));}
}
