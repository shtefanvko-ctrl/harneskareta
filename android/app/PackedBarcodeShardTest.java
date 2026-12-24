package org.microcore.genesis.lab;
import java.nio.charset.StandardCharsets;import java.nio.file.*;import java.util.*;
final class PackedBarcodeShardTest {
 public static void main(String[] args)throws Exception{
 String h=String.join("",Collections.nCopies(64,"a"));String a="{\"total_unique_codes\":4878071,\"shards\":[{\"file\":\"off-mobile-barcode-shard-01.sqlite\",\"sha256\":\""+h+"\",\"first\":\"00000000\",\"last\":\"2600199013188\",\"size\":70057984,\"records\":1691065},{\"file\":\"off-mobile-barcode-shard-02.sqlite\",\"sha256\":\""+h+"\",\"first\":\"2600200002705\",\"last\":\"5412141225559\",\"size\":63893504,\"records\":1596856},{\"file\":\"off-mobile-barcode-shard-03.sqlite\",\"sha256\":\""+h+"\",\"first\":\"5412141225573\",\"last\":\"9999999999999999999999999999999999996994\",\"size\":63275008,\"records\":1590150}]}";
 List<PackedBarcodeShard> s=PackedBarcodeShard.parse(a);if(!PackedBarcodeShard.select(s,"3017620422003").base.endsWith("02")||!PackedBarcodeShard.select(s,"00000000").base.endsWith("01")||PackedBarcodeShard.select(s,"2600200000000")!=null)throw new AssertionError("range dispatch");
 try{PackedBarcodeShard.parse(a.replace("4878071","1"));throw new AssertionError("count");}catch(org.json.JSONException expected){}
 System.out.println("PackedBarcodeShardTest passed");
 }
}
