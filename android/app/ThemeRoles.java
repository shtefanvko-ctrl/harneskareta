package org.microcore.genesis.lab;

/** Separates foreground and fill roles; preserves explicit on-accent white text. */
final class ThemeRoles {
    private ThemeRoles(){}
    private static final int[] GOOD_BY_THEME=statusColors(153,.66,HomePalette.GOOD);
    private static final int[] WARNING_BY_THEME=statusColors(28,.85,HomePalette.WARNING);
    private static int[] statusColors(double hue,double saturation,int brand){
        int[] result=new int[ThemePalette.Theme.values().length];
        for(ThemePalette.Theme t:ThemePalette.Theme.values()){
            ThemePalette p=ThemePalette.select(t);
            result[t.ordinal()]=t==ThemePalette.Theme.BRAND?brand:ThemePalette.accent(hue,saturation,p.dark,p.background,p.paper,p.tint);
        }
        return result;
    }
    static int background(ThemePalette.Theme theme,int original){
        ThemePalette p=ThemePalette.select(theme);
        if(theme==null||theme==ThemePalette.Theme.BRAND)return original;
        if(original==HomePalette.BACK)return p.background;
        if(original==HomePalette.PAPER)return p.paper;
        if(original==HomePalette.SOFT||original==HomePalette.TINT)return p.tint;
        if(original==HomePalette.ACCENT)return p.accentFill;
        if(original==HomePalette.BORDER)return p.border;
        return original;
    }
    static int foreground(ThemePalette.Theme theme,int original){
        ThemePalette p=ThemePalette.select(theme);
        if(theme==null||theme==ThemePalette.Theme.BRAND)return original;
        if(original==HomePalette.INK)return p.ink;
        if(original==HomePalette.MUTED)return p.muted;
        if(original==HomePalette.ACCENT||original==HomePalette.BRAND)return p.accentText;
        if(original==HomePalette.GRAPHITE)return p.icon;
        if(original==HomePalette.GOOD)return GOOD_BY_THEME[theme.ordinal()];
        if(original==HomePalette.WARNING)return WARNING_BY_THEME[theme.ordinal()];
        // White foreground can mean an explicit on-accent button label, NEVER map to paper.
        return original;
    }
}
