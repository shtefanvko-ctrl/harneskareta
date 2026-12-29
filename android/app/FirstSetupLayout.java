package org.microcore.genesis.lab;
/** Role cards must never match an as-yet unmeasured wrap-content row. */
final class FirstSetupLayout {
 static final int ROLE_CARD_HEIGHT=-2; // Android WRAP_CONTENT
 static final int ROLE_MIN_HEIGHT=154;
 static int columns(float width,float scale){return !Float.isFinite(width)||!Float.isFinite(scale)||width<340||scale>1.4f||scale<=0?1:2;}
 static int swatch(ThemePalette p){return p.dark?p.accentText:p.accentFill;}
 static int primary(ThemePalette p){return p.dark?p.accentText:p.accentFill;}
 static int primaryText(ThemePalette p){return HomePalette.contrast(primary(p),0xff191c20)>=4.5?0xff191c20:0xffffffff;}
 private FirstSetupLayout(){}
}
