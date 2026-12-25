package org.microcore.genesis.lab;
import java.io.*;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
/** Strict pilot must not transfer metadata or payload over free Wi-Fi without separate approval. */
final class CatalogExplicitAllConsentTest{
 static void check(boolean b){if(!b)throw new AssertionError();}
 interface Action{void call()throws IOException;}
 static void refused(Action a)throws IOException{try{a.call();throw new AssertionError("expected refusal");}catch(IOException expected){}}
 public static void main(String[] args)throws Exception{
  String owner=CatalogReceiptTest.hex('a'),oneDigest=CatalogReceiptTest.hex('b'),twoDigest=CatalogReceiptTest.hex('c');
  CatalogReceipt one=CatalogReceipt.parseNative(CatalogReceiptTest.fixture(1,owner,oneDigest));
  CatalogReceipt two=CatalogReceipt.parseNative(CatalogReceiptTest.fixture(2,owner,twoDigest));
  CatalogNetworkLease.Route free=new CatalogNetworkLease.Route(3,1,"192.168.1.11","192.168.1.10:9934",false);
  CatalogMeteredGate g=new CatalogMeteredGate(free,owner,true);
  check(!g.consumeMetadata(free,null));g.grantMetadata(g.display(free,null),free);
  check(g.consumeMetadata(free,null)&&!g.consumeMetadata(free,null));
  g.adopted(one);check(!g.allowsPayload(free,one)&&!g.consumeMetadata(free,one));
  g.grantPayload(g.display(free,one),free,one);check(g.allowsPayload(free,one)&&g.consumeMetadata(free,one));
  g.adopted(two);check(!g.allowsPayload(free,two)&&!g.consumeMetadata(free,two));
  // Real local trust/writer fixture with free network: strict controller separately stops
  // before factory and before payload even if transport itself would permit everything.
  Path root=Files.createTempDirectory("catalog-explicit-free");
  CatalogTrustStore.Envelope env=new CatalogTrustStore.Envelope(CatalogReceiptTest.fixture(1,owner,oneDigest).getBytes(StandardCharsets.US_ASCII),new byte[64]);
  CatalogTrustStore trust=new CatalogTrustStore(root.resolve("trust"),owner,(raw,sig,o,prev)->CatalogReceipt.parseNative(new String(raw,StandardCharsets.US_ASCII)),CatalogPartWriter.FSYNC);
  CatalogPartWriter writer=new CatalogPartWriter(root.resolve("assets"),(p,e)->{try{return Files.size(p)==e.size?1:0;}catch(IOException e2){return -1;}},CatalogPartWriter.FSYNC);
  int[] manifests={0},chunks={0};
  CatalogDownloadController ctl=new CatalogDownloadController(trust,writer,()->CatalogDownloadController.Network.UNMETERED,()->new CatalogDownloadController.Transport(){
   public CatalogTrustStore.Envelope manifest(){manifests[0]++;return env;}
   public byte[] chunk(long generation,CatalogReceipt.Entry e,long off,int n){chunks[0]++;return new byte[n];}
   public void close(){}
  },r->true,()->Long.MAX_VALUE);
  ctl.requireExplicitConsent();
  check(ctl.step()==CatalogDownloadController.State.WAIT_NETWORK_CONSENT&&manifests[0]==0);
  ctl.allowMeteredMetadata();check(ctl.step()==CatalogDownloadController.State.MANIFEST&&manifests[0]==1);
  for(int i=0;i<35;i++)ctl.step();
  check(chunks[0]==0&&ctl.state()==CatalogDownloadController.State.WAIT_NETWORK_CONSENT);
  check(!ctl.allowMeteredExact(two)&&ctl.allowMeteredExact(one));
  for(int i=0;i<40&&chunks[0]==0;i++)ctl.step();
  check(chunks[0]>0);ctl.close();
  System.out.println("PASS explicit metadata and exact verified payload on unmetered Wi-Fi at transport and controller layers; changed receipt revoked");
 }
}
