package org.microcore.genesis.lab;
final class HomePaletteTest {
 static void check(int foreground,int bg,double min){if(HomePalette.contrast(foreground,bg)<min)throw new AssertionError("contrast "+HomePalette.contrast(foreground,bg));}
 public static void main(String[] a){
  for(int bg:new int[]{HomePalette.PAPER,HomePalette.BACK,HomePalette.TINT,HomePalette.SOFT}){
   check(HomePalette.INK,bg,4.5);check(HomePalette.MUTED,bg,4.5);check(HomePalette.ACCENT,bg,4.5);check(HomePalette.icon(HomePalette.BRAND),bg,3);
  }
  check(HomePalette.PAPER,HomePalette.ACCENT,4.5);check(HomePalette.PAPER,HomePalette.GRAPHITE,4.5);
  if(HomePalette.BRAND!=0xfffc6606||HomePalette.icon(HomePalette.BRAND)!=HomePalette.GRAPHITE)throw new AssertionError("brand decorative, icons accessible");
  System.out.println("HomePaletteTest passed");
 }
}
