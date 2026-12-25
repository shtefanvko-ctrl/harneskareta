package org.microcore.genesis.lab;
import java.io.*;import java.nio.file.*;import java.nio.charset.StandardCharsets;import java.util.*;
final class CatalogObdScopeTest{
 static void check(boolean b){if(!b)throw new AssertionError();}
 static final CatalogPayloadScope OBD=CatalogPayloadScope.OBD;
 static void run(boolean allCached,boolean semanticallyValid)throws Exception{
  String owner=CatalogReceiptTest.hex('a');Map<String,byte[]> contents=new LinkedHashMap<>();
  for(CatalogDatasetSpec spec:CatalogDatasetSpec.ALL.values())contents.put(spec.id,new byte[(int)spec.min]);
  contents.put(OBD.OBD_ID,new byte[90000]);contents.put("obdex-attribution","Attribution".getBytes(StandardCharsets.UTF_8));contents.put("obdex-license-data","License".getBytes(StandardCharsets.UTF_8));
  String wire=CatalogSemanticGateFixTest.receipt(1,owner,CatalogReceiptTest.hex('b'),contents);
  CatalogReceipt r=CatalogReceipt.parseNative(wire);CatalogTrustStore.Envelope env=CatalogSemanticGateFixTest.envelope(wire);
  Path root=Files.createTempDirectory("catalog-obd-scope");Set<String> checked=new HashSet<>();
  CatalogTrustStore t=new CatalogTrustStore(root.resolve("trust"),owner,(raw,sig,o,prev)->CatalogReceipt.parseNative(new String(raw,StandardCharsets.US_ASCII)),CatalogPartWriter.FSYNC);
  CatalogPartWriter w=new CatalogPartWriter(root.resolve("cache"),(p,e)->{checked.add(e.spec.id);try{return Files.size(p)==e.size&&CatalogSemanticGateFixTest.hash(Files.readAllBytes(p)).equals(e.digest)?1:0;}catch(Exception ex){return -1;}},CatalogPartWriter.FSYNC);
  if(allCached){t.adopt(env);for(CatalogReceipt.Entry e:r.entries.values()){
   byte[] b=contents.get(e.spec.id);for(int off=0;off<b.length;off+=CatalogPartWriter.CHUNK)w.append(e,off,Arrays.copyOfRange(b,off,Math.min(b.length,off+CatalogPartWriter.CHUNK)));check(w.publish(e));}}
  List<String> requests=new ArrayList<>();int[] promoted={0},semantic={0};
  CatalogVerifiedResolver resolver=new CatalogVerifiedResolver(w::readable);
  CatalogDownloadController c=new CatalogDownloadController(t,w,()->CatalogDownloadController.Network.UNMETERED,()->new CatalogDownloadController.Transport(){
   public CatalogTrustStore.Envelope manifest(){return env;}
   public byte[] chunk(long g,CatalogReceipt.Entry e,long off,int len){check(g==r.generation);requests.add(e.spec.id);return Arrays.copyOfRange(contents.get(e.spec.id),(int)off,(int)off+len);}
   public void close(){}
  },x->{promoted[0]++;return resolver.allReadable(x);},()->Long.MAX_VALUE);
  c.requireExplicitConsent();c.partialVerifier(OBD,x->{semantic[0]++;CatalogVerifiedResolver.Result f=resolver.exactFamily(OBD.OBD_ID,x);check(f.state!=CatalogVerifiedResolver.State.UNAVAILABLE&&f.files.keySet().equals(new HashSet<>(OBD.members())));return semanticallyValid;});
  checked.clear();CatalogSeedScopeTest.metadata(c);check(checked.isEmpty()&&requests.isEmpty());check(c.allowMeteredExact(r,OBD));check(c.progress().grantRemainingBytes==OBD.bytes(r));
  CatalogDownloadController.State terminal=semanticallyValid?CatalogDownloadController.State.OBD_COMPLETE:CatalogDownloadController.State.INVALID_SNAPSHOT;
  for(int i=0;i<300&&c.state()!=terminal;i++)c.step();
  check(c.state()==terminal&&!c.progress().ready&&semantic[0]==1&&promoted[0]==0&&t.restore().readable==null);
  CatalogProgress scoped=c.progress();check(scoped.scope==OBD&&scoped.scopeTotalBytes==OBD.bytes(r)&&scoped.scopeVerifiedBytes==scoped.scopeTotalBytes&&scoped.scopePercent==100&&scoped.percent<100&&!scoped.ready);
  check(scoped.scopeReusedBytes==(allCached?scoped.scopeTotalBytes:0));
  check(checked.stream().allMatch(OBD::permits)&&requests.stream().allMatch(OBD::permits));
  if(allCached)check(requests.isEmpty());else check(new HashSet<>(requests).equals(new HashSet<>(OBD.members())));
  int count=requests.size();for(int i=0;i<40;i++)c.step();check(requests.size()==count&&promoted[0]==0);
  if(semanticallyValid){check(c.allowMeteredExact(r,CatalogPayloadScope.FULL));for(int i=0;i<300&&c.state()!=CatalogDownloadController.State.COMPLETE;i++)c.step();check(c.progress().ready&&promoted[0]>0&&requests.subList(count,requests.size()).stream().noneMatch(OBD::permits));}
  c.close();
  CatalogNetworkLease.Route n=new CatalogNetworkLease.Route(3,1,"192.168.1.11","192.168.1.10:9934",false);
  CatalogMeteredGate g=new CatalogMeteredGate(n,owner,true);g.adopted(r);g.grantPayload(g.display(n,r),n,r,OBD);
  check(!g.reservePayload(n,r,CatalogPayloadScope.SEED_ID,1));
  for(String id:OBD.members()){long bytes=r.entries.get(id).size;while(bytes>0){int k=(int)Math.min(bytes,CatalogPartWriter.CHUNK);check(g.reservePayload(n,r,id,k));bytes-=k;}}
  check(!g.reservePayload(n,r,OBD.OBD_ID,1));
  CatalogMeteredGate legacy=new CatalogMeteredGate(n,owner,false);legacy.adopted(r);try{legacy.grantPayload(legacy.display(n,r),n,r,OBD);throw new AssertionError("legacy partial grant");}catch(IOException expected){}
  CatalogTransferUiPolicy ui=new CatalogTransferUiPolicy();ui.pause();ui.startPayload(1,r.digest,OBD.bytes(r),true,OBD);
  check(ui.progress(new CatalogProgress(CatalogDownloadController.State.OBD_COMPLETE,1,0,OBD.bytes(r),CatalogPayloadScope.FULL.bytes(r)))==CatalogTransferUiPolicy.Next.OBD_READY);
  ui.startPayload(1,r.digest,OBD.bytes(r),true,CatalogPayloadScope.SEED);
  check(ui.progress(new CatalogProgress(CatalogDownloadController.State.OBD_COMPLETE,1,0,OBD.bytes(r),CatalogPayloadScope.FULL.bytes(r)))==CatalogTransferUiPolicy.Next.STOP);
 }
 public static void main(String[] args)throws Exception{
  check(OBD.members().equals(CatalogDatasetSpec.family(OBD.OBD_ID))&&OBD.members().size()==3&&CatalogPayloadScope.parse("OBD")==OBD);
  run(false,true);run(true,true);run(false,false);
  System.out.println("PASS OBD-only exact three-asset family, scope budget, semantic failure, no unrelated payload/cache hashing or global promotion, explicit full reuse and UI scope isolation");
 }
}
