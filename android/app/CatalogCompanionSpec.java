package org.microcore.genesis.lab;
import org.json.*;import java.util.*;import java.nio.*;import java.time.LocalDate;import java.util.zip.CRC32;
/** Pure companion checks align downloaded assets with their existing readers. */
final class CatalogCompanionSpec{
 private static void need(boolean b)throws JSONException{if(!b)throw new JSONException("invalid companion semantics");}
 private static JSONObject json(String raw)throws JSONException{
  JSONTokener t=new JSONTokener(raw);Object o=t.nextValue();need(o instanceof JSONObject&&t.nextClean()==0);return (JSONObject)o;
 }
 private static String text(JSONObject o,String k,int max)throws JSONException{
  Object v=o.get(k);need(v instanceof String);String s=(String)v;need(!s.trim().isEmpty()&&s.length()<=max);return s;
 }
 private static void date(JSONObject o,String k)throws JSONException{
  String d=text(o,k,10);try{need(d.matches("[0-9]{4}-[0-9]{2}-[0-9]{2}")&&LocalDate.parse(d).toString().equals(d));}
  catch(RuntimeException ex){throw new JSONException("invalid snapshot date");}
 }
 private static long positive(JSONObject o,String k)throws JSONException{
  Object x=o.get(k);need(x instanceof Integer||x instanceof Long);long n=((Number)x).longValue();need(n>0);return n;
 }
 private static double coordinate(JSONArray a,int i,double lo,double hi)throws JSONException{
  Object x=a.get(i);need(x instanceof Number);double n=((Number)x).doubleValue();need(Double.isFinite(n)&&n>=lo&&n<=hi);return n;
 }
 private static double coordinate(JSONObject o,String k,double lo,double hi)throws JSONException{
  Object x=o.get(k);need(x instanceof Number);double n=((Number)x).doubleValue();need(Double.isFinite(n)&&n>=lo&&n<=hi);return n;
 }
 static void seed(String raw)throws JSONException{
  JSONObject o=json(raw);need(positive(o,"schema")==1);text(o,"source",300);
  date(o,"service_snapshot_date");date(o,"product_snapshot_date");
  for(String k:Arrays.asList("services","service_categories","products","product_categories","oem","vehicles"))need(o.get(k) instanceof JSONArray&&o.getJSONArray(k).length()>0);
  // Re-use actual reader's duplicate, category, identity and row limits.
  ArchiveCatalog parsed=ArchiveCatalog.parse(raw,null);
  long expected=0;for(String k:Arrays.asList("services","products","oem","vehicles"))expected+=o.getJSONArray(k).length();
  need(parsed.items.size()==expected);
 }
 static void places(String raw)throws JSONException{
  JSONObject o=json(raw),meta=o.getJSONObject("meta");text(meta,"source",512);date(meta,"snapshot_file_date");
  JSONArray a=o.getJSONArray("places");need(a.length()>0&&a.length()<=ArchiveCatalog.MAX_ROWS);Set<String> ids=new HashSet<>();int expected=0;
  for(int i=0;i<a.length();i++){
    JSONObject r=a.getJSONObject(i);String type=text(r,"osm_type",12);need(type.equals("node")||type.equals("way")||type.equals("relation"));
    long id=positive(r,"osm_id");need(ids.add(type+"/"+id));
    text(r,"name",512);String kind=text(r,"kind",30);need(kind.equals("store")||kind.equals("service")||kind.equals("store_service"));
    need(text(r,"source_url",400).equals("https://www.openstreetmap.org/"+type+"/"+id));
    coordinate(r,"latitude",49,51);coordinate(r,"longitude",81,84);
    expected+=kind.equals("store_service")?2:1;
  }
  // Existing parser deliberately skips unusable rows; for publisher readiness
  // do not silently accept a signed dataset whose expected rows disappear.
  need(ArchiveCatalog.parse(null,raw).items.size()==expected);
 }
 static void boundaries(String raw)throws JSONException{
  JSONObject root=json(raw);text(root,"source",512);long points=0;
  for(String group:Arrays.asList("cities","regions")){
   JSONArray a=root.getJSONArray(group);need(a.length()>0&&a.length()<=512);Set<Long> ids=new HashSet<>();
   for(int i=0;i<a.length();i++){
    JSONObject r=a.getJSONObject(i);need(ids.add(positive(r,"id")));text(r,"name",512);
    JSONArray box=r.getJSONArray("box");need(box.length()==4);
    double south=coordinate(box,0,-90,90),west=coordinate(box,1,-180,180),north=coordinate(box,2,-90,90),east=coordinate(box,3,-180,180);
    need(south<north&&west<east);
    for(String side:Arrays.asList("outer","inner")){
     JSONArray rings=r.getJSONArray(side);need(rings.length()<=2048&&(!side.equals("outer")||rings.length()>0));
     for(int j=0;j<rings.length();j++){
      JSONArray ring=rings.getJSONArray(j);need(ring.length()>=4);points+=ring.length();need(points<=500000);
      double firstLat=0,firstLon=0,lastLat=0,lastLon=0;
      for(int k=0;k<ring.length();k++){
       JSONArray pt=ring.getJSONArray(k);need(pt.length()==2);
       double lat=coordinate(pt,0,-90,90),lon=coordinate(pt,1,-180,180);
       need(lat>=south-1e-6&&lat<=north+1e-6&&lon>=west-1e-6&&lon<=east+1e-6);
       if(k==0){firstLat=lat;firstLon=lon;}lastLat=lat;lastLon=lon;
      }
      need(firstLat==lastLat&&firstLon==lastLon);
     }
    }
   }
  }
  new CityBoundary(raw); // actual reader shape
 }
 static final int MAX_PIXELS=4*1024*1024;
 /** Complete CRC-checked PNG container plus pixel limit; actual Android decode separately. */
 static void png(byte[] b)throws JSONException{
  byte[] header={(byte)137,80,78,71,13,10,26,10};
  need(b!=null&&b.length>=45&&b.length<=1048576&&Arrays.equals(Arrays.copyOf(b,8),header));
  ByteBuffer r=ByteBuffer.wrap(b);r.position(8);boolean ihdr=false,idat=false,ended=false,plte=false;int color=-1,depth=0;long idatBytes=0;
  while(r.remaining()>0){
   need(r.remaining()>=12&&!ended);int n=r.getInt();need(n>=0&&n<=r.remaining()-8);int start=r.position();int type=r.getInt(),payload=r.position();
   CRC32 crc=new CRC32();crc.update(b,start,n+4);r.position(payload+n);need((int)crc.getValue()==r.getInt());
   if(!ihdr){
    need(type==0x49484452&&n==13);ByteBuffer h=ByteBuffer.wrap(b,payload,n);
    int w=h.getInt(),height=h.getInt();depth=h.get()&255;color=h.get()&255;
    int compression=h.get()&255,filter=h.get()&255,interlace=h.get()&255;
    need(w>0&&height>0&&w<=4096&&height<=4096&&(long)w*height<=MAX_PIXELS&&compression==0&&filter==0&&interlace<=1);
    need((color==0&&(depth==1||depth==2||depth==4||depth==8||depth==16))||
      (color==3&&(depth==1||depth==2||depth==4||depth==8))||
      ((color==2||color==4||color==6)&&(depth==8||depth==16)));
    ihdr=true;
   }else if(type==0x49484452)need(false);
   else if(type==0x504c5445){need(!idat&&!plte&&n>0&&n%3==0&&n<=768&&(color!=3||n/3<=(1<<depth)));plte=true;}
   else if(type==0x49444154){need(color!=3||plte);idat=true;idatBytes+=n;}
   else if(type==0x49454e44){need(idat&&idatBytes>0&&n==0);ended=true;}
  }
  need(ihdr&&ended);
 }
}
