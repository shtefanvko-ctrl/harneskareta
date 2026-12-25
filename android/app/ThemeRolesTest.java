package org.microcore.genesis.lab;
final class ThemeRolesTest {
 public static void main(String[] args){
  int[] bg={HomePalette.BACK,HomePalette.PAPER,HomePalette.TINT};
  int[] fg={HomePalette.INK,HomePalette.MUTED,HomePalette.ACCENT,HomePalette.GRAPHITE,HomePalette.GOOD,HomePalette.WARNING};
  for(ThemePalette.Theme t:ThemePalette.Theme.values()){
   for(int b:bg)for(int c:fg){
    double contrast=HomePalette.contrast(ThemeRoles.foreground(t,c),ThemeRoles.background(t,b));
    if(contrast<4.5)throw new AssertionError(t+" "+Integer.toHexString(c)+" "+Integer.toHexString(b)+" "+contrast);
   }
   int white=0xffffffff;
   if(ThemeRoles.foreground(t,white)!=white)throw new AssertionError("white on accent must remain white");
   if(HomePalette.contrast(white,ThemeRoles.background(t,HomePalette.ACCENT))<4.5)throw new AssertionError("accent button contrast");
  }
  if(ThemeRoles.background(ThemePalette.Theme.GRAPHITE,HomePalette.PAPER)==0xffffffff)throw new AssertionError("paper dark");
  if(ThemeRoles.foreground(ThemePalette.Theme.GRAPHITE,HomePalette.PAPER)!=0xffffffff)throw new AssertionError("white text preserved");
  System.out.println("All five theme role contrasts passed; white foreground independent of paper fill");
 }
}
