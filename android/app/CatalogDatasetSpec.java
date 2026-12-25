package org.microcore.genesis.lab;
import java.util.*;
/** Fixed public reference assets. No path or URL from network is used. */
final class CatalogDatasetSpec {
    static final long MIB=1048576L;
    final String id, filename; final long min, max; final boolean database;
    private CatalogDatasetSpec(String id,String name,long min,long max,boolean db) {
        this.id=id;this.filename=name;this.min=min;this.max=max;database=db;
    }
    static final Map<String,CatalogDatasetSpec> ALL;
    static {
        LinkedHashMap<String,CatalogDatasetSpec> m=new LinkedHashMap<>();
        for(String id:("archive-extras archive-reference-prices epa-vehicle-mobile global-products-mobile historical-fuel-guide-mobile kz-food-products-mobile national-classifiers national-geo national-prices nhtsa-recall-mobile nhtsa-tsb-packed obdex-mobile off-mobile-barcode-shard-01 off-mobile-barcode-shard-02 off-mobile-barcode-shard-03 onet-mobile open-observed-prices open-repair-mobile vpic-raw").split(" "))
            m.put(id,new CatalogDatasetSpec(id,id+".sqlite",100,512*MIB,true));
        add(m,"kareta-offline-seed","kareta-offline-seed.json",8*MIB);
        add(m,"kz-city-region-boundaries","kz-city-region-boundaries.json",16*MIB);
        add(m,"off-mobile-barcode-shards","off-mobile-barcode-shards.json",MIB);
        add(m,"osk-open-places","osk-open-places.json",8*MIB);
        add(m,"obdex-attribution","OBDEX-ATTRIBUTION.txt",65536);
        add(m,"obdex-license-data","OBDEX-LICENSE-DATA.txt",65536);
        add(m,"off-attribution","OFF-ATTRIBUTION.txt",65536);
        add(m,"osm-attribution","OSM-ATTRIBUTION.txt",65536);
        add(m,"osk-overview","osk-overview.png",MIB);
        ALL=Collections.unmodifiableMap(m);
    }
    private static void add(Map<String,CatalogDatasetSpec> m,String id,String name,long max){
        m.put(id,new CatalogDatasetSpec(id,name,1,max,false));
    }
    static boolean digest(String v){return v!=null&&v.matches("[0-9a-f]{64}")&&!v.equals("0000000000000000000000000000000000000000000000000000000000000000");}
    /** Dependencies must all be readable from one verified generation. */
    static List<String> family(String id){
        if(!ALL.containsKey(id))throw new IllegalArgumentException("unknown asset");
        if(id.startsWith("off-mobile-barcode-shard-")||id.equals("off-mobile-barcode-shards")||id.equals("off-attribution"))
            return Arrays.asList("off-mobile-barcode-shard-01","off-mobile-barcode-shard-02","off-mobile-barcode-shard-03","off-mobile-barcode-shards","off-attribution");
        if(id.equals("obdex-mobile")||id.startsWith("obdex-"))
            return Arrays.asList("obdex-mobile","obdex-attribution","obdex-license-data");
        if(id.equals("national-geo")||id.equals("kz-city-region-boundaries")||id.equals("osk-open-places")||id.equals("osk-overview")||id.equals("osm-attribution"))
            return Arrays.asList("national-geo","kz-city-region-boundaries","osk-open-places","osk-overview","osm-attribution");
        return Arrays.asList(id);
    }
    static List<String> priority(){
        LinkedHashSet<String> a=new LinkedHashSet<>(Arrays.asList("kareta-offline-seed","obdex-attribution","obdex-license-data","obdex-mobile","national-classifiers","kz-city-region-boundaries","osm-attribution","osk-overview","osk-open-places","national-geo"));
        for(String id:ALL.keySet())if(!id.startsWith("off-"))a.add(id);
        a.add("off-attribution");a.add("off-mobile-barcode-shards");for(String id:ALL.keySet())a.add(id);
        return Collections.unmodifiableList(new ArrayList<>(a));
    }
}
