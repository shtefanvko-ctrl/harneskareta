package org.microcore.genesis.lab;

/** One dialog-local draft, never a preference or account record. */
final class ThemeChoiceDraft {
    private final ThemePalette.Theme baseline;
    private ThemePalette.Theme selected;
    private boolean applying,closed;
    ThemeChoiceDraft(ThemePalette.Theme saved){
        baseline=saved==null?ThemePalette.Theme.BRAND:saved;
        selected=baseline;
    }
    ThemePalette.Theme selected(){return selected;}
    boolean choose(ThemePalette.Theme next){
        if(closed||applying||next==null||next==selected)return false;
        selected=next;return true;
    }
    ThemePalette.Theme beginApply(){
        if(closed||applying)return null;
        applying=true;return selected;
    }
    boolean complete(boolean saved){
        if(closed||!applying)return false;
        applying=false;if(saved)closed=true;return saved;
    }
    void dismiss(){applying=false;closed=true;selected=baseline;}
    static int swatch(ThemePalette p){return p.dark?p.accentText:p.accentFill;}
}
