package org.microcore.genesis.lab;
final class FlatContentTokensTest {
 static void check(boolean v){if(!v)throw new AssertionError("owner button token");}
 public static void main(String[] args){
  int count=0;
  for(ThemePalette.Theme t:ThemePalette.Theme.values()){
   ThemePalette p=ThemePalette.select(t);
   for(boolean badge:new boolean[]{false,true}){
    int[] v=FlatContentTokens.surface(p,badge);int base=badge?p.tint:p.paper;
    check(v.length==2&&v[1]==base);
    for(int c:v)for(int text:new int[]{p.ink,p.muted,p.accentText}){check(HomePalette.contrast(c,text)>=4.5);count++;}
    for(int shift:new int[]{0,8,16})check(Math.abs(((v[0]>>>shift)&255)-((base>>>shift)&255))<=7);
   }
  }
  for(int r=0;r<=56;r++){check(FlatContentTokens.radius(r)==Math.min(14,r));count++;}
  check(FlatContentTokens.OUTER_HORIZONTAL_DP==0&&FlatContentTokens.INNER_DP==12);
  System.out.println("FlatContentTokensTest PASS "+count+" checks; no elevation or exaggerated gradient");
 }
}
