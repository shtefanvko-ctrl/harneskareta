package org.microcore.genesis.lab;
final class DashboardTonesTest {
    public static void main(String[] args){
        for(ThemePalette.Theme theme:ThemePalette.Theme.values()){
            ThemePalette p=ThemePalette.select(theme);
            DashboardTones m=DashboardTones.of(p);
            for(int fill:new int[]{m.top,m.bottom})
                if(HomePalette.contrast(p.ink,fill)<4.5||HomePalette.contrast(p.muted,fill)<4.5||HomePalette.contrast(ThemeRoles.foreground(theme,HomePalette.WARNING),fill)<4.5||HomePalette.contrast(p.accentText,fill)<4.5)throw new AssertionError("card text "+theme);
            for(int fill:new int[]{m.iconTop,m.iconBottom})
                if(HomePalette.contrast(p.accentText,fill)<4.5)throw new AssertionError("badge text and icon "+theme);
            double face=HomePalette.luminance(m.top)-HomePalette.luminance(m.bottom);
            double rim=HomePalette.luminance(m.glint)-HomePalette.luminance(m.edge);
            if(face<(p.dark?.014:.08)||rim<(p.dark?.01:.20))
                throw new AssertionError("visible material separation "+theme+" "+face+" "+rim);
            if(DashboardTones.mix(p.paper,p.background,0)!=p.paper||DashboardTones.mix(p.paper,p.background,1)!=p.background)
                throw new AssertionError("mix endpoints");
        }
        System.out.println("Dashboard tones: five theme materials, contrast and interpolation PASS");
    }
}
