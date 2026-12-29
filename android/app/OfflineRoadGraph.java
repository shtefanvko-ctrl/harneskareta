package org.microcore.genesis.lab;

import java.io.*;
import java.security.MessageDigest;
import java.util.*;
import java.util.zip.GZIPInputStream;

/** Read-only bounded offline OSM motorcar pilot. Not real-time navigation. */
final class OfflineRoadGraph {
    static final int NODE_COUNT=54687,EDGE_COUNT=118163,RESTRICTION_COUNT=45;
    static final String SHA256="d2b9aaf99064c4d9f74b45f3112e2a710e705f6e0d331478371237db572ebc69";
    static final double SOUTH=49.84,NORTH=50.09,WEST=82.38,EAST=82.78;
    static final double SNAP_MAX_M=150;
    final long[] nodeId,way;
    final double[] latitude,longitude,distance,time;
    final int[] from,to,offset;
    private final Map<Integer,List<Turn>> turns;
    static final int NO_LEFT=1,NO_RIGHT=2,NO_U=3,ONLY_RIGHT=4,ONLY_STRAIGHT=5;
    static final class Turn {
        final long in,out;final int kind;
        Turn(long in,long out,int kind){this.in=in;this.out=out;this.kind=kind;}
    }
    private OfflineRoadGraph(long[] ids,double[] lat,double[] lon,int[] from,int[] to,long[] way,double[] distance,double[] time,Map<Integer,List<Turn>> turns)throws IOException {
        this.nodeId=ids;latitude=lat;longitude=lon;this.from=from;this.to=to;this.way=way;this.distance=distance;this.time=time;
        this.turns=turns;
        offset=new int[ids.length+1];int cursor=0;
        for(int i=0;i<ids.length;i++){offset[i]=cursor;while(cursor<from.length&&from[cursor]==i)cursor++;}
        offset[ids.length]=cursor;if(cursor!=from.length)throw new IOException("edge order");
    }
    static boolean inBounds(double lat,double lon){
        return Double.isFinite(lat)&&Double.isFinite(lon)&&lat>=SOUTH&&lat<=NORTH&&lon>=WEST&&lon<=EAST;
    }
    static double meters(double lat,double lon,double lat2,double lon2){
        double a=Math.sin(Math.toRadians((lat2-lat)/2)),b=Math.sin(Math.toRadians((lon2-lon)/2));
        return 12742000*Math.asin(Math.min(1,Math.sqrt(a*a+Math.cos(Math.toRadians(lat))*Math.cos(Math.toRadians(lat2))*b*b)));
    }
    private static void require(boolean valid,String problem)throws IOException{if(!valid)throw new IOException(problem);}
    private static String hex(byte[] bytes){StringBuilder out=new StringBuilder();for(byte b:bytes)out.append(String.format(Locale.ROOT,"%02x",b&255));return out.toString();}
    static OfflineRoadGraph read(InputStream source)throws IOException{
        ByteArrayOutputStream bytes=new ByteArrayOutputStream();byte[] chunk=new byte[65536];int n;
        while((n=source.read(chunk))!=-1){require(n>0&&bytes.size()+n<=3_000_000,"compressed graph limit");bytes.write(chunk,0,n);}
        byte[] packed=bytes.toByteArray();
        try{require(SHA256.equals(hex(MessageDigest.getInstance("SHA-256").digest(packed))),"graph digest");}
        catch(java.security.NoSuchAlgorithmException e){throw new IOException("SHA unavailable",e);}
        return decode(new GZIPInputStream(new ByteArrayInputStream(packed)));
    }
    private static OfflineRoadGraph decode(InputStream source)throws IOException{
        try(DataInputStream d=new DataInputStream(new BufferedInputStream(source))){
            require(d.readLong()==0x4b41524554413031L,"graph version");
            int nodes=d.readInt(),edges=d.readInt(),restrictions=d.readInt();
            require(nodes==NODE_COUNT&&edges==EDGE_COUNT&&restrictions==RESTRICTION_COUNT,"graph counts");
            long[] ids=new long[nodes];double[] lat=new double[nodes],lon=new double[nodes];
            for(int i=0;i<nodes;i++){ids[i]=d.readLong();lat[i]=d.readDouble();lon[i]=d.readDouble();require(ids[i]>0&&(i==0||ids[i]>ids[i-1])&&inBounds(lat[i],lon[i]),"node coordinate/order");}
            int[] from=new int[edges],to=new int[edges];long[] way=new long[edges];double[] length=new double[edges],time=new double[edges];
            for(int i=0;i<edges;i++){
                int a=d.readInt(),b=d.readInt();long w=d.readLong();double l=d.readDouble(),t=d.readDouble();
                require(a>=0&&a<nodes&&b>=0&&b<nodes&&a!=b&&w>0,"edge endpoint");
                require(i==0||a>from[i-1]||a==from[i-1]&&(b>to[i-1]||b==to[i-1]&&w>way[i-1]),"edge order/duplicate");
                require(Double.isFinite(l)&&Double.isFinite(t)&&l>0&&t>0&&Math.abs(l-meters(lat[a],lon[a],lat[b],lon[b]))<.001&&t>=l/25-1e-6,"edge weight");
                from[i]=a;to[i]=b;way[i]=w;length[i]=l;time[i]=t;
            }
            Map<Integer,List<Turn>> turns=new HashMap<>();
            for(int i=0;i<restrictions;i++){
                int at=d.readInt();long in=d.readLong(),out=d.readLong();int kind=d.readUnsignedByte();
                require(at>=0&&at<nodes&&in>0&&out>0&&kind>=NO_LEFT&&kind<=ONLY_STRAIGHT,"turn record");
                turns.computeIfAbsent(at,k->new ArrayList<>()).add(new Turn(in,out,kind));
            }
            require(d.read()==-1,"graph trailing bytes");
            return new OfflineRoadGraph(ids,lat,lon,from,to,way,length,time,turns);
        }
    }
    static OfflineRoadGraph fixture(long[] ids,double[] lat,double[] lon,int[] from,int[]to,long[]way,double[] length,double[]time,Map<Integer,List<Turn>>turns)throws IOException{
        return new OfflineRoadGraph(ids,lat,lon,from,to,way,length,time,turns);
    }
    static boolean permitted(List<Turn> turns,int previous,int next,long inWay,long outWay){
        if(turns==null||inWay==0)return true;
        boolean only=false,match=false;
        for(Turn t:turns)if(t.in==inWay&&t.kind>=ONLY_RIGHT){
            only=true;if(t.out==outWay&&!(t.kind==ONLY_STRAIGHT&&next==previous))match=true;
        }
        if(only&&!match)return false;
        for(Turn t:turns)if(t.in==inWay&&t.out==outWay&&t.kind<=NO_U){
            if(t.kind==NO_U&&inWay==outWay&&next!=previous)continue;
            return false;
        }
        return true;
    }
    int near(double lat,double lon){
        if(!inBounds(lat,lon))return -1;
        int best=-1;double limit=SNAP_MAX_M;
        for(int i=0;i<nodeId.length;i++){
            double x=meters(lat,lon,latitude[i],longitude[i]);
            if(x<=limit){limit=x;best=i;}
        }
        return best;
    }
    static final class Route {
        final int[] nodes,edges;
        final double distanceM,estimatedSeconds;
        Route(int[] nodes,int[] edges,double distanceM,double estimatedSeconds){this.nodes=nodes;this.edges=edges;this.distanceM=distanceM;this.estimatedSeconds=estimatedSeconds;}
    }
    private static final class Candidate implements Comparable<Candidate> {
        final int state;final double cost,rank;
        Candidate(int state,double cost,double rank){this.state=state;this.cost=cost;this.rank=rank;}
        public int compareTo(Candidate other){int cmp=Double.compare(rank,other.rank);if(cmp==0)cmp=Double.compare(cost,other.cost);return cmp!=0?cmp:Integer.compare(state,other.state);}
    }
    Route routeCoordinates(double lat,double lon,double lat2,double lon2){return route(near(lat,lon),near(lat2,lon2));}
    Route route(int start,int goal){
        if(start<0||goal<0||start>=nodeId.length||goal>=nodeId.length)return null;
        if(start==goal)return new Route(new int[]{start},new int[0],0,0);
        int initial=from.length;
        double[] best=new double[initial+1];Arrays.fill(best,Double.POSITIVE_INFINITY);
        int[] parent=new int[initial+1];Arrays.fill(parent,-1);
        PriorityQueue<Candidate> queue=new PriorityQueue<>();best[initial]=0;queue.add(new Candidate(initial,0,0));
        int count=0;
        while(!queue.isEmpty()&&count<200000&&queue.size()<400000){
            if(Thread.currentThread().isInterrupted())return null;
            Candidate c=queue.remove();if(c.cost!=best[c.state])continue;
            count++;int here=c.state==initial?start:to[c.state];
            if(here==goal){
                int steps=0;double length=0;for(int s=c.state;s!=initial;s=parent[s]){if(s<0||steps++>=initial)return null;length+=distance[s];}
                int[] path=new int[steps+1],used=new int[steps];int s=c.state;
                for(int i=steps-1;i>=0;i--){used[i]=s;path[i+1]=to[s];s=parent[s];}path[0]=start;
                return new Route(path,used,length,c.cost);
            }
            int prev=c.state==initial?-1:from[c.state];long in=c.state==initial?0:way[c.state];
            for(int edge=offset[here];edge<offset[here+1];edge++){
                if(!permitted(turns.get(here),prev,to[edge],in,way[edge]))continue;
                double score=c.cost+time[edge];
                if(score>=best[edge])continue;
                best[edge]=score;parent[edge]=c.state;
                double heuristic=meters(latitude[to[edge]],longitude[to[edge]],latitude[goal],longitude[goal])/25;
                queue.add(new Candidate(edge,score,score+heuristic));
            }
        }
        return null;
    }
}
