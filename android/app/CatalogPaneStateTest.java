package org.microcore.genesis.lab;
import java.util.Arrays;
final class CatalogPaneStateTest {
    public static void main(String[] args){
        CatalogSnapshot.Card master=new CatalogSnapshot.Card(CatalogSnapshot.MASTERS,"same","Мастер","Описание");
        CatalogSnapshot.Card station=new CatalogSnapshot.Card(CatalogSnapshot.STATIONS,"same","СТО","Описание");
        CatalogSnapshot snapshot=new CatalogSnapshot(1,Arrays.asList(master,station));
        CatalogPaneState s=new CatalogPaneState("мастер",1,180,CatalogSnapshot.MASTERS,"same");
        if(s.detail(snapshot)!=master)throw new AssertionError("section scoped identity");
        CatalogPaneState back=s.back();
        if(!back.query.equals(s.query)||back.tab!=1||back.scroll!=180||back.detail(snapshot)!=null)throw new AssertionError("back retains search");
        if(s.detail(null)!=null||new CatalogPaneState("",1,0,"other","same").detail(snapshot)!=null)throw new AssertionError("do not invent detail");
        CatalogPaneState invalid=new CatalogPaneState(null,100,-1,CatalogSnapshot.MASTERS,"unknown");
        if(invalid.tab!=2||invalid.scroll!=0||invalid.detail(snapshot)!=null)throw new AssertionError("bounded restore");
        System.out.println("CatalogPaneStateTest passed");
    }
}
