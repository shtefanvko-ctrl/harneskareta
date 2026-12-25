package org.microcore.genesis.lab;
import java.nio.file.*;import java.nio.charset.StandardCharsets;import java.io.IOException;
final class CatalogTrustStoreTest{
 static void check(boolean b){if(!b)throw new AssertionError();}
 static CatalogTrustStore.Envelope envelope(long g,String owner,String digest){
  return new CatalogTrustStore.Envelope(CatalogReceiptTest.fixture(g,owner,digest).getBytes(StandardCharsets.US_ASCII),new byte[64]);
 }
 public static void main(String[] args)throws Exception{
  String a=CatalogReceiptTest.hex('a'),b=CatalogReceiptTest.hex('b'),c=CatalogReceiptTest.hex('c');
  Path p=Files.createTempDirectory("catalog-trust"); // test-only verifier, not crypto
  CatalogTrustStore.Verify v=(raw,sig,owner,prev)->CatalogReceipt.parseNative(new String(raw,StandardCharsets.US_ASCII));
  boolean[] failSync={false};
  CatalogPartWriter.Sync sync=x->{if(failSync[0])throw new IOException("sync failed");CatalogPartWriter.FSYNC.directory(x);};
  CatalogTrustStore store=new CatalogTrustStore(p,a,v,sync);
  CatalogReceipt first=store.adopt(envelope(1,a,b)).highest;
  boolean denied=false;try{store.promote(first,r->false);}catch(IOException e){denied=true;}check(denied);
  check(store.promote(first,r->true).readable.same(first));
  CatalogReceipt next=store.adopt(envelope(2,a,c)).highest;
  CatalogTrustStore restart=new CatalogTrustStore(p,a,v,sync);check(restart.restore().readable.same(first));
  denied=false;try{restart.adopt(envelope(1,a,b));}catch(IOException e){denied=true;}check(denied);
  denied=false;try{restart.adopt(envelope(2,a,b));}catch(IOException e){denied=true;}check(denied);
  denied=false;try{restart.adopt(envelope(3,c,b));}catch(IOException e){denied=true;}check(denied);
  failSync[0]=true;denied=false;try{restart.adopt(envelope(2,a,c));}catch(IOException e){denied=true;}check(denied);
  failSync[0]=false;check(restart.adopt(envelope(2,a,c)).highest.same(next));
  check(restart.promote(next,r->true).readable.same(next));
  System.out.println("Trust journal actual IO: highest/previous, restart, wrong owner, rollback/equivocation, same-manifest failed sync retry PASS");
 }
}
