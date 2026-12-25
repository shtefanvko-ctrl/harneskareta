package org.microcore.genesis.lab;
final class ThemePaletteTest {
 public static void main(String[] args){
  if(Math.abs(ThemePalette.GOLDEN_ANGLE-137.507764)<.0001==false)throw new AssertionError("golden angle");
  for(ThemePalette.Theme theme:ThemePalette.Theme.values()){ThemePalette p=ThemePalette.select(theme);if(!p.valid()||p!=ThemePalette.select(theme))throw new AssertionError(theme);System.out.printf("%s text=%08x fill=%08x minimum=%.2f%n",theme,p.accentText,p.accentFill,Math.min(HomePalette.contrast(p.accentText,p.background),HomePalette.contrast(p.accentText,p.paper)));}
  if(ThemePalette.Theme.parse("bad")!=ThemePalette.Theme.BRAND||ThemePalette.Theme.parse(null)!=ThemePalette.Theme.BRAND)throw new AssertionError("preference fallback");
  if(ThemePalette.select(ThemePalette.Theme.HARMONY_1).accentText==ThemePalette.select(ThemePalette.Theme.HARMONY_2).accentText)throw new AssertionError("distinct hues");
 }
}
