package org.microcore.genesis.lab;
final class HomePalette {
 static final int BACK=0xfff5f5f3,PAPER=0xffffffff,INK=0xff383838,MUTED=0xff666666,BORDER=0xffe4e4e1,ACCENT=0xffb44203,BRAND=0xfffc6606,GRAPHITE=0xff474747,SOFT=0xffeeeeed,TINT=0xfffff1e7,GOOD=0xff10634c,WARNING=0xff8b410b;
 static int icon(int requested){return requested==BRAND?GRAPHITE:requested;}
 static double channel(int value){double x=value/255.0;return x<=0.04045?x/12.92:Math.pow((x+0.055)/1.055,2.4);}
 static double luminance(int c){return .2126*channel((c>>>16)&255)+.7152*channel((c>>>8)&255)+.0722*channel(c&255);}
 static double contrast(int a,int b){double x=luminance(a),y=luminance(b);return (Math.max(x,y)+.05)/(Math.min(x,y)+.05);}
}
