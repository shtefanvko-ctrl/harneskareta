package org.microcore.genesis.lab;
import java.io.*;import java.nio.file.*;import java.nio.charset.StandardCharsets;import java.util.*;import org.json.*;
final class CatalogSeedScopeTest {
 static void check(boolean b){if(!b)throw new AssertionError();}
 static final String SEED=CatalogPayloadScope.SEED_ID;
 static CatalogDownloadController make(CatalogTrustStore t,CatalogPartWriter w,CatalogReceipt receipt,CatalogTrustStore.Envelope env,Map<String,byte[]> bytes,List<String> ids,List<Long> offsets,int[] promoted){
  CatalogVerifiedResolver r=new CatalogVerifiedResolver(w::readable);
  CatalogDownloadController c=new CatalogDownloadController(t,w,()->CatalogDownloadController.Network.UNMETERED,()->new CatalogDownloadController.Transport(){
   public CatalogTrustStore.Envelope manifest(){return env;}
   public byte[] chunk(long g,CatalogReceipt.Entry e,long off,int len){check(g==receipt.generation);ids.add(e.spec.id);offsets.add(off);return Arrays.copyOfRange(bytes.get(e.spec.id),(int)off,(int)off+len);}
   public void close(){}
  },x->{promoted[0]++;return r.allReadable(x);},()->Long.MAX_VALUE);
  c.requireExplicitConsent();c.seedVerifier(x->{try{
   CatalogVerifiedResolver.Result f=r.exactFamily(SEED,x);
   if(f.state==CatalogVerifiedResolver.State.UNAVAILABLE)return false;
   CatalogCompanionSpec.seed(new String(Files.readAllBytes(f.files.get(SEED)),StandardCharsets.UTF_8));return true;
  }catch(JSONException e){return false;}});return c;
 }
 static void metadata(CatalogDownloadController c){c.allowMeteredMetadata();for(int i=0;i<40;i++)if(c.step()==CatalogDownloadController.State.MANIFEST)return;throw new AssertionError("metadata");}
 static void run(byte[] seed,boolean expected,boolean allCached)throws Exception{
  String owner=CatalogReceiptTest.hex('a');Map<String,byte[]> bytes=new HashMap<>();
  for(CatalogDatasetSpec spec:CatalogDatasetSpec.ALL.values())bytes.put(spec.id,new byte[(int)spec.min]);
  bytes.put(SEED,seed);String wire=CatalogSemanticGateFixTest.receipt(1,owner,CatalogReceiptTest.hex('b'),bytes);
  CatalogReceipt receipt=CatalogReceipt.parseNative(wire);CatalogTrustStore.Envelope env=CatalogSemanticGateFixTest.envelope(wire);
  Path root=Files.createTempDirectory("catalog-seed-scope");
  CatalogTrustStore t=new CatalogTrustStore(root.resolve("trust"),owner,(raw,sig,o,prev)->CatalogReceipt.parseNative(new String(raw,StandardCharsets.US_ASCII)),CatalogPartWriter.FSYNC);
  Set<String> checked=new HashSet<>();
  CatalogPartWriter w=new CatalogPartWriter(root.resolve("cache"),(p,e)->{checked.add(e.spec.id);try{return Files.size(p)==e.size&&CatalogSemanticGateFixTest.hash(Files.readAllBytes(p)).equals(e.digest)?1:0;}catch(Exception ex){return -1;}},CatalogPartWriter.FSYNC);
  if(allCached){t.adopt(env);for(CatalogReceipt.Entry e:receipt.entries.values()){
   byte[] b=bytes.get(e.spec.id);for(int off=0;off<b.length;off+=CatalogPartWriter.CHUNK)w.append(e,off,Arrays.copyOfRange(b,off,Math.min(b.length,off+CatalogPartWriter.CHUNK)));check(w.publish(e));}}
  List<String> ids=new ArrayList<>();List<Long> offsets=new ArrayList<>();int[] promoted={0};
  CatalogDownloadController c=make(t,w,receipt,env,bytes,ids,offsets,promoted);
  checked.clear();metadata(c);check(ids.isEmpty()&&t.restore().readable==null);
  if(allCached&& !checked.isEmpty())throw new AssertionError("metadata preview hashed existing payloads: "+checked.size());
  check(c.allowMeteredExact(receipt,CatalogPayloadScope.SEED));
  if(!allCached&&seed.length>CatalogPartWriter.CHUNK){
   for(int i=0;i<40&&ids.isEmpty();i++)c.step();
   check(ids.equals(Arrays.asList(SEED))&&offsets.equals(Arrays.asList(0L)));
   // A paused/failed explicit route may not resume using a retired grant.
   c.revokeExplicitGrant();for(int i=0;i<40;i++)c.step();
   check(ids.size()==1&&c.state()==CatalogDownloadController.State.WAIT_NETWORK_CONSENT);
   c.close();c=make(t,w,receipt,env,bytes,ids,offsets,promoted);
   metadata(c);check(ids.size()==1);check(c.allowMeteredExact(receipt,CatalogPayloadScope.SEED));
  }
  CatalogDownloadController.State terminal=expected?CatalogDownloadController.State.SEED_COMPLETE:CatalogDownloadController.State.INVALID_SNAPSHOT;
  for(int i=0;i<300&&c.state()!=terminal;i++)c.step();
  check(c.state()==terminal&&!c.progress().ready&&promoted[0]==0&&t.restore().readable==null);
  if(checked.stream().anyMatch(x->!SEED.equals(x)))throw new AssertionError("seed-only verified unrelated cached payload");
  check(ids.stream().allMatch(SEED::equals));if(allCached)check(ids.isEmpty());else if(seed.length>CatalogPartWriter.CHUNK)check(offsets.get(1)==CatalogPartWriter.CHUNK);
  int count=ids.size();for(int i=0;i<40;i++)c.step();check(ids.size()==count&&promoted[0]==0&&t.restore().readable==null);
  if(expected){
   check(c.allowMeteredExact(receipt,CatalogPayloadScope.FULL));
   for(int i=0;i<300&&c.state()!=CatalogDownloadController.State.COMPLETE;i++)c.step();
   check(c.progress().ready&&t.restore().readable.generation==1&&promoted[0]>0);
   check(ids.subList(count,ids.size()).stream().noneMatch(SEED::equals));
  }
  c.close();
 }
 public static void main(String[] args)throws Exception{
  // Real file data optional for local proof; CI synthetic data padded to span chunks.
  byte[] valid;if(args.length==1)valid=Files.readAllBytes(Paths.get(args[0]));else{String raw=CatalogCompanionSpecTest.validSeed().toString();StringBuilder b=new StringBuilder(raw);while(b.length()<80000)b.append(' ');valid=b.toString().getBytes(StandardCharsets.UTF_8);}
  CatalogCompanionSpec.seed(new String(valid,StandardCharsets.UTF_8));run(valid,true,false);run(valid,true,true);
  JSONObject invalid=CatalogCompanionSpecTest.validSeed();invalid.remove("service_snapshot_date");run(invalid.toString().getBytes(StandardCharsets.UTF_8),false,false);
  // Independent route gate rejects other asset and over-budget requests before native chunk.
  String owner=CatalogReceiptTest.hex('a');CatalogReceipt r=CatalogReceipt.parseNative(CatalogReceiptTest.fixture(1,owner,CatalogReceiptTest.hex('b')));
  CatalogNetworkLease.Route n=new CatalogNetworkLease.Route(3,1,"192.168.1.11","192.168.1.10:9934",false);
  CatalogMeteredGate g=new CatalogMeteredGate(n,owner,true);g.adopted(r);
  g.grantPayload(g.display(n,r),n,r,CatalogPayloadScope.SEED);
  check(!g.reservePayload(n,r,"archive-extras",1)&&g.reservePayload(n,r,SEED,1)&&!g.reservePayload(n,r,SEED,1));
  check(!g.allowsPayload(n,r,SEED));g.grantPayload(g.display(n,r),n,r,CatalogPayloadScope.FULL);check(g.reservePayload(n,r,"archive-extras",100));
  // Multiple outstanding displays of the identical receipt must not authorize
  // older scope choices after a newer display or a revocation.
  CatalogMeteredGate replay=new CatalogMeteredGate(n,owner,true);replay.adopted(r);
  CatalogMeteredGate.Display staleFull=replay.display(n,r),freshSeed=replay.display(n,r);
  replay.grantPayload(freshSeed,n,r,CatalogPayloadScope.SEED);
  try{replay.grantPayload(staleFull,n,r,CatalogPayloadScope.FULL);throw new AssertionError("stale full silently upgraded seed");}catch(IOException expected){}
  check(!replay.reservePayload(n,r,"archive-extras",1));
  CatalogMeteredGate.Display revoked=replay.display(n,r);replay.revokePayload();
  try{replay.grantPayload(revoked,n,r,CatalogPayloadScope.FULL);throw new AssertionError("revoked display replay");}catch(IOException expected){}
  check(!replay.allowsPayload(n,r,SEED));
  CatalogMeteredGate.Display stalePayload=replay.display(n,r);
  replay.grantMetadata(replay.display(n,r),n);
  try{replay.grantPayload(stalePayload,n,r,CatalogPayloadScope.FULL);throw new AssertionError("metadata reactivated payload");}catch(IOException expected){}
  check(replay.consumeMetadata(n,r)&&!replay.consumeMetadata(n,r)&&!replay.allowsPayload(n,r,SEED));
  replay.grantMetadata(replay.display(n,r),n);replay.revokePayload();
  check(!replay.consumeMetadata(n,r)&&!replay.allowsPayload(n,r,SEED));
  replay.grantPayload(replay.display(n,r),n,r,CatalogPayloadScope.SEED);
  replay.adopted(r);check(replay.reservePayload(n,r,SEED,1)); // same signed receipt rotation
  try{CatalogPayloadScope.parse("ALL");throw new AssertionError();}catch(IOException expected){}
  System.out.println("PASS seed-only exact scope, resume, no full promotion, semantic rejection, no other payload, independent route budget and later explicit full grant");
 }
}
