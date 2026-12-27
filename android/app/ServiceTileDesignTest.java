package org.microcore.genesis.lab;

final class ServiceTileDesignTest {
    private static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
    public static void main(String[] args){
        check(ServiceTileDesign.columns(320,1f)==1,"tiny screen");
        check(ServiceTileDesign.columns(360,1f)==2,"normal screen");
        check(ServiceTileDesign.columns(480,1.3f)==1,"large fonts");
        check(ServiceTileDesign.columns(480,1f)==2,"wide screen");
        check(ServiceTileDesign.rank("maintenance")<ServiceTileDesign.rank("diagnostics"),"reference order");
        check(ServiceTileDesign.rank("glass")<ServiceTileDesign.rank("new_valid_category"),"unknown stays after known");
        check(ServiceTileDesign.icon("diagnostics").equals("activity"),"stable diagnostic glyph");
        check(ServiceTileDesign.specialIcon("brakes")&&ServiceTileDesign.specialIcon("tires"),"distinct brake/tire paths");
        check(!ServiceTileDesign.specialIcon("unknown")&&ServiceTileDesign.icon("unknown").equals("tools"),"neutral fallback");
        check(ServiceTileDesign.icon(null).equals("tools"),"null fallback");
        check(ServiceTileDesign.accessibleLabel("Диагностика","").equals("Диагностика"),"category label");
        check(ServiceTileDesign.accessibleLabel("Замена масла","Цена не подтверждена").equals("Замена масла. Цена не подтверждена"),"price disclosure announced");
        check(ServiceTileDesign.accessibleLabel("ТО",null).equals("ТО"),"null disclosure");
        System.out.println("ServiceTileDesignTest PASS (13)");
    }
}
