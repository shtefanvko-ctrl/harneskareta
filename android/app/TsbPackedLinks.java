package org.microcore.genesis.lab;
import java.util.*;
/** Lossless unsigned varints: bulletin delta then component ID, grouped per vehicle. */
final class TsbPackedLinks {
    static final class Entry{final int bulletin;final List<Integer> components;Entry(int b,List<Integer> c){bulletin=b;components=Collections.unmodifiableList(new ArrayList<>(c));}}
    private static int read(byte[] b,int[] at){long v=0;for(int shift=0;shift<=28;shift+=7){if(at[0]>=b.length)throw new IllegalArgumentException("truncated link");int n=b[at[0]++]&255;v|=(long)(n&127)<<shift;if((n&128)==0){if(v>Integer.MAX_VALUE)throw new IllegalArgumentException("overflow");return (int)v;}}throw new IllegalArgumentException("varint overflow");}
    static List<Entry> decode(byte[] data,int associations,int bulletins){
        if(data==null||associations<0||associations>20000||bulletins<0||bulletins>associations||data.length>200000)throw new IllegalArgumentException("reference limits");
        ArrayList<Entry> out=new ArrayList<>();ArrayList<Integer> components=new ArrayList<>();int prev=0,count=0,lastComponent=0;int[] pos={0};
        while(pos[0]<data.length){
            int delta=read(data,pos),comp=read(data,pos);
            if(delta>Integer.MAX_VALUE-prev||comp<=0||(++count)>associations)throw new IllegalArgumentException("invalid link");
            if(delta>0){if(prev>0)out.add(new Entry(prev,components));prev+=delta;components.clear();lastComponent=0;}
            if(prev<=0||comp<=lastComponent)throw new IllegalArgumentException("link order");
            components.add(comp);lastComponent=comp;
        }
        if(prev>0)out.add(new Entry(prev,components));
        if(count!=associations||out.size()!=bulletins)throw new IllegalArgumentException("link count");
        Collections.reverse(out);return out;
    }
}
