package org.microcore.genesis.lab;
/** Bounded local observation only; never interpreted as an ECU code or sent automatically. */
final class HermesIntakeText {
    static final int MAX=1000;
    static String clean(String raw){
        if(raw==null)return "";
        StringBuilder b=new StringBuilder();
        for(int i=0;i<raw.length()&&b.length()<MAX;){
            int c=raw.codePointAt(i);i+=Character.charCount(c);
            if(c=='\n'||c=='\t'||(!Character.isISOControl(c)&&!(c>=0xd800&&c<=0xdfff)&&!(c>=0x202a&&c<=0x202e)&&!(c>=0x2066&&c<=0x2069))){if(b.length()+Character.charCount(c)>MAX)break;b.appendCodePoint(c);}
        }
        return b.toString().trim();
    }
    private HermesIntakeText(){}
}
