package org.microcore.genesis.lab;
import java.nio.file.*;import java.nio.file.attribute.FileTime;import java.util.*;import java.io.IOException;
final class CatalogStampVerifierTest{
 static void check(boolean b){if(!b)throw new AssertionError();}
 public static void main(String[] args)throws Exception{
  Path root=Files.createTempDirectory("catalog-stamp");Path p=root.resolve("asset.ready");byte[] content=new byte[100];Arrays.fill(content,(byte)9);Files.write(p,content);
  String h=CatalogReceiptTest.hex('b');CatalogReceipt.Entry e=CatalogReceipt.parseNative(CatalogReceiptTest.fixture(1,h,h)).entries.get("archive-extras");
  int[] hashes={0};boolean[] stampAvailable={true};
  CatalogPartWriter.Verifier full=(path,entry)->{hashes[0]++;try{return Arrays.equals(Files.readAllBytes(path),content)?1:0;}catch(IOException ex){return -1;}};
  CatalogStampVerifier.Stamp stamp=path->{if(!stampAvailable[0])return null;try{
   Map<String,Object> attrs=Files.readAttributes(path,"unix:dev,ino,size,mode,nlink,lastModifiedTime,ctime",LinkOption.NOFOLLOW_LINKS);
   return new TreeMap<>(attrs).toString();}catch(IOException ex){return null;}};
  CatalogStampVerifier verifier=new CatalogStampVerifier(full,stamp);
  check(verifier.status(p,e)==1&&verifier.status(p,e)==1&&hashes[0]==1);
  FileTime prior=Files.getLastModifiedTime(p);Thread.sleep(5);byte[] bad=content.clone();bad[0]=8;Files.write(p,bad);Files.setLastModifiedTime(p,prior);
  check(verifier.status(p,e)==0&&hashes[0]==2);
  Files.write(p,content);stampAvailable[0]=false;
  check(verifier.status(p,e)==1&&verifier.status(p,e)==1&&hashes[0]==4);
  System.out.println("Stamp cache actual Unix IO: same-length restored-mtime mutation refused; unavailable stamp rehashes PASS");
 }
}
