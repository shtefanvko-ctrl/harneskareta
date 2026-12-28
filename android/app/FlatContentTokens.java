package org.microcore.genesis.lab;
/** Recovered from the owner's Offline Places Preview DEX. No artificial rim or elevation. */
final class FlatContentTokens {
    static final int INNER_DP=12,OUTER_HORIZONTAL_DP=0,PANEL_RADIUS_DP=14;
    private FlatContentTokens(){}
    static int[] surface(ThemePalette p,boolean badge){
        int base=badge?p.tint:p.paper;
        int top=DashboardTones.mix(base,p.highlight,.025);
        if(HomePalette.contrast(p.ink,top)<4.5||HomePalette.contrast(p.muted,top)<4.5||HomePalette.contrast(p.accentText,top)<4.5)top=base;
        return new int[]{top,base};
    }
    static int radius(int requested){return Math.min(requested,PANEL_RADIUS_DP);}
}
