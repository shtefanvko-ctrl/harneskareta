package org.microcore.genesis.lab;
import java.io.*;import java.nio.file.*;import java.nio.charset.StandardCharsets;import java.util.*;
/** Separate metadata approval must never reuse an old payload grant after a corrupt partial. */
final class CatalogMetadataRevocationTest{
 static void yes(boolean b,String why){if(!b)throw new AssertionError(why);}
 public static void main(String[] args)throws Exception{
  String owner=CatalogReceiptTest.hex('a'),digest=CatalogReceiptTest.hex('b');
  String wire=CatalogReceiptTest.fixture(1,owner,digest);CatalogReceipt receipt=CatalogReceipt.parseNative(wire);
  CatalogTrustStore.Envelope env=new CatalogTrustStore.Envelope(wire.getBytes(StandardCharsets.US_ASCII),new byte[64]);
  Path root=Files.createTempDirectory("metadata-only-revocation");
  CatalogTrustStore trust=new CatalogTrustStore(root.resolve("trust"),owner,(raw,sig,o,prev)->CatalogReceipt.parseNative(new String(raw,StandardCharsets.US_ASCII)),CatalogPartWriter.FSYNC);
  // Correct-sized but proven corrupt completed part forces RETRY without the
  // transport-closing catch. Explicit replacement metadata must close it.
  CatalogPartWriter w=new CatalogPartWriter(root.resolve("assets"),(p,e)->{try{
   byte[] bytes=Files.readAllBytes(p);if(bytes.length!=e.size)return 0;for(byte b:bytes)if(b!=7)return 0;return 1;
  }catch(IOException x){return -1;}},CatalogPartWriter.FSYNC);
  int[] manifests={0},chunks={0},closed={0};
  CatalogDownloadController c=new CatalogDownloadController(trust,w,()->CatalogDownloadController.Network.UNMETERED,()->new CatalogDownloadController.Transport(){
   public CatalogTrustStore.Envelope manifest(){manifests[0]++;return env;}
   public byte[] chunk(long g,CatalogReceipt.Entry e,long off,int len){chunks[0]++;return new byte[len];}
   public void close(){closed[0]++;}
  },r->true,()->Long.MAX_VALUE);
  c.requireExplicitConsent();c.allowMeteredMetadata();yes(c.step()==CatalogDownloadController.State.MANIFEST,"initial metadata");
  yes(c.allowMeteredExact(receipt),"payload grant");
  for(int i=0;i<50&&c.state()!=CatalogDownloadController.State.RETRY;i++)c.step();
  yes(c.state()==CatalogDownloadController.State.RETRY&&chunks[0]==1&&closed[0]==0,"reproduce retry with open transport");
  c.allowMeteredMetadata();
  for(int i=0;i<50&&c.state()!=CatalogDownloadController.State.MANIFEST;i++)c.step();
  yes(chunks[0]==1,"metadata-only command sent payload under stale consent");
  yes(manifests[0]==2&&closed[0]>=1&&c.state()==CatalogDownloadController.State.MANIFEST,"fresh metadata after close");
  for(int i=0;i<50;i++)c.step();
  yes(chunks[0]==1&&c.state()==CatalogDownloadController.State.WAIT_NETWORK_CONSENT,"no payload on fresh metadata alone");
  c.close();
  CatalogNetworkLease.Route route=new CatalogNetworkLease.Route(3,1,"192.168.1.11","192.168.1.10:9934",false);
  CatalogMeteredGate g=new CatalogMeteredGate(route,owner,true);g.adopted(receipt);g.grantPayload(g.display(route,receipt),route,receipt);
  yes(g.allowsPayload(route,receipt),"gate approved payload");
  g.grantMetadata(g.display(route,receipt),route);
  yes(!g.allowsPayload(route,receipt)&&g.consumeMetadata(route,receipt)&&!g.consumeMetadata(route,receipt),"metadata revokes previous payload, one-shot only");
  System.out.println("PASS actual writer corrupt-part RETRY with open transport, fresh metadata no payload; independent route gate revokes prior grant");
 }
}
