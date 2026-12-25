package org.microcore.genesis.lab;
import android.content.Context;import java.io.*;import java.nio.file.*;import java.security.MessageDigest;import java.util.*;
/** Copy only the declared original APK asset; never use a downloaded .part,
 * unverified filename or other generation as fallback. Worker only. */
final class CatalogSealedArchive{
 private static boolean verified(File f,long size,String sha)throws Exception{
  if(!Files.isRegularFile(f.toPath(),LinkOption.NOFOLLOW_LINKS)||f.length()!=size)return false;
  MessageDigest h=MessageDigest.getInstance("SHA-256");long count=0;
  try(InputStream in=Files.newInputStream(f.toPath(),StandardOpenOption.READ,LinkOption.NOFOLLOW_LINKS)){
   byte[] b=new byte[65536];for(int n;(n=in.read(b))!=-1;){count+=n;if(count>size)return false;h.update(b,0,n);}
  }
  StringBuilder hex=new StringBuilder();for(byte x:h.digest())hex.append(String.format(Locale.ROOT,"%02x",x&255));
  return count==size&&sha.equals(hex.toString());
 }
 static File open(Context app,String id,long size,String sha)throws Exception{
  CatalogDatasetSpec spec=CatalogDatasetSpec.ALL.get(id);
  if(spec==null||!spec.database||size<spec.min||size>spec.max||!CatalogDatasetSpec.digest(sha))throw new IOException("archive descriptor");
  // The bridge must select the complete bundled family first.
  File file=new File(app.getFilesDir(),id+"-"+sha.substring(0,16)+".sqlite");
  if(verified(file,size,sha))return file;
  if(app.getFilesDir().getUsableSpace()<size+8L*1024*1024)throw new IOException("storage");
  File tmp=File.createTempFile(id,".tmp",app.getFilesDir());
  try{
   try(InputStream in=app.getAssets().open(spec.filename);FileOutputStream out=new FileOutputStream(tmp)){
    byte[] b=new byte[65536];long count=0;for(int n;(n=in.read(b))!=-1;){count+=n;if(count>size)throw new IOException("archive size");out.write(b,0,n);}if(count!=size)throw new IOException("archive size");out.getFD().sync();
   }
   if(!verified(tmp,size,sha)||!tmp.renameTo(file)||!verified(file,size,sha))throw new IOException("archive verification");
   return file;
  }finally{if(tmp.exists())tmp.delete();}
 }
}
