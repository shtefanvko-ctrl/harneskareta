package org.microcore.genesis.lab;
import java.io.*;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
final class CatalogLifecycleGateTest{
 static int opens;
 static CatalogLifecycleGate.Lease acquire(File f)throws IOException{
  return CatalogLifecycleGate.tryAcquire(()->{opens++;RandomAccessFile a=new RandomAccessFile(f,"rw");return new CatalogLifecycleGate.Handle(){public FileChannel channel(){return a.getChannel();}public void close()throws IOException{a.close();}};});
 }
 static void require(boolean b){if(!b)throw new AssertionError();}
 static int child(File f)throws Exception{
  return new ProcessBuilder(new File(System.getProperty("java.home"),"bin/java").getPath(),"-cp",System.getProperty("java.class.path"),CatalogLifecycleGateTest.class.getName(),f.getPath()).inheritIO().start().waitFor();
 }
 public static void main(String[] args)throws Exception{
  if(args.length==1){try(CatalogLifecycleGate.Lease l=acquire(new File(args[0]))){l.requireHeld();System.exit(0);}catch(IOException e){System.exit(3);}return;}
  File f=Files.createTempFile("catalog-lifecycle-test","lock").toFile();
  try{
   try(CatalogLifecycleGate.Lease l=acquire(f)){
    try{acquire(f);throw new AssertionError("same process reopened");}catch(IOException good){}
    require(opens==1);require(child(f)==3);l.requireHeld();
   }
   require(child(f)==0);
   try(CatalogLifecycleGate.Lease l=acquire(f)){require(opens==2);l.requireHeld();}
   CatalogLifecycleGate.Lease poison=CatalogLifecycleGate.tryAcquire(()->{RandomAccessFile a=new RandomAccessFile(f,"rw");return new CatalogLifecycleGate.Handle(){public FileChannel channel(){return a.getChannel();}public void close()throws IOException{a.close();throw new IOException("unknown shutdown");}};});
   try{poison.close();throw new AssertionError("unverified close");}catch(IOException good){}
   int before=opens;try{acquire(f);throw new AssertionError("poison reused");}catch(IOException good){}require(before==opens);
   System.out.println("PASS actual independent JVM file lock, no same process second descriptor, reacquisition after release, ambiguous close poisons process");
  }finally{f.delete();}
 }
}
