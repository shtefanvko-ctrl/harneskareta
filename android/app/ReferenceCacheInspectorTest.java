package org.microcore.genesis.lab;
import java.io.*;import java.nio.file.*;import java.util.*;
final class ReferenceCacheInspectorTest {
 private static File put(File dir,String base,String msg)throws Exception{
  File t=File.createTempFile("fixture",".tmp",dir);Files.write(t.toPath(),msg.getBytes("UTF-8"));
  String sha=ReferenceCacheInspector.checksum(t);File f=new File(dir,base+"-"+sha.substring(0,16)+".sqlite");if(!t.renameTo(f))throw new AssertionError("rename");return f;
 }
 public static void main(String[] args)throws Exception{
  File dir=Files.createTempDirectory("ref-cache-test").toFile();
  try{
   File current=put(dir,"national-geo","current source"),stale=put(dir,"national-geo","old source"),privateFile=put(dir,"orders","personal history");
   File deceptive=new File(dir,"national-geo-ffffffffffffffff.sqlite");Files.write(deceptive.toPath(),"not a verified asset".getBytes("UTF-8"));
   Map<String,String> map=new HashMap<>();map.put("national-geo",ReferenceCacheInspector.checksum(current));
   ReferenceCacheInspector.Inventory inv=ReferenceCacheInspector.scan(dir,map);
   if(inv.currentCount!=1||inv.unverifiedCount!=1||inv.old.size()!=1||!stale.exists()||inv.oldBytes!=stale.length())throw new AssertionError("recognise only exact old verified copies");
   long size=stale.length();if(ReferenceCacheInspector.removeConfirmed(dir,map,inv.old)!=size||stale.exists()||!current.exists()||!privateFile.exists()||!deceptive.exists())throw new AssertionError("safe deletion");
   File changed=put(dir,"national-geo","another old source");inv=ReferenceCacheInspector.scan(dir,map);Files.write(changed.toPath(),"changed".getBytes("UTF-8"));
   if(ReferenceCacheInspector.removeConfirmed(dir,map,inv.old)!=0||!changed.exists())throw new AssertionError("recheck before deleting");
   Files.write(current.toPath(),"bad current".getBytes("UTF-8"));inv=ReferenceCacheInspector.scan(dir,map);
   if(inv.currentCount!=0||inv.unverifiedCount!=3||!inv.old.isEmpty()||!current.exists())throw new AssertionError("corrupt current never gets deleted or counted verified");
   System.out.println("ReferenceCacheInspectorTest passed");
  }finally{File[] files=dir.listFiles();if(files!=null)for(File f:files)f.delete();dir.delete();}
 }
}
