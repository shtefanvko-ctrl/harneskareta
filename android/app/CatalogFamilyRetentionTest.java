package org.microcore.genesis.lab;
import java.io.*;import java.nio.file.*;import java.nio.charset.StandardCharsets;import java.util.*;
/** Fixed two-scope journal and previous full fallback; synthetic signed receipt fixture. */
final class CatalogFamilyRetentionTest{
 static void check(boolean b,String msg){if(!b)throw new AssertionError(msg);}
 static CatalogTrustStore.Envelope env(long g,String owner,char d,String seed,String obd){
  String wire=CatalogReceiptTest.fixture(g,owner,CatalogReceiptTest.hex(d))
   .replace("kareta-offline-seed|1|1|"+CatalogReceiptTest.hex('b'),"kareta-offline-seed|1|1|"+seed)
   .replace("obdex-attribution|1|1|"+CatalogReceiptTest.hex('b'),"obdex-attribution|1|1|"+obd);
  return new CatalogTrustStore.Envelope(wire.getBytes(StandardCharsets.US_ASCII),new byte[64]);
 }
 interface Operation{void run()throws Exception;}
 static void refuse(Operation o)throws Exception{boolean denied=false;try{o.run();}catch(IOException e){denied=true;}check(denied,"expected refusal");}
 static CatalogVerifiedResolver.Result resolve(CatalogTrustStore t,CatalogVerifiedResolver r,String id)throws Exception{return r.resolve(id,t.restore());}
 public static void main(String[] args)throws Exception{
  String owner=CatalogReceiptTest.hex('a'),b=CatalogReceiptTest.hex('b'),c=CatalogReceiptTest.hex('c'),d=CatalogReceiptTest.hex('d');
  Path root=Files.createTempDirectory("catalog-family-retain");int[] count={0},failAt={-1};
  try{
   CatalogTrustStore.Verify verify=(raw,sig,o,prev)->{if(sig[0]!=0)return null;return CatalogReceipt.parseNative(new String(raw,StandardCharsets.US_ASCII));};
   CatalogPartWriter.Sync sync=p->{if(++count[0]==failAt[0])throw new IOException("sync failure");CatalogPartWriter.FSYNC.directory(p);};
   CatalogTrustStore t=new CatalogTrustStore(root,owner,verify,sync);
   CatalogReceipt first=t.adopt(env(1,owner,'b',b,b)).highest;t.promote(first,x->true);
   Path file=root.resolve("catalog-trust-v1");check(java.nio.ByteBuffer.wrap(Files.readAllBytes(file)).getInt()==0x4d434331,"v1 preserved");
   CatalogReceipt two=t.adopt(env(2,owner,'c',c,c)).highest;
   refuse(()->t.promotePartial(first,CatalogPayloadScope.OBD,x->true));
   refuse(()->t.promotePartial(two,CatalogPayloadScope.FULL,x->true));
   refuse(()->t.promotePartial(two,CatalogPayloadScope.OBD,x->false));
   check(t.restore().retained("obdex-mobile")==null,"invalid family not promoted");
   t.promotePartial(two,CatalogPayloadScope.OBD,x->true);
   check(java.nio.ByteBuffer.wrap(Files.readAllBytes(file)).getInt()==0x4d434332,"v2 atomic migration");
   CatalogReceipt three=t.adopt(env(3,owner,'d',d,d)).highest;
   t.promotePartial(three,CatalogPayloadScope.SEED,x->true);
   CatalogTrustStore restart=new CatalogTrustStore(root,owner,verify,sync);
   check(restart.restore().highest.same(three)&&restart.restore().readable.same(first),"full and high intact");
   check(restart.restore().retained("obdex-license-data").same(two)&&restart.restore().retained("kareta-offline-seed").same(three)&&restart.restore().retained("national-geo")==null,"two exact independent scopes");
   Set<String> missing=new HashSet<>();missing.add(d);
   CatalogVerifiedResolver r=new CatalogVerifiedResolver(e->missing.contains(e.digest)?null:root.resolve(e.spec.id).resolve(e.basename()));
   check(resolve(restart,r,"obdex-mobile").generation==2&&resolve(restart,r,"obdex-mobile").files.size()==3,"retain previous OBD");
   check(resolve(restart,r,"kareta-offline-seed").generation==1,"corrupt current seed falls back full");
   missing.add(c);check(resolve(restart,r,"obdex-attribution").generation==1,"corrupt retained OBD falls back full");
   missing.add(b);check(resolve(restart,r,"obdex-mobile").state==CatalogVerifiedResolver.State.UNAVAILABLE,"no mixed or partial fallback");missing.clear();
   refuse(()->restart.adopt(env(2,owner,'c',c,c)));refuse(()->restart.adopt(env(3,owner,'e',d,d)));refuse(()->restart.adopt(env(4,d,'e',d,d)));
   // Failure before atomic publication: retain previous. Failure after rename:
   // durable readback sync is retried on restart; neither highest nor other scope regresses.
   byte[] before=Files.readAllBytes(file);failAt[0]=count[0]+1;
   refuse(()->restart.promotePartial(three,CatalogPayloadScope.OBD,x->true));failAt[0]=-1;check(Arrays.equals(before,Files.readAllBytes(file)),"precommit failure unchanged");
   failAt[0]=count[0]+2;refuse(()->restart.promotePartial(three,CatalogPayloadScope.OBD,x->true));failAt[0]=-1;
   CatalogTrustStore.View v=restart.restore();check(v.highest.same(three)&&v.readable.same(first)&&v.retained("obdex-mobile").same(three)&&v.retained("kareta-offline-seed").same(three),"postrename retry");
   // Deliberately corrupt v2 record: fail closed, never treat older retained envelope as new highest.
   byte[] good=Files.readAllBytes(file),bad=good.clone();bad[bad.length-64]=1;Files.write(file,bad);refuse(restart::restore);Files.write(file,good);
   check(restart.restore().highest.same(three),"restored fixture");
   System.out.println("PASS v1→v2, independent retained OBD/seed, prior full fallback, no rollback/mix, semantic refusal, failed sync/restart, corrupt envelope refusal");
  }finally{try(java.util.stream.Stream<Path> s=Files.walk(root)){for(Path p:(Iterable<Path>)s.sorted(Comparator.reverseOrder())::iterator)Files.delete(p);}}
 }
}
