package org.microcore.genesis.lab;

import java.util.Collections;

final class WorldReferenceRouteTest {
    private static WorldRegistry.Item item(String category,String title){
        return new WorldRegistry.Item("test",category,title,"Private address",Collections.singletonList(new WorldRegistry.Note("Private history",1)));
    }
    public static void main(String[] args){
        WorldReferenceRoute car=WorldReferenceRoute.forItem(item("garage","  Nissan Murano  "));
        if(car==null||!ArchiveCatalog.VEHICLES.equals(car.kind)||car.repair||!"Nissan Murano".equals(car.query))throw new AssertionError("garage reference");
        WorldReferenceRoute device=WorldReferenceRoute.forItem(item("devices","Пылесос"));
        if(device==null||!ArchiveCatalog.SERVICES.equals(device.kind)||!device.repair||!"Пылесос".equals(device.query))throw new AssertionError("device reference");
        if(WorldReferenceRoute.forItem(item("home","Private property"))!=null||WorldReferenceRoute.forItem(null)!=null)throw new AssertionError("private home does not route");
        System.out.println("WorldReferenceRouteTest passed: local title only; garage/device routes; home unchanged");
    }
}
