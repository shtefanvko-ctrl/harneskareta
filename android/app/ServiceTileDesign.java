package org.microcore.genesis.lab;

import java.util.*;

/** Stable category identity determines the icon and canonical order, never displayed text. */
final class ServiceTileDesign {
    private static final String[] ORDER={"maintenance","diagnostics","wash","detailing","engine","fuel",
        "cooling_heating","climate","exhaust","transmission","suspension_steering","electrical","lighting",
        "multimedia_security","brakes","tires","alignment","body_welding","paint","glass"};
    static int rank(String id){for(int i=0;i<ORDER.length;i++)if(ORDER[i].equals(id))return i;return ORDER.length;}
    static int columns(int widthDp,float scale){
        // Leave 16dp outer margins + 4dp inner padding each side, 10dp gap,
        // and at least 140dp per tile at normal font size. Never squeeze type.
        return widthDp>=350 && scale<=1.25f ? 2 : 1;
    }
    // TalkBack must receive the price disclosure, not merely the card title.
    static String accessibleLabel(String title,String subtitle){
        return subtitle==null||subtitle.trim().isEmpty()?title:title+". "+subtitle;
    }
    static String icon(String id){
        if(id==null)return "tools";
        switch(id){
            case "maintenance":return "orders";
            case "diagnostics":return "activity";
            case "detailing":return "spark";
            case "electrical":case "multimedia_security":return "chip";
            case "engine":case "transmission":case "suspension_steering":case "exhaust":return "car";
            default:return "tools";
        }
    }
    static boolean specialIcon(String id){return Arrays.asList("wash","fuel","cooling_heating","climate","engine","transmission","suspension_steering","exhaust","electrical","brakes","tires","alignment","body_welding","paint","glass","lighting").contains(id);}
}
