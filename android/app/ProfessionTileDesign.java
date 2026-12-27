package org.microcore.genesis.lab;

import java.util.*;

/** Suggested search terms only: no provider, credential, qualification or availability claim. */
final class ProfessionTileDesign {
    private ProfessionTileDesign(){}
    static final class Tile {
        final String label,icon;
        Tile(String label,String icon){this.label=label;this.icon=icon;}
    }
    private static final Map<ServiceDomain,List<Tile>> BY_DOMAIN;
    static {
        EnumMap<ServiceDomain,List<Tile>> map=new EnumMap<>(ServiceDomain.class);
        map.put(ServiceDomain.AUTOMOBILE,list(
            new Tile("Автомеханик","tools"),new Tile("Диагност","activity"),
            new Tile("Автоэлектрик","chip"),new Tile("Моторист","car")));
        map.put(ServiceDomain.HOME,list(
            new Tile("Сантехник","tools"),new Tile("Электрик","activity"),
            new Tile("Плотник","house"),new Tile("Маляр","spark")));
        map.put(ServiceDomain.DEVICE,list(
            new Tile("Мастер по ремонту компьютеров","chip"),
            new Tile("Мастер по ремонту телефонов","tools"),
            new Tile("Мастер по ремонту бытовой техники","house")));
        BY_DOMAIN=Collections.unmodifiableMap(map);
    }
    private static List<Tile> list(Tile... tiles){return Collections.unmodifiableList(Arrays.asList(tiles));}
    static List<Tile> tiles(ServiceDomain domain){
        return domain==null?Collections.emptyList():BY_DOMAIN.getOrDefault(domain,Collections.emptyList());
    }
    static int columns(int widthDp,float fontScale){return ServiceTileDesign.columns(widthDp,fontScale);}
    static boolean show(boolean organizations,String query){return !organizations&&query!=null&&query.trim().isEmpty();}
    /** Search by an exact chosen local shortcut, never use arbitrary injected label. */
    static String query(ServiceDomain domain,String label){
        if(label==null)return null;
        for(Tile tile:tiles(domain))if(tile.label.equals(label))return tile.label;
        return null;
    }
}
