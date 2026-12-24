package org.microcore.genesis.lab;

/** Saved native search navigation independent of Views and cached network access. */
final class CatalogPaneState {
    final String query, detailSection, detailId;
    final int tab, scroll;
    CatalogPaneState(String query,int tab,int scroll,String section,String id){
        this.query=CatalogSnapshot.query(query);
        this.tab=Math.max(-1,Math.min(2,tab));
        this.scroll=Math.max(0,scroll);
        boolean valid=CatalogSnapshot.SERVICES.equals(section)||CatalogSnapshot.MASTERS.equals(section)||CatalogSnapshot.STATIONS.equals(section);
        this.detailSection=valid&&id!=null&&!id.isEmpty()?section:null;
        this.detailId=detailSection==null?null:id;
    }
    CatalogSnapshot.Card detail(CatalogSnapshot snapshot){return snapshot==null||detailId==null?null:snapshot.find(detailSection,detailId);}
    CatalogPaneState back(){return new CatalogPaneState(query,tab,scroll,null,null);}
}
