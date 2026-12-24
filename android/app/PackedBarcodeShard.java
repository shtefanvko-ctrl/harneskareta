package org.microcore.genesis.lab;
import java.util.*;import org.json.*;
final class PackedBarcodeShard {
 final String base,sha256,first,last;final long size;final int records;
 PackedBarcodeShard(String base,String sha256,String first,String last,long size,int records){this.base=base;this.sha256=sha256;this.first=first;this.last=last;this.size=size;this.records=records;}
 static List<PackedBarcodeShard> parse(String raw)throws JSONException{
  JSONObject root=new JSONObject(raw);JSONArray a=root.getJSONArray("shards");if(a.length()!=3)throw new JSONException("shard count");
  List<PackedBarcodeShard> out=new ArrayList<>();int total=0;String prior=null;
  for(int i=0;i<a.length();i++){JSONObject o=a.getJSONObject(i);String name=o.getString("file"),hash=o.getString("sha256"),first=o.getString("first"),last=o.getString("last");
   long size=o.getLong("size");int count=o.getInt("records");
   if(!name.equals(String.format(Locale.ROOT,"off-mobile-barcode-shard-%02d.sqlite",i+1))||!hash.matches("[a-f0-9]{64}")||!PackedBarcode.validCode(first)||!PackedBarcode.validCode(last)||first.compareTo(last)>0||prior!=null&&prior.compareTo(first)>=0||size<=0||size>100L*1024*1024||count<=0||count>5000000)throw new JSONException("invalid shard");
   out.add(new PackedBarcodeShard(name.substring(0,name.length()-7),hash,first,last,size,count));prior=last;total+=count;
  }
  if(total!=root.getInt("total_unique_codes")||total!=4878071)throw new JSONException("source count");
  return out;
 }
 static PackedBarcodeShard select(List<PackedBarcodeShard> shards,String code){if(!PackedBarcode.validCode(code))return null;for(PackedBarcodeShard s:shards)if(code.compareTo(s.first)>=0&&code.compareTo(s.last)<=0)return s;return null;}
}
