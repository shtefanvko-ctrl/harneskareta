package org.microcore.genesis.lab;
import java.nio.file.*;import java.nio.charset.StandardCharsets;import java.util.*;import org.json.*;
final class CatalogOffIndexTest{
 static void check(boolean b){if(!b)throw new AssertionError();}
 static void reject(byte[] x){boolean denied=false;try{CatalogOffIndex.parse(x);}catch(JSONException e){denied=true;}check(denied);}
 public static void main(String[] args)throws Exception{
  Path root=Paths.get(args[0]);byte[] raw=Files.readAllBytes(root.resolve("off-mobile-barcode-shards.json"));
  CatalogOffIndex idx=CatalogOffIndex.parse(raw);
  check(idx.total==4878071&&idx.named==4583062&&idx.unnamed==295009);
  Map<String,CatalogOffIndex.Stats> stats=new HashMap<>();
  for(String l:Files.readAllLines(Paths.get(args[1]))){
   String[] s=l.split("\t",-1);stats.put(s[0],new CatalogOffIndex.Stats(Long.parseLong(s[1]),Long.parseLong(s[2]),s[3],s[4],Long.parseLong(s[5])));
  }
  Map<String,Path> resolved=new LinkedHashMap<>();
  for(String id:CatalogDatasetSpec.family("off-attribution"))resolved.put(id,root.resolve(CatalogDatasetSpec.ALL.get(id).filename));
  idx.verify(resolved,p->stats.get(p.getFileName().toString()));
  check(idx.select("00000000").id.equals("off-mobile-barcode-shard-01"));
  check(idx.select("2600200002705").id.equals("off-mobile-barcode-shard-02"));
  check(idx.select("5412141225573").id.equals("off-mobile-barcode-shard-03"));
  check(idx.select("bad")==null);
  String s=new String(raw,StandardCharsets.UTF_8);
  reject(s.replace("4878071","4878072").getBytes(StandardCharsets.UTF_8));
  reject(s.replace("1691065","1691065.5").getBytes(StandardCharsets.UTF_8));
  reject(s.replace("2600200002705","2600199013188").getBytes(StandardCharsets.UTF_8));
  reject(s.replace("off-mobile-barcode-shard-01.sqlite","../bad.sqlite").getBytes(StandardCharsets.UTF_8));
  reject((s+" false").getBytes(StandardCharsets.UTF_8));
  // Count change is valid when every coverage invariant changes consistently.
  String changed=s.replace("4878071","4878072").replace("4583062","4583063").replace("1691065","1691066");
  check(CatalogOffIndex.parse(changed.getBytes(StandardCharsets.UTF_8)).total==4878072);
  boolean denied=false;try{CatalogOffIndex.parse(changed.getBytes(StandardCharsets.UTF_8)).verify(resolved,p->stats.get(p.getFileName().toString()));}catch(Exception e){denied=true;}check(denied);
  resolved.remove("off-attribution");denied=false;try{idx.verify(resolved,p->stats.get(p.getFileName().toString()));}catch(Exception e){denied=true;}check(denied);
  System.out.println("OFF index real 3 SQLite file SHA256 + independently extracted stats PASS; evolving count, invalid index and missing family refused");
 }
}
