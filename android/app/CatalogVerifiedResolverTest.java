package org.microcore.genesis.lab;
import java.nio.file.*;import java.nio.charset.StandardCharsets;import java.util.*;
final class CatalogVerifiedResolverTest{
 static void check(boolean b){if(!b)throw new AssertionError();}
 public static void main(String[] args)throws Exception{
  Path root=Files.createTempDirectory("catalog-resolver");String a=CatalogReceiptTest.hex('a'),b=CatalogReceiptTest.hex('b'),c=CatalogReceiptTest.hex('c');
  CatalogTrustStore.Verify v=(raw,sig,owner,prev)->CatalogReceipt.parseNative(new String(raw,StandardCharsets.US_ASCII));
  CatalogTrustStore t=new CatalogTrustStore(root,a,v,CatalogPartWriter.FSYNC);
  CatalogTrustStore.Envelope old=new CatalogTrustStore.Envelope(CatalogReceiptTest.fixture(1,a,b).getBytes(StandardCharsets.US_ASCII),new byte[64]);
  CatalogReceipt first=t.adopt(old).highest;t.promote(first,r->true);
  String wire=CatalogReceiptTest.fixture(2,a,c).replace("off-mobile-barcode-shard-01|1|100|"+b,"off-mobile-barcode-shard-01|1|100|"+c);
  CatalogTrustStore.View view=t.adopt(new CatalogTrustStore.Envelope(wire.getBytes(StandardCharsets.US_ASCII),new byte[64]));
  Set<String> missing=new HashSet<>(Arrays.asList(c));
  CatalogVerifiedResolver resolver=new CatalogVerifiedResolver(e->missing.contains(e.digest)?null:root.resolve(e.spec.id).resolve(e.basename()+".ready"));
  CatalogVerifiedResolver.Result r=resolver.resolve("off-mobile-barcode-shard-01",view);
  check(r.state==CatalogVerifiedResolver.State.PREVIOUS&&r.files.size()==5&&r.generation==1&&!resolver.allReadable(view.highest));
  missing.clear();r=resolver.resolve("off-attribution",view);check(r.state==CatalogVerifiedResolver.State.CURRENT&&r.generation==2);
  check(resolver.allReadable(view.highest));
  missing.add(b);r=resolver.resolve("off-attribution",view);check(r.state==CatalogVerifiedResolver.State.UNAVAILABLE&&r.files.isEmpty());
  System.out.println("Family resolver fixture: current, previous complete group, incomplete unavailable, no mixed generation PASS");
 }
}
