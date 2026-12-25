package org.microcore.genesis.lab;
import java.io.*;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
final class CatalogPilotLifecycleTest{
 static void require(boolean b){if(!b)throw new AssertionError();}
 public static void main(String[] args)throws Exception{
  File f=Files.createTempFile("catalog-lifecycle","lock").toFile();
  int[] open={0},revoke={0};boolean[] fail={true};
  CatalogLifecycleGate.Open o=()->{open[0]++;RandomAccessFile a=new RandomAccessFile(f,"rw");return new CatalogLifecycleGate.Handle(){public FileChannel channel(){return a.getChannel();}public void close()throws IOException{a.close();}};};
  CatalogPilotRouteFlow.Authority auth=new CatalogPilotRouteFlow.Authority(){
   public byte[] challenge(){return new byte[104];}
   public String accept(byte[] b){return null;}
   public void requireApproved(String r){}
   public void revoke(){revoke[0]++;}
  };
  CatalogLifecycleGate.Lease l=CatalogLifecycleGate.tryAcquire(o);
  CatalogPilotLifecycle pilot=new CatalogPilotLifecycle(l,new CatalogPilotRouteFlow(auth,()->{if(fail[0])throw new IOException("worker shutdown ambiguous");}));
  try{pilot.close();throw new AssertionError("close accepted");}catch(IOException good){}
  require(revoke[0]==1);l.requireHeld();
  try{CatalogLifecycleGate.tryAcquire(o);throw new AssertionError("reused");}catch(IOException good){}
  require(open[0]==1);fail[0]=false;
  try{pilot.close();throw new AssertionError("poison revived");}catch(IOException good){}
  l.requireHeld(); // fixture only: production keeps lease to process exit
  l.close();f.delete();
  System.out.println("PASS uncertain worker shutdown retains lifecycle lock and forbids reopening");
 }
}
