package org.microcore.genesis.lab;
import java.io.*;import java.nio.file.*;import java.nio.charset.StandardCharsets;import java.util.*;
/** GEO is one five-file grant and one retained signed family. Native/signature/SQLite UI excluded. */
final class CatalogGeoScopeTest {
 static final CatalogPayloadScope GEO=CatalogPayloadScope.GEO;
 static void check(boolean yes,String message){if(!yes)throw new AssertionError(message);}
 // Alter a complete PNG with a legal ancillary tEXt chunk before IEND.
 // CRC/container validation alone still accepts it; known projection guard must not.
 static byte[] unknownProjection(byte[] png)throws IOException{
  byte[] type="tEXt".getBytes(StandardCharsets.US_ASCII),data="Comment\0unknown projection proof".getBytes(StandardCharsets.US_ASCII);
  java.util.zip.CRC32 crc=new java.util.zip.CRC32();crc.update(type);crc.update(data);
  ByteArrayOutputStream b=new ByteArrayOutputStream();DataOutputStream out=new DataOutputStream(b);
  out.write(png,0,png.length-12);out.writeInt(data.length);out.write(type);out.write(data);out.writeInt((int)crc.getValue());out.write(png,png.length-12,12);
  return b.toByteArray();
 }
 static CatalogReceipt parse(byte[] raw){return CatalogReceipt.parseNative(new String(raw,StandardCharsets.US_ASCII));}
 static long run(CatalogTrustStore t,CatalogPartWriter w,Map<String,byte[]> data,String wire,CatalogReceipt expected,boolean valid)throws Exception{
  long[] sent={0};int[] semantic={0},closed={0};Set<String> requests=new HashSet<>();
  CatalogVerifiedResolver resolver=new CatalogVerifiedResolver(w::readable);
  try(CatalogDownloadController c=new CatalogDownloadController(t,w,()->CatalogDownloadController.Network.UNMETERED,()->new CatalogDownloadController.Transport(){
   public CatalogTrustStore.Envelope manifest(){return CatalogSemanticGateFixTest.envelope(wire);}
   public byte[] chunk(long g,CatalogReceipt.Entry e,long off,int len){check(g==expected.generation&&GEO.permits(e.spec.id),"exact GEO grant");requests.add(e.spec.id);sent[0]+=len;return Arrays.copyOfRange(data.get(e.spec.id),(int)off,(int)off+len);}
   public void close(){closed[0]++;}
  },x->{throw new AssertionError("unapproved full promotion");},()->Long.MAX_VALUE)){
   c.requireExplicitConsent();c.partialVerifier(GEO,r->{semantic[0]++;check(t.restore().highest.same(r),"reentrant");check(resolver.exactFamily(GEO.GEO_ID,r).files.keySet().equals(new HashSet<>(GEO.members())),"exact semantic family");return valid;});
   check(c.step()==CatalogDownloadController.State.WAIT_NETWORK_CONSENT&&sent[0]==0,"no implicit payload");
   c.allowMeteredMetadata();check(c.step()==CatalogDownloadController.State.MANIFEST&&sent[0]==0,"metadata only");
   check(c.allowMeteredExact(expected,GEO)&&c.progress().grantRemainingBytes==GEO.bytes(expected),"exact consent");
   CatalogDownloadController.State end=valid?CatalogDownloadController.State.GEO_COMPLETE:CatalogDownloadController.State.INVALID_SNAPSHOT;
   for(int i=0;i<2000&&c.state()!=end;i++)c.step();
   check(c.state()==end&&semantic[0]==1&&closed[0]>0&&t.restore().readable==null,"scoped terminal");
   CatalogProgress progress=c.progress();check(progress.scope==GEO&&progress.scopePercent==100&&progress.scopeVerifiedBytes==GEO.bytes(expected)&&!progress.ready,"scoped verified not full READY");
   check(progress.scopeReusedBytes==progress.scopeTotalBytes-sent[0],"reuse exact");
   long before=sent[0];for(int k=0;k<5;k++)c.step();check(before==sent[0],"no implicit next family");
  }
  return sent[0];
 }
 public static void main(String[] args)throws Exception{
  check(GEO.members().equals(CatalogDatasetSpec.family(GEO.GEO_ID))&&GEO.members().size()==5&&CatalogPayloadScope.parse("GEO")==GEO,"five fixed dependencies");
  byte[] validUnknown=Base64.getDecoder().decode("iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAIAAACQd1PeAAAADElEQVR4nGMQUDAAAACkAGE0Zn1yAAAAAElFTkSuQmCC");
  CatalogCompanionSpec.png(validUnknown);
  check(!CatalogMapProjectionGuard.known(validUnknown),"valid PNG is not proof of map projection");
  Path root=Files.createTempDirectory("geo-scope");String owner=CatalogReceiptTest.hex('a');
  try{
   Map<String,byte[]> data=new HashMap<>();for(CatalogDatasetSpec s:CatalogDatasetSpec.ALL.values())data.put(s.id,new byte[(int)s.min]);
   if(args.length==1){for(String id:GEO.members())data.put(id,Files.readAllBytes(Paths.get(args[0]).resolve(CatalogDatasetSpec.ALL.get(id).filename)));
    CatalogCompanionSpec.boundaries(new String(data.get("kz-city-region-boundaries"),StandardCharsets.UTF_8));
    CatalogCompanionSpec.places(new String(data.get("osk-open-places"),StandardCharsets.UTF_8));
    CatalogCompanionSpec.png(data.get("osk-overview"));check(CatalogMapProjectionGuard.known(data.get("osk-overview")),"actual known map projection");
    check(!new String(data.get("osm-attribution"),StandardCharsets.UTF_8).trim().isEmpty(),"actual attribution");
   }
   else{data.put("national-geo",new byte[90000]);data.put("osm-attribution",new byte[]{1,2,3});}
   CatalogTrustStore t=new CatalogTrustStore(root.resolve("trust"),owner,(raw,sig,o,prior)->sig[0]==0?parse(raw):null,CatalogPartWriter.FSYNC);
   CatalogPartWriter w=new CatalogPartWriter(root.resolve("cache"),(p,e)->{try{return Files.size(p)==e.size&&CatalogSemanticGateFixTest.hash(Files.readAllBytes(p)).equals(e.digest)?1:0;}catch(Exception ex){return -1;}},CatalogPartWriter.FSYNC);
   String one=CatalogSemanticGateFixTest.receipt(1,owner,CatalogReceiptTest.hex('b'),data);
   CatalogReceipt r1=t.adopt(CatalogSemanticGateFixTest.envelope(one)).highest;
   t.promotePartial(r1,CatalogPayloadScope.SEED,x->true);t.promotePartial(r1,CatalogPayloadScope.OBD,x->true);
   Path file=root.resolve("trust/catalog-trust-v1");check(java.nio.ByteBuffer.wrap(Files.readAllBytes(file)).getInt()==0x4d434332,"V2 preserved until GEO success");
   String two=CatalogSemanticGateFixTest.receipt(2,owner,CatalogReceiptTest.hex('c'),data);CatalogReceipt r2=CatalogReceipt.parseNative(two);
   long bytes=run(t,w,data,two,r2,true);check(bytes==GEO.bytes(r2),"complete first GEO transfer");
   check(java.nio.ByteBuffer.wrap(Files.readAllBytes(file)).getInt()==0x4d434333,"atomic V3 migration");
   CatalogTrustStore reopened=new CatalogTrustStore(root.resolve("trust"),owner,(raw,sig,o,prior)->sig[0]==0?parse(raw):null,CatalogPartWriter.FSYNC);
   check(reopened.restore().retained("national-geo").same(r2)&&reopened.restore().retained("obdex-mobile").same(r1)&&reopened.restore().retained("kareta-offline-seed").same(r1),"three independent checkpoints");
   byte[] prior=data.get("osm-attribution"),next=Arrays.copyOf(prior,prior.length+1);next[next.length-1]=10;data.put("osm-attribution",next);
   String three=CatalogSemanticGateFixTest.receipt(3,owner,CatalogReceiptTest.hex('d'),data);CatalogReceipt r3=reopened.adopt(CatalogSemanticGateFixTest.envelope(three)).highest;
   CatalogVerifiedResolver resolver=new CatalogVerifiedResolver(w::readable);
   CatalogVerifiedResolver.Result before=resolver.resolve("national-geo",reopened.restore());
   check(before.state==CatalogVerifiedResolver.State.PREVIOUS&&before.generation==2&&before.files.size()==5,"previous complete GEO stays readable");
   check(Arrays.equals(Files.readAllBytes(before.files.get("osm-attribution")),prior),"exact prior bytes");
   check(run(reopened,w,data,three,r3,false)==next.length&&reopened.restore().retained("national-geo").same(r2),"semantic rejection preserves old GEO");
   check(run(reopened,w,data,three,r3,true)==0&&reopened.restore().retained("national-geo").same(r3),"retry cached, only valid promotion");
   check(reopened.restore().retained("obdex-mobile").same(r1)&&reopened.restore().retained("kareta-offline-seed").same(r1),"other scopes unchanged");
   CatalogNetworkLease.Route net=new CatalogNetworkLease.Route(3,1,"192.168.1.11","192.168.1.10:9934",false);
   CatalogMeteredGate gate=new CatalogMeteredGate(net,owner,true);gate.adopted(r3);gate.grantPayload(gate.display(net,r3),net,r3,GEO);
   check(!gate.reservePayload(net,r3,"obdex-mobile",1),"OBD not allowed by GEO");
   for(String id:GEO.members()){long n=r3.entries.get(id).size;while(n>0){int k=(int)Math.min(n,CatalogPartWriter.CHUNK);check(gate.reservePayload(net,r3,id,k),"budget");n-=k;}}
   check(!gate.reservePayload(net,r3,GEO.GEO_ID,1),"budget exhausted");
   CatalogTransferUiPolicy ui=new CatalogTransferUiPolicy();ui.pause();ui.startPayload(3,r3.digest,GEO.bytes(r3),true,GEO);
   check(ui.progress(new CatalogProgress(CatalogDownloadController.State.GEO_COMPLETE,3,0,GEO.bytes(r3),CatalogPayloadScope.FULL.bytes(r3)))==CatalogTransferUiPolicy.Next.GEO_READY,"GEO terminal");
   byte[] good=Files.readAllBytes(file),bad=good.clone();bad[bad.length-64]=1;Files.write(file,bad);boolean refused=false;try{reopened.restore();}catch(IOException e){refused=true;}check(refused,"corrupt GEO envelope refused");Files.write(file,good);
   ByteArrayInputStream bytesIn=new ByteArrayInputStream(good);DataInputStream in=new DataInputStream(bytesIn);in.readInt();in.readUTF();
   for(int k=0;k<4;k++){int n=in.readInt();if(n!=0)check(in.skipBytes(n+64)==n+64,"envelope skip");}
   int prefix=good.length-bytesIn.available();byte[] noGeo=Arrays.copyOf(good,prefix+4);Arrays.fill(noGeo,prefix,prefix+4,(byte)0);
   Files.write(file,noGeo);refused=false;try{reopened.restore();}catch(IOException e){refused=true;}check(refused,"V3 cannot silently drop GEO envelope");Files.write(file,good);
   if(args.length==1){
    byte[] known=data.get("osk-overview"),unknown=unknownProjection(known);
    CatalogCompanionSpec.png(unknown);
    check(!CatalogMapProjectionGuard.known(unknown),"valid PNG but unknown projection");
    data.put("osk-overview",unknown);
    String four=CatalogSemanticGateFixTest.receipt(4,owner,CatalogReceiptTest.hex('e'),data);
    CatalogReceipt r4=reopened.adopt(CatalogSemanticGateFixTest.envelope(four)).highest;
    check(run(reopened,w,data,four,r4,false)==unknown.length,"invalid projection downloaded only requested file");
    check(resolver.resolve("national-geo",reopened.restore()).generation==4,"baseline bytes-only resolver shadows prior");
    CatalogVerifiedResolver.Result safe=resolver.resolveValidated("national-geo",reopened.restore(),f->CatalogMapProjectionGuard.known(Files.readAllBytes(f.files.get("osk-overview"))));
    check(safe.state==CatalogVerifiedResolver.State.PREVIOUS&&safe.generation==3&&reopened.restore().retained("national-geo").same(r3),"semantic known-projection fallback retains prior");
    System.out.println("PASS valid CRC replacement with unknown projection rejected; prior GEO remains selected");
   }
   System.out.println("PASS GEO five files "+bytes+" B, V2→V3, retained independent families, metadata preserves previous, semantic rejection, changed companion only "+next.length+" B, no unrelated payload or full promotion, exact budget and corruption refusal.");
  }finally{try(java.util.stream.Stream<Path>s=Files.walk(root)){for(Path p:(Iterable<Path>)s.sorted(Comparator.reverseOrder())::iterator)Files.delete(p);}}
 }
}
