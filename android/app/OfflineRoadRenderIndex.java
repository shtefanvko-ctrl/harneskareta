package org.microcore.genesis.lab;

import java.util.Arrays;
import java.util.HashSet;

/** Visual-only geometry. The routing graph and its directional edges stay untouched. */
final class OfflineRoadRenderIndex {
    static final int GRID=64, MAX_LINKS=2_000_000;
    final float[] segments;
    private final int[] offsets,links;
    private final double cellW=OfflineViewport.WORLD_W/GRID,cellH=OfflineViewport.WORLD_H/GRID;
    private OfflineRoadRenderIndex(float[] segments,int[] offsets,int[] links){this.segments=segments;this.offsets=offsets;this.links=links;}
    static OfflineRoadRenderIndex build(OfflineRoadGraph graph){
        if(graph==null)throw new IllegalArgumentException("graph");
        HashSet<Long> seen=new HashSet<>();
        float[] all=new float[graph.from.length*4];int count=0;
        for(int i=0;i<graph.from.length;i++){
            int a=graph.from[i],b=graph.to[i],lo=Math.min(a,b),hi=Math.max(a,b);
            long pair=((long)lo<<32)|(hi&0xffffffffL);
            if(!seen.add(pair))continue; // reverse-direction/duplicate geometry only
            int k=count++*4;all[k]=worldX(graph.longitude[lo]);all[k+1]=worldY(graph.latitude[lo]);all[k+2]=worldX(graph.longitude[hi]);all[k+3]=worldY(graph.latitude[hi]);
        }
        float[] lines=Arrays.copyOf(all,count*4);
        int[] counts=new int[GRID*GRID];long total=0;
        double cw=OfflineViewport.WORLD_W/GRID,ch=OfflineViewport.WORLD_H/GRID;
        for(int i=0;i<count;i++){
            int k=i*4,l=cell(Math.min(lines[k],lines[k+2]),cw),r=cell(Math.max(lines[k],lines[k+2]),cw),t=cell(Math.min(lines[k+1],lines[k+3]),ch),b=cell(Math.max(lines[k+1],lines[k+3]),ch);
            total+=(long)(r-l+1)*(b-t+1);
            if(total>MAX_LINKS)return new OfflineRoadRenderIndex(lines,null,null); // bounded linear cull fallback
            for(int y=t;y<=b;y++)for(int x=l;x<=r;x++)counts[y*GRID+x]++;
        }
        int[] offsets=new int[counts.length+1];for(int i=0;i<counts.length;i++)offsets[i+1]=offsets[i]+counts[i];
        int[] links=new int[offsets[counts.length]],cursor=offsets.clone();
        for(int i=0;i<count;i++){int k=i*4,l=cell(Math.min(lines[k],lines[k+2]),cw),r=cell(Math.max(lines[k],lines[k+2]),cw),t=cell(Math.min(lines[k+1],lines[k+3]),ch),b=cell(Math.max(lines[k+1],lines[k+3]),ch);
            for(int y=t;y<=b;y++)for(int x=l;x<=r;x++)links[cursor[y*GRID+x]++]=i;}
        return new OfflineRoadRenderIndex(lines,offsets,links);
    }
    static float worldX(double lon){return (float)((lon-OfflineRoadGraph.WEST)*OfflineViewport.LON_M);}
    static float worldY(double lat){return (float)((OfflineRoadGraph.NORTH-lat)*OfflineViewport.LAT_M);}
    private static int cell(double x,double step){return Math.max(0,Math.min(GRID-1,(int)Math.floor(x/step)));}
    int segmentCount(){return segments.length/4;}
    /** One reusable UI-thread query, no per-segment allocations and no shared mutable routing state. */
    final class Query {
        private final float[] buffer=new float[segments.length];
        private final int[] stamps=new int[segmentCount()];
        private int epoch, count,examined;
        private float[] output=buffer;
        private double lastL=Double.NaN,lastT,lastR,lastB;
        int count(){return count;}
        int examined(){return examined;}
        float[] lines(){return output;}
        private void consider(int i,double l,double t,double r,double b){
            if(stamps[i]==epoch)return;stamps[i]=epoch;examined++;int k=i*4;
            if(Math.max(segments[k],segments[k+2])<l||Math.min(segments[k],segments[k+2])>r||Math.max(segments[k+1],segments[k+3])<t||Math.min(segments[k+1],segments[k+3])>b)return;
            System.arraycopy(segments,k,buffer,count,4);count+=4;
        }
        void collect(double l,double t,double r,double b){
            if(l==lastL&&t==lastT&&r==lastR&&b==lastB)return;
            lastL=l;lastT=t;lastR=r;lastB=b;count=0;examined=0;output=buffer;
            if(!Double.isFinite(l)||!Double.isFinite(t)||!Double.isFinite(r)||!Double.isFinite(b)||l>r||t>b||r<0||b<0||l>OfflineViewport.WORLD_W||t>OfflineViewport.WORLD_H)return;
            if(l<=0&&t<=0&&r>=OfflineViewport.WORLD_W&&b>=OfflineViewport.WORLD_H){output=segments;count=segments.length;return;}
            if(++epoch==0){Arrays.fill(stamps,0);epoch=1;}
            if(links==null){for(int i=0;i<segmentCount();i++)consider(i,l,t,r,b);return;}
            int x0=cell(l,cellW),x1=cell(r,cellW),y0=cell(t,cellH),y1=cell(b,cellH);
            for(int y=y0;y<=y1;y++)for(int x=x0;x<=x1;x++){int c=y*GRID+x;for(int j=offsets[c];j<offsets[c+1];j++)consider(links[j],l,t,r,b);}
        }
    }
}
