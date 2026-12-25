package org.microcore.genesis.lab;
/** Pure visual tokens. Golden angle proposes a hue; contrast is an independent hard gate. */
final class ThemePalette {
 enum Theme { BRAND, CERAMIC, GRAPHITE, HARMONY_1, HARMONY_2;
  static Theme parse(String value){try{return valueOf(value);}catch(RuntimeException bad){return BRAND;}}
 }
 static final double GOLDEN_ANGLE=360.0*(1.0-(Math.sqrt(5.0)-1.0)/2.0);
 final int background,paper,ink,muted,border,tint,accentText,accentFill,icon,highlight,shadow;
 final boolean dark;
 private ThemePalette(boolean dark,int background,int paper,int ink,int muted,int border,int tint,int accentText,int accentFill,int icon,int highlight,int shadow){
  this.dark=dark;this.background=background;this.paper=paper;this.ink=ink;this.muted=muted;this.border=border;this.tint=tint;this.accentText=accentText;this.accentFill=accentFill;this.icon=icon;this.highlight=highlight;this.shadow=shadow;
  if(!valid())throw new IllegalArgumentException("palette contrast");
 }
 private static final ThemePalette[] CACHE=buildCache();
 private static ThemePalette[] buildCache(){
  Theme[] values=Theme.values();ThemePalette[] palettes=new ThemePalette[values.length];
  for(Theme t:values)palettes[t.ordinal()]=create(t);return palettes;
 }
 static ThemePalette select(Theme t){return CACHE[(t==null?Theme.BRAND:t).ordinal()];}
 private static ThemePalette create(Theme t){
  if(t==Theme.BRAND)return new ThemePalette(false,HomePalette.BACK,HomePalette.PAPER,HomePalette.INK,HomePalette.MUTED,HomePalette.BORDER,HomePalette.TINT,HomePalette.ACCENT,HomePalette.ACCENT,HomePalette.GRAPHITE,0xffffffff,0xffc5cdd6);
  boolean dark=t==Theme.GRAPHITE;
  int bg=dark?0xff282c31:t==Theme.BRAND?HomePalette.BACK:0xffe9edf1;
  int paper=dark?0xff353b42:t==Theme.BRAND?HomePalette.PAPER:0xfff6f8fa;
  int ink=dark?0xfff3f5f7:0xff30343a,muted=dark?0xffbcc5ce:0xff57616c;
  int border=dark?0xff5d646f:0xffd1d6dc;
  double hue=24.0+(t==Theme.HARMONY_1?GOLDEN_ANGLE:t==Theme.HARMONY_2?2*GOLDEN_ANGLE:0);hue%=360;
  int tint=dark?0xff3b4048:hsl(hue,.70,.94);
  int text=dark?accent(hue,.76,true,bg,paper,tint):accent(hue,.80,false,bg,paper,tint);
  int fill=accent(hue,.80,false,0xffffffff);
  int icon=dark?0xfff0f3f6:0xff464c52;
  return new ThemePalette(dark,bg,paper,ink,muted,border,tint,text,fill,icon,dark?0xff515861:0xffffffff,dark?0xff1d2025:0xffc5cdd6);
 }
 static int accent(double hue,double sat,boolean light,int... backgrounds){
  // Search the lightness edge inward; prefer clear accent colors rather than marginal contrast.
  for(int i=0;i<=72;i++){double l=light?.58+i*.005:.50-i*.005;l=Math.max(.08,Math.min(.96,l));int c=hsl(hue,sat,l);boolean ok=true;for(int b:backgrounds)if(HomePalette.contrast(c,b)<4.5)ok=false;if(ok)return c;}
  return light?0xffffffff:0xff000000;
 }
 static int hsl(double h,double s,double l){double c=(1-Math.abs(2*l-1))*s,x=c*(1-Math.abs((h/60)%2-1)),m=l-c/2;double r=0,g=0,b=0;if(h<60){r=c;g=x;}else if(h<120){r=x;g=c;}else if(h<180){g=c;b=x;}else if(h<240){g=x;b=c;}else if(h<300){r=x;b=c;}else{r=c;b=x;}return 0xff000000|((int)Math.round((r+m)*255)<<16)|((int)Math.round((g+m)*255)<<8)|(int)Math.round((b+m)*255);}
 boolean valid(){for(int bg:new int[]{background,paper,tint}){if(HomePalette.contrast(ink,bg)<4.5||HomePalette.contrast(muted,bg)<4.5||HomePalette.contrast(accentText,bg)<4.5||HomePalette.contrast(icon,bg)<3)return false;}return HomePalette.contrast(0xffffffff,accentFill)>=4.5;}
}
