package org.microcore.genesis.lab;
import java.nio.file.*;import java.nio.charset.StandardCharsets;import java.security.MessageDigest;import java.io.*;import java.util.*;
import org.json.*;
final class CatalogSemanticGateFixTest{
 static void check(boolean b,String why){if(!b)throw new AssertionError(why);}
 static String hash(byte[] b)throws Exception{StringBuilder h=new StringBuilder();for(byte x:MessageDigest.getInstance("SHA-256").digest(b))h.append(String.format(Locale.ROOT,"%02x",x&255));return h.toString();}
 static String receipt(long g,String owner,String d,Map<String,byte[]> bytes)throws Exception{
  StringBuilder b=new StringBuilder(g+"|"+owner+"|"+d);
  for(String id:new TreeSet<>(bytes.keySet()))b.append('\n').append(id).append("|1|").append(bytes.get(id).length).append('|').append(hash(bytes.get(id)));
  return b.toString();
 }
 static CatalogTrustStore.Envelope envelope(String wire){return new CatalogTrustStore.Envelope(wire.getBytes(StandardCharsets.US_ASCII),new byte[64]);}
 static byte[] buildIndex(Map<String,byte[]> bytes)throws Exception{
  JSONObject root=new JSONObject().put("source","Open Food Facts mobile export").put("license","ODbL 1.0")
    .put("source_url","https://openfoodfacts-ds.s3.eu-west-3.amazonaws.com/openfoodfacts-mobile-dump-products.tsv.gz")
    .put("total_unique_codes",3).put("nonempty_name_lists",3).put("empty_name_lists",0);
  JSONArray a=new JSONArray();
  for(int i=1;i<=3;i++){
   String id="off-mobile-barcode-shard-0"+i;byte[] content=bytes.get(id);
   a.put(new JSONObject().put("file",id+".sqlite").put("sha256",hash(content)).put("size",content.length)
      .put("records",1).put("blocks",1).put("payload_bytes",1).put("first","00"+i).put("last","00"+i));
  }
  return root.put("shards",a).toString().getBytes(StandardCharsets.UTF_8);
 }
 public static void main(String[] args)throws Exception{
  Path root=Files.createTempDirectory("qa-semantic-gate");String owner=CatalogReceiptTest.hex('a');
  Map<String,byte[]> oldBytes=new HashMap<>();
  for(CatalogDatasetSpec s:CatalogDatasetSpec.ALL.values()){byte[] b=new byte[(int)s.min];Arrays.fill(b,(byte)5);oldBytes.put(s.id,b);}
  oldBytes.put("off-mobile-barcode-shards",buildIndex(oldBytes));
  Map<String,byte[]> nextBytes=new HashMap<>(oldBytes);
  // Signed bytes and descriptor integrity are correct in the model, but index semantics fail.
  nextBytes.put("off-mobile-barcode-shards",new String(oldBytes.get("off-mobile-barcode-shards"),StandardCharsets.UTF_8)
       .replace("\"total_unique_codes\":3","\"total_unique_codes\":4").getBytes(StandardCharsets.UTF_8));
  CatalogTrustStore.Verify fake=(raw,sig,p,prev)->CatalogReceipt.parseNative(new String(raw,StandardCharsets.US_ASCII));
  CatalogTrustStore trust=new CatalogTrustStore(root.resolve("trust"),owner,fake,CatalogPartWriter.FSYNC);
  // SHA256 used ONLY as a synthetic exact-content verifier in this JVM test, not production trust.
  CatalogPartWriter.Verifier verify=(p,e)->{try{return Files.size(p)==e.size&&hash(Files.readAllBytes(p)).equals(e.digest)?1:0;}catch(Exception ex){return -1;}};
  CatalogPartWriter writer=new CatalogPartWriter(root.resolve("cache"),verify,CatalogPartWriter.FSYNC);
  CatalogVerifiedResolver resolver=new CatalogVerifiedResolver(writer::readable);
  CatalogReceipt first=trust.adopt(envelope(receipt(1,owner,CatalogReceiptTest.hex('b'),oldBytes))).highest;
  for(CatalogReceipt.Entry e:first.entries.values()){writer.append(e,0,oldBytes.get(e.spec.id));check(writer.publish(e),"old asset");}
  check(CatalogOffIndex.parse(oldBytes.get("off-mobile-barcode-shards")).total==3,"valid old");
  trust.promote(first,resolver::allReadable);
  CatalogReceipt next=trust.adopt(envelope(receipt(2,owner,CatalogReceiptTest.hex('c'),nextBytes))).highest;
  CatalogReceipt.Entry updated=next.entries.get("off-mobile-barcode-shards");
  writer.append(updated,0,nextBytes.get(updated.spec.id));check(writer.publish(updated),"new exact index bytes");
  boolean invalid=false;try{CatalogOffIndex.parse(nextBytes.get(updated.spec.id));}catch(JSONException e){invalid=true;}
  check(invalid,"bad new index should be refused by semantic parser");
  int[] semanticCalls={0};
  CatalogDownloadController controller=new CatalogDownloadController(trust,writer,()->CatalogDownloadController.Network.OFFLINE,()->{throw new IOException("offline");},
    candidate->{try{
      if(++semanticCalls[0]==1)throw new IOException("transient semantic IO");
      CatalogVerifiedResolver.Result family=resolver.exactFamily("off-attribution",candidate);
      if(family.state==CatalogVerifiedResolver.State.UNAVAILABLE)throw new IOException("missing family");
      CatalogOffIndex.parse(Files.readAllBytes(family.files.get("off-mobile-barcode-shards")));return true;
    }catch(JSONException e){return false;}});
  boolean retried=false;
  for(int i=0;i<80;i++){
   CatalogDownloadController.State state=controller.step();
   if(state==CatalogDownloadController.State.RETRY){retried=true;check(trust.restore().readable.generation==1,"transient semantic failure must not promote");}
   if(state==CatalogDownloadController.State.INVALID_SNAPSHOT)break;
  }
  check(retried&&semanticCalls[0]==2,"temporary verification failure must retry once, definite invalid stops");
  for(int i=0;i<3;i++)check(controller.step()==CatalogDownloadController.State.INVALID_SNAPSHOT,"invalid generation must not repeat verification");
  check(semanticCalls[0]==2,"definite invalid is not rechecked");
  CatalogProgress progress=controller.progress();check(progress.percent==100&&!progress.ready&&progress.hasPrevious,"verified bytes not semantic readiness");
  CatalogTrustStore.View v=trust.restore();
  System.out.println("FACT: invalid new index, controller="+controller.state()+", highest="+v.highest.generation+", readable="+v.readable.generation+", old exact file retained="+(writer.readable(first.entries.get(updated.spec.id))!=null));
  // Expected behavior: new generation cannot be promoted and previous stays readable.
  check(controller.state()==CatalogDownloadController.State.INVALID_SNAPSHOT&&v.readable.generation==1&&v.highest.generation==2,"invalid snapshot gate");
  CatalogVerifiedResolver.Result actual=resolver.resolveValidated("off-attribution",v,family->{
     CatalogOffIndex.parse(Files.readAllBytes(family.files.get("off-mobile-barcode-shards")));return true;
  });
  check(actual.state==CatalogVerifiedResolver.State.PREVIOUS&&actual.generation==1&&actual.files.size()==5,"previous family not restored");
  System.out.println("FIX CANDIDATE PASS: highest remains2, previous readable1, semantic fallback exact old family.");
 }
}
