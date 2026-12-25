package org.microcore.genesis.lab;
import java.nio.file.*;import java.nio.charset.StandardCharsets;import java.io.*;import java.util.*;import org.json.*;
final class CatalogCompanionGateTest{
 static void check(boolean b,String why){if(!b)throw new AssertionError(why);}
 public static void main(String[] args)throws Exception{
  run(false);run(true);
 }
 static void run(boolean strict)throws Exception{
  Path root=Files.createTempDirectory("qa-companion-gate");String owner=CatalogReceiptTest.hex('a');
  Map<String,byte[]> firstBytes=new HashMap<>();
  for(CatalogDatasetSpec s:CatalogDatasetSpec.ALL.values()){byte[] b=new byte[(int)s.min];Arrays.fill(b,(byte)7);firstBytes.put(s.id,b);}
  JSONObject valid=CatalogCompanionSpecTest.validSeed();
  firstBytes.put("kareta-offline-seed",valid.toString().getBytes(StandardCharsets.UTF_8));
  JSONObject bad=new JSONObject(valid.toString());bad.remove("service_snapshot_date");
  Map<String,byte[]> nextBytes=new HashMap<>(firstBytes);nextBytes.put("kareta-offline-seed",bad.toString().getBytes(StandardCharsets.UTF_8));
  CatalogTrustStore trust=new CatalogTrustStore(root.resolve("trust"),owner,(raw,sig,p,prev)->CatalogReceipt.parseNative(new String(raw,StandardCharsets.US_ASCII)),CatalogPartWriter.FSYNC);
  CatalogPartWriter writer=new CatalogPartWriter(root.resolve("cache"),(p,e)->{
   try{return Files.size(p)==e.size&&CatalogSemanticGateFixTest.hash(Files.readAllBytes(p)).equals(e.digest)?1:0;}catch(Exception ex){return -1;}
  },CatalogPartWriter.FSYNC);
  CatalogVerifiedResolver resolver=new CatalogVerifiedResolver(writer::readable);
  CatalogReceipt first=trust.adopt(CatalogSemanticGateFixTest.envelope(CatalogSemanticGateFixTest.receipt(1,owner,CatalogReceiptTest.hex('b'),firstBytes))).highest;
  for(CatalogReceipt.Entry e:first.entries.values()){writer.append(e,0,firstBytes.get(e.spec.id));check(writer.publish(e),"publish prior");}
  trust.promote(first,resolver::allReadable);
  CatalogReceipt next=trust.adopt(CatalogSemanticGateFixTest.envelope(CatalogSemanticGateFixTest.receipt(2,owner,CatalogReceiptTest.hex('c'),nextBytes))).highest;
  CatalogReceipt.Entry e=next.entries.get("kareta-offline-seed");writer.append(e,0,nextBytes.get(e.spec.id));check(writer.publish(e),"publish current exact bytes");
  // Current preflight's former top-level seed condition accepts current exact bytes,
  // despite existing reader requiring dates. Don't mutate production stage; reproduce in fixture.
  check(bad.getInt("schema")==1&&bad.get("source") instanceof String,"former type predicate");
  for(String k:Arrays.asList("services","service_categories","products","product_categories","oem","vehicles"))check(bad.get(k) instanceof JSONArray,"former shape predicate");
  CatalogDownloadController ctl=new CatalogDownloadController(trust,writer,()->CatalogDownloadController.Network.OFFLINE,()->{throw new IOException("offline");},candidate->{
   try{
    String content=new String(Files.readAllBytes(resolver.exactFamily("kareta-offline-seed",candidate).files.get("kareta-offline-seed")),StandardCharsets.UTF_8);
    if(strict){CatalogCompanionSpec.seed(content);return true;}
    JSONObject seed=new JSONObject(content);
    if(seed.getInt("schema")!=1||!(seed.get("source") instanceof String))return false;
    for(String k:Arrays.asList("services","service_categories","products","product_categories","oem","vehicles"))if(!(seed.get(k) instanceof JSONArray))return false;
    return true;
   }
   catch(JSONException ex){return false;}
  });
  for(int i=0;i<40;i++)ctl.step();
  if(!strict){
   check(ctl.state()==CatalogDownloadController.State.COMPLETE&&trust.restore().readable.generation==2,"former predicate expected to reproduce false ready");
   System.out.println("BASELINE reproduced: former seed check promotes malformed generation2; existing reader rejects it.");
   return;
  }
  check(ctl.state()==CatalogDownloadController.State.INVALID_SNAPSHOT&&trust.restore().readable.generation==1,"new broken seed must not replace prior");
  CatalogVerifiedResolver.Result restored=resolver.resolveValidated("kareta-offline-seed",trust.restore(),family->{
   CatalogCompanionSpec.seed(new String(Files.readAllBytes(family.files.get("kareta-offline-seed")),StandardCharsets.UTF_8));return true;
  });
  check(restored.state==CatalogVerifiedResolver.State.PREVIOUS&&restored.generation==1,"prior valid seed fallback");
  System.out.println("PASS exact signed-content fixture malformed seed cannot promote; old reader-compatible data retained.");
 }
}
