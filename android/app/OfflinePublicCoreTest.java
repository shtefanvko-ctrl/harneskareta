package org.microcore.genesis.lab;
import java.io.*;
import java.util.*;
/** Public CI fixture only: no owner artwork, location, bookings or private data. */
final class OfflinePublicCoreTest {
 static void need(boolean v,String s){if(!v)throw new AssertionError(s);}
 static OfflineRoadGraph fixture()throws IOException{
  long[] ids={1,2,3,4};double[] lat={49.96,49.96,49.961,49.961},lon={82.61,82.611,82.611,82.61};
  int[] from={0,0,1,1,2,2,3,3},to={1,3,0,2,1,3,0,2};long[] way={1,4,1,2,2,3,4,3};
  double[] distance=new double[8],time=new double[8];for(int i=0;i<8;i++){distance[i]=OfflineRoadGraph.meters(lat[from[i]],lon[from[i]],lat[to[i]],lon[to[i]]);time[i]=distance[i]/10;}
  return OfflineRoadGraph.fixture(ids,lat,lon,from,to,way,distance,time,Collections.emptyMap());
 }
 public static void main(String[] args)throws Exception{
  OfflineRoadGraph g=fixture();need(g.route(0,2)!=null&&g.route(0,2).nodes.length==3,"route");need(g.route(-1,0)==null,"invalid");
  OfflineRoadRenderIndex i=OfflineRoadRenderIndex.build(g);need(i.segmentCount()==4&&g.from.length==8,"inverse edges dedup render only");
  OfflineRoadRenderIndex.Query q=i.new Query();Random rand=new Random(173);int cases=0;
  for(int n=0;n<1024;n++){
   double x=OfflineRoadRenderIndex.worldX(82.609+rand.nextDouble()*.003),y=OfflineRoadRenderIndex.worldY(49.959+rand.nextDouble()*.003);
   double r=x+200*rand.nextDouble(),b=y+200*rand.nextDouble();q.collect(x,y,r,b);int want=0;
   for(int k=0;k<i.segments.length;k+=4){float[] f=i.segments;if(Math.max(f[k],f[k+2])>=x&&Math.min(f[k],f[k+2])<=r&&Math.max(f[k+1],f[k+3])>=y&&Math.min(f[k+1],f[k+3])<=b)want+=4;}
   need(q.count()==want,"culling parity");cases++;
  }
  OfflineViewport v=new OfflineViewport(360,640);need(v.focus(49.96,82.61,16),"focus");OfflineViewport.Point pt=v.screen(49.96,82.61);OfflineViewport.Point geo=v.coordinates(pt.x,pt.y);need(geo!=null&&Math.abs(geo.x-49.96)<1e-7&&Math.abs(geo.y-82.61)<1e-7,"projection");
  try{OfflineRoadGraph.read(new ByteArrayInputStream(new byte[]{1,2,3}));throw new AssertionError("untrusted graph");}catch(IOException expected){}
  try{OfflineMapStaticData.get(path->{throw new IOException("no owner payload");});throw new AssertionError("unavailable graph");}catch(IOException expected){}
  need(g.route(0,2)!=null,"fixture still usable");
  System.out.println("PASS public offline core synthetic "+cases+" geometry queries; directional routes preserved; foreign/missing graph refused; no owner assets");
 }
}
