package org.microcore.genesis.lab;

/** Pure persistence decision. Re-selecting the current theme is a no-op. */
final class ThemeSelection {
    final ThemePalette.Theme active;
    private ThemeSelection(ThemePalette.Theme active){this.active=active;}
    static ThemeSelection restore(String stored){return new ThemeSelection(ThemePalette.Theme.parse(stored));}
    ThemeSelection choose(ThemePalette.Theme next){
        if(next==null||next==active)return this;
        return new ThemeSelection(next);
    }
    String stored(){return active.name();}
}
