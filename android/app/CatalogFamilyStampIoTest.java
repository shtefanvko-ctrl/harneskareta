package org.microcore.genesis.lab;
import java.nio.file.*;import java.nio.file.attribute.*;import java.util.*;import java.io.*;
/** Independent protected-file approximation on Linux; not native Android stamp. */
final class CatalogFamilyStampIoTest{
 static void check(boolean b,String m){if(!b)throw new AssertionError(m);}
 static String stamp(Path p){
  try{Map<String,Object> a=Files.readAttributes(p,"unix:dev,ino,size,mode,nlink,lastModifiedTime,ctime",LinkOption.NOFOLLOW_LINKS);
   if(!Files.isRegularFile(p,LinkOption.NOFOLLOW_LINKS)||((Number)a.get("nlink")).intValue()!=1||(((Number)a.get("mode")).intValue()&0022)!=0)return null;
   return a.toString();
  }catch(IOException|RuntimeException e){return null;}
 }
 public static void main(String[] args)throws Exception{
  Path dir=Files.createTempDirectory("catalog-family-stamp-qa");
  try{
   Map<String,Path> files=new LinkedHashMap<>();
   for(String id:CatalogDatasetSpec.family("off-attribution")){Path p=dir.resolve(id+".ready");Files.write(p,new byte[]{1,2,3,4});files.put(id,p);}
   CatalogVerifiedResolver.Result r=new CatalogVerifiedResolver.Result(CatalogVerifiedResolver.State.CURRENT,1,CatalogReceiptTest.hex('a'),CatalogReceiptTest.hex('b'),files);
   CatalogFamilyStampCache gate=new CatalogFamilyStampCache(CatalogFamilyStampIoTest::stamp);
   int[] runs={0};
   CatalogFamilyStampCache.Verify verify=f->{runs[0]++;for(Path p:f.files.values())if(!Arrays.equals(Files.readAllBytes(p),new byte[]{1,2,3,4}))return false;return true;};
   check(gate.verify("off-attribution",r,verify)&&runs[0]==1,"initial");
   check(gate.verify("off-mobile-barcode-shards",r,verify)&&runs[0]==1,"unnecessary revalidation");
   Path p=files.get("off-mobile-barcode-shard-02");FileTime m=Files.getLastModifiedTime(p);String before=stamp(p);
   Thread.sleep(2);Files.write(p,new byte[]{4,3,2,1});Files.setLastModifiedTime(p,m);
   check(!Objects.equals(before,stamp(p)),"same-size restored-mtime change was hidden");
   check(!gate.verify("off-attribution",r,verify)&&runs[0]==2,"corrupt reused");
   Files.delete(p);Files.write(p,new byte[]{1,2,3,4});Files.setLastModifiedTime(p,m);
   check(gate.verify("off-attribution",r,verify)&&runs[0]==3,"replacement did not revalidate");
   check(gate.verify("off-attribution",r,verify)&&runs[0]==3,"stable result not cached");
   Files.createLink(dir.resolve("alias"),p);
   check(stamp(p)==null,"hardlink insufficiently rejected");
   gate.verify("off-attribution",r,verify); // no-cache slow semantic only; signed bridge must separately refuse absent stamp.
   int beforeRuns=runs[0];gate.verify("off-attribution",r,verify);
   check(runs[0]==beforeRuns+1,"missing stamp reused success");
   System.out.println("PASS actual Linux file IO: same-size restored-mtime corruption rejected, replacement reverified, hardlink unavailable no cache; stable family semantic calls 1 instead of 2");
  }finally{try(java.util.stream.Stream<Path> stream=Files.walk(dir)){for(Path p:(Iterable<Path>)stream.sorted(Comparator.reverseOrder())::iterator)Files.delete(p);}}
 }
}
