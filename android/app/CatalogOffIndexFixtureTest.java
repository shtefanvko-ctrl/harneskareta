package org.microcore.genesis.lab;
import java.nio.file.*;import java.security.MessageDigest;import java.util.*;import java.nio.charset.StandardCharsets;
import org.json.*;
final class CatalogOffIndexFixtureTest {
 static void check(boolean b){if(!b)throw new AssertionError();}
 static String sha(byte[] raw)throws Exception{StringBuilder s=new StringBuilder();for(byte b:MessageDigest.getInstance("SHA-256").digest(raw))s.append(String.format(Locale.ROOT,"%02x",b&255));return s.toString();}
 public static void main(String[] args)throws Exception{
  Path root=Files.createTempDirectory("off-fixture");
  JSONObject o=new JSONObject().put("source","Open Food Facts mobile export").put("license","ODbL 1.0")
   .put("source_url","https://openfoodfacts-ds.s3.eu-west-3.amazonaws.com/openfoodfacts-mobile-dump-products.tsv.gz")
   .put("total_unique_codes",6).put("nonempty_name_lists",4).put("empty_name_lists",2);
  JSONArray arr=new JSONArray();Map<String,Path> files=new HashMap<>();Map<Path,CatalogOffIndex.Stats> stats=new HashMap<>();
  for(int i=1;i<=3;i++){
   String id="off-mobile-barcode-shard-0"+i;byte[] b=new byte[128];Arrays.fill(b,(byte)i);
   Path p=root.resolve(id+".sqlite");Files.write(p,b);files.put(id,p);
   String first="0"+i+"0",last="0"+i+"1";
   arr.put(new JSONObject().put("file",id+".sqlite").put("sha256",sha(b)).put("size",128).put("records",2).put("blocks",1).put("payload_bytes",48).put("first",first).put("last",last));
   stats.put(p,new CatalogOffIndex.Stats(1,2,first,last,48));
  }
  o.put("shards",arr);byte[] raw=o.toString().getBytes(StandardCharsets.UTF_8);
  for(String id:Arrays.asList("off-mobile-barcode-shards","off-attribution")){
   Path p=root.resolve(CatalogDatasetSpec.ALL.get(id).filename);Files.write(p,id.endsWith("shards")?raw:new byte[]{1});files.put(id,p);
  }
  CatalogOffIndex idx=CatalogOffIndex.parse(raw);check(idx.total==6&&idx.named==4&&idx.unnamed==2);idx.verify(files,stats::get);
  check(idx.select("010")!=null&&idx.select("020")!=null&&idx.select("030")!=null&&idx.select("015")==null);
  boolean denied=false;byte[] b=Files.readAllBytes(files.get("off-mobile-barcode-shard-02"));b[0]=0;Files.write(files.get("off-mobile-barcode-shard-02"),b);
  try{idx.verify(files,stats::get);}catch(Exception e){denied=true;}check(denied);
  System.out.println("OFF evolving-count synthetic fixture, selected range and altered file refusal PASS");
 }
}
