package org.microcore.genesis.lab;
import java.io.*;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
final class CatalogPairMutationTest{
 static void check(boolean b){if(!b)throw new AssertionError();}
 interface Action{void run()throws IOException;}
 static void reject(Action a)throws IOException{try{a.run();throw new AssertionError();}catch(IOException e){}}
 static class P implements CatalogPairMutation.Pin{
  int forgotten,recorded;boolean fail,failCleanup;
  public void forget()throws IOException{forgotten++;if(failCleanup)throw new IOException("forget");}
  public void record(String owner,String route)throws IOException{recorded++;if(fail)throw new IOException("record");}
 }
 public static void main(String[] args)throws Exception{
  File file=Files.createTempFile("catalog-pair-mutation","lock").toFile();
  CatalogLifecycleGate.Open o=()->{RandomAccessFile a=new RandomAccessFile(file,"rw");return new CatalogLifecycleGate.Handle(){public FileChannel channel(){return a.getChannel();}public void close()throws IOException{a.close();}};};
  P p=new P();int[] commits={0};CatalogPairMutation.Commit c=()->{commits[0]++;return true;};
  try(CatalogPairMutation m=new CatalogPairMutation(CatalogLifecycleGate.tryAcquire(o),p)){check(p.forgotten==1);check(!m.finishPair(true,false,"owner","route",c));check(commits[0]==0&&p.recorded==0);}
  try(CatalogPairMutation m=new CatalogPairMutation(CatalogLifecycleGate.tryAcquire(o),p)){check(m.finishManual(c));check(p.recorded==0);reject(()->m.finishPair(true,true,"owner","route",c));}
  try(CatalogPairMutation m=new CatalogPairMutation(CatalogLifecycleGate.tryAcquire(o),p)){check(m.finishPair(true,true,"owner","route",c));check(p.recorded==1);}
  try(CatalogPairMutation m=new CatalogPairMutation(CatalogLifecycleGate.tryAcquire(o),p)){check(!m.finishPair(true,true,"owner","route",()->false));check(p.recorded==1);}
  CatalogLifecycleGate.Lease lease=CatalogLifecycleGate.tryAcquire(o);CatalogPairMutation m=new CatalogPairMutation(lease,p);p.fail=true;p.failCleanup=true;
  reject(()->m.finishPair(true,true,"owner","route",c));reject(m::close);lease.requireHeld();reject(()->CatalogLifecycleGate.tryAcquire(o));lease.close();file.delete();
  System.out.println("PASS retire previous pin, stale/failed pair no record, manual never creates pin, current authenticated commit, cleanup failure retains lock");
 }
}
