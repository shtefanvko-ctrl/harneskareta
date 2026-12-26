package org.microcore.genesis.lab;
final class ArchiveCatalogTest {
    public static void main(String[] args)throws Exception {
        String data="{\"schema\":1,\"service_snapshot_date\":\"2026-08-06\",\"product_snapshot_date\":\"2026-06-04\",\"service_categories\":[{\"id\":\"m\",\"title\":\"ТО\"}],\"product_categories\":[{\"id\":\"p\",\"title\":\"Детали\"}],\"services\":[{\"id\":\"x\",\"category\":\"m\",\"title\":\"Замена масла\"}],\"products\":[{\"id\":\"x\",\"category\":\"p\",\"title\":\"Фильтр\",\"sku\":\"123-45\"}]}";
        String geo="{\"meta\":{\"snapshot_file_date\":\"2026-12-22\"},\"places\":[{\"osm_type\":\"node\",\"osm_id\":7,\"name\":\"Мастерская\",\"kind\":\"store_service\",\"category\":\"shop:car_repair\",\"latitude\":49.95,\"longitude\":82.6,\"source_url\":\"https://www.openstreetmap.org/node/7\"}]}";
        ArchiveCatalog d=ArchiveCatalog.parse(data,geo);
        if(d.filtered(ArchiveCatalog.SERVICES,"масла").size()!=1||d.filtered(ArchiveCatalog.PRODUCTS,"12345").size()!=1||d.filtered(ArchiveCatalog.STORES,"").size()!=1||d.filtered(ArchiveCatalog.WORKSHOPS,"").size()!=1)throw new AssertionError("archive scopes");
        if(d.find(ArchiveCatalog.PRODUCTS,"x").located()||!d.find(ArchiveCatalog.STORES,"node/7").located())throw new AssertionError("coordinates not invented");
        if(ArchiveCatalog.parse(null,null).items.size()!=0)throw new AssertionError("absent archive");
        try{ArchiveCatalog.parse(data.replace("\"category\":\"m\"","\"category\":\"missing\""),null);throw new AssertionError("orphan category");}catch(org.json.JSONException expected){}
        if(d.categories(ArchiveCatalog.SERVICES).size()!=1||!d.categories(ArchiveCatalog.SERVICES).get(0).id.equals("m")||d.categories(ArchiveCatalog.SERVICES).get(0).count!=1)throw new AssertionError("source categories");
        if(d.filtered(ArchiveCatalog.SERVICES,"","m").size()!=1||!d.filtered(ArchiveCatalog.SERVICES,"","p").isEmpty()||!d.filtered(ArchiveCatalog.PRODUCTS,"масла","p").isEmpty())throw new AssertionError("scoped category and search");
        if(d.filtered(ArchiveCatalog.SERVICES,"заменить масло").size()!=1)throw new AssertionError("explicit Russian forms");
        if(!d.filtered(ArchiveCatalog.PRODUCTS,"масло 12345").isEmpty())throw new AssertionError("identifier fallback cannot ignore words");
        int[] sizes={0,1,24,25,48,49,ArchiveCatalog.MAX_ROWS};
        for(int count:sizes){
            int[] first=ArchiveCatalog.categoryPage(count,Integer.MIN_VALUE);
            int[] last=ArchiveCatalog.categoryPage(count,Integer.MAX_VALUE);
            if(first[0]!=0||first[1]!=Math.min(count,ArchiveCatalog.CATEGORY_PAGE)||last[1]!=count||last[1]-last[0]>ArchiveCatalog.CATEGORY_PAGE)
                throw new AssertionError("bounded modal page");
            int cursor=0;
            for(int page=0;page<=last[2];page++){
                int[] bounds=ArchiveCatalog.categoryPage(count,page);
                if(bounds[0]!=cursor||bounds[1]-bounds[0]>ArchiveCatalog.CATEGORY_PAGE)throw new AssertionError("gap/overlap");
                cursor=bounds[1];
            }
            if(cursor!=count)throw new AssertionError("category omission");
        }
        try{ArchiveCatalog.categoryPage(ArchiveCatalog.MAX_ROWS+1,0);throw new AssertionError("unbounded catalog");}
        catch(IllegalArgumentException expected){}
        System.out.println("ArchiveCatalogTest passed");
    }
}
