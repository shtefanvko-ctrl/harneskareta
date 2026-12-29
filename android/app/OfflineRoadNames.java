package org.microcore.genesis.lab;
import java.io.*;
import java.security.MessageDigest;
import java.util.*;
import org.json.*;
/** Derived, pinned ODbL names in the same graph's node coordinate system. */
final class OfflineRoadNames {
    static final int COUNT=2057,MAX_VISIBLE=24;
    static final String SHA="d9e0c3f15a4378af05661c99eecd1a6360c83927b06dc94bcf030ee00fc18ab7";
    static final class Name {final long way;final int node,rank;final String text;Name(long w,int n,int r,String t){way=w;node=n;rank=r;text=t;}}
    static List<Name> read(InputStream in,OfflineRoadGraph graph)throws Exception{
        ByteArrayOutputStream bytes=new ByteArrayOutputStream();byte[] chunk=new byte[8192];int n;
        while((n=in.read(chunk))!=-1){if(n<=0||bytes.size()+n>200000)throw new IOException("road name size");bytes.write(chunk,0,n);}
        byte[] raw=bytes.toByteArray();StringBuilder digest=new StringBuilder();for(byte b:MessageDigest.getInstance("SHA-256").digest(raw))digest.append(String.format(Locale.ROOT,"%02x",b&255));
        if(!SHA.equals(digest.toString()))throw new IOException("road name hash");
        JSONArray j=new JSONArray(new String(raw,java.nio.charset.StandardCharsets.UTF_8));if(j.length()!=COUNT)throw new IOException("road name count");
        List<Name> names=new ArrayList<>();Map<Long,Name> byWay=new HashMap<>();
        for(int i=0;i<j.length();i++){JSONObject x=j.getJSONObject(i);if(x.length()!=4)throw new IOException("road name fields");long way=x.getLong("way"),node=x.getLong("node");String text=x.getString("name");int rank=x.getInt("rank"),idx=Arrays.binarySearch(graph.nodeId,node);
            if(way<=0||idx<0||rank<0||rank>4||text.trim().isEmpty()||text.length()>96||text.codePoints().anyMatch(v->Character.isISOControl(v)||Character.getType(v)==Character.FORMAT))throw new IOException("road name record");
            Name name=new Name(way,idx,rank,text);if(byWay.put(way,name)!=null)throw new IOException("duplicate road way");names.add(name);
        }
        Set<Long> linked=new HashSet<>();
        for(int i=0;i<graph.way.length;i++){Name x=byWay.get(graph.way[i]);if(x!=null&&(graph.from[i]==x.node||graph.to[i]==x.node))linked.add(x.way);}
        if(linked.size()!=COUNT)throw new IOException("road label not bound to graph");
        names.sort(Comparator.comparingInt((Name x)->x.rank).thenComparingLong(x->x.way));
        return Collections.unmodifiableList(names);
    }
    interface Width {double measure(String s);}
    static final class Label {final String text;final double x,y,left,top,right,bottom;Label(String t,double x,double y,double l,double a,double r,double b){text=t;this.x=x;this.y=y;left=l;top=a;right=r;bottom=b;}}
    static List<Label> layout(List<Name> names,OfflineRoadGraph g,OfflineViewport viewport,double width,double height,double textHeight,double gap,Width measure){
        List<Label> result=new ArrayList<>();if(viewport.zoom()<4||textHeight<=0||gap<0||width<=0||height<=0)return result;
        int rank=viewport.zoom()<8?1:viewport.zoom()<16?2:viewport.zoom()<32?3:4;
        Set<String> used=new HashSet<>();
        for(Name n:names){
            if(n.rank>rank||used.contains(n.text))continue;
            OfflineViewport.Point p=viewport.screen(g.latitude[n.node],g.longitude[n.node]);
            if(p.x<0||p.x>width||p.y<0||p.y>height)continue;
            double w=measure.measure(n.text);if(!Double.isFinite(w)||w<=0)continue;
            double left=p.x-w/2-gap,top=p.y-textHeight-gap,right=p.x+w/2+gap,bottom=p.y+gap;
            if(left<gap||top<gap||right>width-gap||bottom>height-gap)continue;
            boolean intersects=false;for(Label a:result)if(left<a.right&&right>a.left&&top<a.bottom&&bottom>a.top){intersects=true;break;}
            if(!intersects){result.add(new Label(n.text,p.x,p.y,left,top,right,bottom));used.add(n.text);if(result.size()>=MAX_VISIBLE)break;}
        }
        return result;
    }
    private OfflineRoadNames(){}
}
