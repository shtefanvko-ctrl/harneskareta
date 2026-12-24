package org.microcore.genesis.lab;

/** Explicit, local-only reference route derived from the selected object's title, not its notes. */
final class WorldReferenceRoute {
    final String kind,query;
    final boolean repair;
    private WorldReferenceRoute(String kind,String query,boolean repair){this.kind=kind;this.query=query;this.repair=repair;}
    static WorldReferenceRoute forItem(WorldRegistry.Item item){
        if(item==null)return null;
        String query=CatalogSnapshot.query(item.title);
        if("garage".equals(item.category))return new WorldReferenceRoute(ArchiveCatalog.VEHICLES,query,false);
        if("devices".equals(item.category))return new WorldReferenceRoute(ArchiveCatalog.SERVICES,query,true);
        return null; // the home remains a private property screen
    }
}
