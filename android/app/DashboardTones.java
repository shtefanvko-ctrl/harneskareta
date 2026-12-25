package org.microcore.genesis.lab;
/** Material roles for the dashboard: subtle surface depth, one light source. */
final class DashboardTones {
    final int top,bottom,edge,glint,iconTop,iconBottom,iconEdge,iconGlint;
    private DashboardTones(ThemePalette p){
        top=mix(p.paper,p.highlight,p.dark?.15:.38);
        bottom=mix(p.paper,p.background,.28);
        edge=mix(p.border,p.paper,.28);
        glint=mix(p.highlight,p.paper,.12);
        iconTop=mix(p.tint,p.paper,.18);
        iconBottom=mix(p.tint,p.background,.25);
        iconEdge=mix(p.border,p.tint,.42);
        iconGlint=mix(p.highlight,p.tint,.35);
    }
    static DashboardTones of(ThemePalette p){return new DashboardTones(p);}
    static int mix(int a,int b,double t){
        if(t<0||t>1)throw new IllegalArgumentException("material mix");
        int c=0xff000000;
        for(int shift:new int[]{0,8,16})c|=((int)Math.round(((a>>>shift)&255)*(1-t)+((b>>>shift)&255)*t))<<shift;
        return c;
    }
}
