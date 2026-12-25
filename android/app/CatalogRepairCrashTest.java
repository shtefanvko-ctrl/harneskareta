package org.microcore.genesis.lab;
import java.io.*;import java.nio.file.*;import java.util.*;
final class CatalogRepairCrashTest {
 static void check(boolean b,String why){if(!b)throw new AssertionError(why);}
 public static void main(String[] args)throws Exception{
  Path root=Files.createTempDirectory("catalog-repair-crash");
  String h=CatalogReceiptTest.hex('a');
  CatalogReceipt.Entry e=CatalogReceipt.parseNative(CatalogReceiptTest.fixture(1,h,h)).entries.get("archive-extras");
  byte[] good=new byte[(int)e.size];Arrays.fill(good,(byte)42);byte[] corrupt=good.clone();corrupt[0]=99;
  Path dir=root.resolve(e.spec.id),ready=dir.resolve(e.basename()+".ready"),marker=dir.resolve(e.basename()+".ready.commit"),bad=dir.resolve(e.basename()+".corrupt");
  boolean[] fail={false};
  CatalogPartWriter.Sync sync=p->{
   if(fail[0]&&p.equals(dir)&&Files.exists(bad)&&!Files.exists(ready)){fail[0]=false;throw new IOException("crash after quarantine rename");}
   CatalogPartWriter.FSYNC.directory(p);
  };
  CatalogPartWriter.Verifier v=(p,x)->{try{return Arrays.equals(Files.readAllBytes(p),good)?1:0;}catch(IOException ex){return -1;}};
  CatalogPartWriter w=new CatalogPartWriter(root,v,sync);
  w.append(e,0,good);check(w.publish(e),"initial");
  Files.write(marker,new byte[]{1,2,3});check(w.readable(e)==null,"bad marker visible");
  check(w.recover(e)&&Arrays.equals(Files.readAllBytes(ready),good),"valid data marker repair");
  Files.write(ready,corrupt);
  fail[0]=true;boolean crashed=false;try{w.prepareDownload(e);}catch(IOException ex){crashed=true;}
  check(crashed&&!fail[0]&&!Files.exists(marker)&&!Files.exists(ready)&&Arrays.equals(Files.readAllBytes(bad),corrupt),"interrupted quarantine");
  CatalogPartWriter restart=new CatalogPartWriter(root,v,CatalogPartWriter.FSYNC);
  restart.prepareDownload(e);restart.append(e,0,good);check(restart.publish(e)&&restart.readable(e)!=null,"resume after interrupted quarantine");
  check(Arrays.equals(Files.readAllBytes(bad),corrupt),"quarantine evidence retained");
  // A second proven corrupt ready can replace only a proven corrupt quarantine.
  Files.write(ready,corrupt);restart.prepareDownload(e);restart.append(e,0,good);check(restart.publish(e),"repeat repair");
  check(restart.cleanupRepaired(e)&&!Files.exists(bad)&&restart.readable(e)!=null,"only proven bad removed after durable replacement");
  // Do not delete an unproven/valid quarantine.
  Files.write(bad,good);check(!restart.cleanupRepaired(e)&&Files.exists(bad),"valid quarantine preserved even with valid ready");
  Files.write(ready,corrupt);check(!restart.cleanupRepaired(e),"no cleanup before proven replacement");boolean denied=false;try{restart.prepareDownload(e);}catch(IOException ex){denied=true;}
  check(denied&&Arrays.equals(Files.readAllBytes(ready),corrupt)&&Arrays.equals(Files.readAllBytes(bad),good),"unproven quarantine overwritten");
  System.out.println("PASS damaged marker recovery, interrupted quarantine restart, bounded corrupt evidence, valid quarantine cannot be overwritten.");
 }
}
