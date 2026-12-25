package org.microcore.genesis.lab;
import org.json.*;import java.nio.file.*;import java.nio.charset.StandardCharsets;import java.util.*;
final class CatalogCompanionSpecTest{
 interface Check{void run()throws Exception;}
 static void check(boolean b,String why){if(!b)throw new AssertionError(why);}
 static void reject(Check c,String why)throws Exception{boolean bad=false;try{c.run();}catch(JSONException e){bad=true;}check(bad,why);}
 static String read(Path root,String f)throws Exception{return new String(Files.readAllBytes(root.resolve(f)),StandardCharsets.UTF_8);}
 static JSONObject validSeed()throws JSONException{
  JSONObject o=new JSONObject().put("schema",1).put("source","kareta_archive").put("service_snapshot_date","2026-12-24").put("product_snapshot_date","2026-12-24");
  o.put("service_categories",new JSONArray().put(new JSONObject().put("id","s").put("title","S")));
  o.put("product_categories",new JSONArray().put(new JSONObject().put("id","p").put("title","P")));
  o.put("services",new JSONArray().put(new JSONObject().put("id","1").put("title","Service").put("category","s")));
  o.put("products",new JSONArray().put(new JSONObject().put("id","2").put("title","Product").put("category","p")));
  o.put("oem",new JSONArray().put(new JSONObject().put("id","3").put("oe_number","001").put("source_url","https://example.invalid")));
  o.put("vehicles",new JSONArray().put(new JSONObject().put("id","4").put("title","Vehicle").put("source","fixture")));
  return o;
 }
 public static void main(String[] args)throws Exception{
  JSONObject seed=new JSONObject().put("schema",1).put("source","kareta_archive");
  for(String k:Arrays.asList("services","products","service_categories","product_categories","oem","vehicles"))seed.put(k,new JSONArray());
  // Reproduce previous top-level predicate accepting missing dates and broken row values.
  check(seed.getInt("schema")==1&&seed.get("source") instanceof String&&seed.get("services") instanceof JSONArray,"baseline predicate");
  reject(()->ArchiveCatalog.parse(seed.toString(),null),"actual reader must reject absent dates");
  reject(()->CatalogCompanionSpec.seed(seed.toString()),"candidate must reject absent dates");
  JSONObject valid=validSeed();CatalogCompanionSpec.seed(valid.toString());
  JSONObject invalid=new JSONObject(valid.toString());invalid.getJSONArray("services").getJSONObject(0).put("category","missing");
  reject(()->CatalogCompanionSpec.seed(invalid.toString()),"missing category relation");
  JSONObject empty=new JSONObject(valid.toString()).put("services",new JSONArray());
  reject(()->CatalogCompanionSpec.seed(empty.toString()),"unexpected empty entire service catalog");
  JSONObject geo=new JSONObject().put("source","OSM").put("cities",new JSONArray().put(new JSONObject().put("name","City"))).put("regions",new JSONArray());
  new CityBoundary(geo.toString()); // previous constructor only enforces arrays
  reject(()->new CityBoundary(geo.toString()).locate(50,82,10),"actual city lookup broken");
  reject(()->CatalogCompanionSpec.boundaries(geo.toString()),"invalid boundary must fail prior to promotion");
  byte[] header={(byte)137,80,78,71,13,10,26,10};reject(()->CatalogCompanionSpec.png(header),"PNG header only must fail");
  System.out.println("PASS synthetic missing dates/category, malformed polygon, truncated PNG rejected.");
  if(args.length==1){
   Path root=Paths.get(args[0]);CatalogCompanionSpec.seed(read(root,"kareta-offline-seed.json"));CatalogCompanionSpec.places(read(root,"osk-open-places.json"));CatalogCompanionSpec.boundaries(read(root,"kz-city-region-boundaries.json"));
   CityBoundary.Result city=new CityBoundary(read(root,"kz-city-region-boundaries.json")).locate(49.9488,82.6284,10);
   check("Усть-Каменогорск".equals(city.city)&&"Восточно-Казахстанская область".equals(city.region),"real city reader result");
   byte[] png=Files.readAllBytes(root.resolve("osk-overview.png"));CatalogCompanionSpec.png(png);png[png.length/2]^=1;reject(()->CatalogCompanionSpec.png(png),"PNG changed CRC");
   System.out.println("PASS actual .85 four companions, archive reader, polygons and PNG CRC; mutation refused.");
  }
 }
}
