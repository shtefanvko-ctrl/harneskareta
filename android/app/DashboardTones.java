package org.microcore.genesis.lab;
/** Material roles for the dashboard: subtle surface depth, one light source. */
final class DashboardTones {
    final int top,bottom,edge,glint,iconTop,iconBottom,iconEdge,iconGlint;
    private DashboardTones(ThemePalette p){
        top=checked(p,p.paper,p.highlight,p.dark?.28:.65,false);
        bottom=checked(p,p.paper,p.dark?0xff171b20:0xffcfd5db,p.dark?.24:.28,false);
        edge=mix(p.border,p.shadow,.28);
        glint=mix(p.highlight,p.paper,.04);
        iconTop=checked(p,p.tint,p.highlight,.25,true);
        iconBottom=checked(p,p.tint,p.dark?0xff171b20:0xffd4d9de,.22,true);
        iconEdge=mix(p.border,p.shadow,.20);
        iconGlint=mix(p.highlight,p.tint,.12);
    }
    private static int checked(ThemePalette p,int base,int target,double amount,boolean badge){
        // Preserve readability even when a golden-angle accent sits near its contrast floor.
        for(int i=0;i<=20;i++){
            int c=mix(base,target,amount*(20-i)/20.0);
            if(HomePalette.contrast(p.accentText,c)<4.5)continue;
            if(!badge&&(HomePalette.contrast(p.ink,c)<4.5||HomePalette.contrast(p.muted,c)<4.5))continue;
            return c;
        }
        return base;
    }
    static DashboardTones of(ThemePalette p){return new DashboardTones(p);}
    static int mix(int a,int b,double t){
        if(t<0||t>1)throw new IllegalArgumentException("material mix");
        int c=0xff000000;
        for(int shift:new int[]{0,8,16})c|=((int)Math.round(((a>>>shift)&255)*(1-t)+((b>>>shift)&255)*t))<<shift;
        return c;
    }
}
