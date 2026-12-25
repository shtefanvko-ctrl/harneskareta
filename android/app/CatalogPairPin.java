package org.microcore.genesis.lab;
import android.content.Context;
import android.system.Os;
import android.system.OsConstants;
import android.system.StructStat;
import android.system.ErrnoException;
import java.io.*;
import java.nio.charset.StandardCharsets;
/** App-private pin. Mutations only after exclusive catalog lifecycle retirement. */
final class CatalogPairPin {
 final String owner,route;
 private CatalogPairPin(String o,String r){owner=o;route=r;}
 private static File pin(Context c){return new File(c.getNoBackupFilesDir(),"catalog-paired-owner-v1");}
 private static void validate(String owner,String route)throws IOException{
  if(!CatalogDatasetSpec.digest(owner))throw new IOException("invalid verified owner");
  if(!CatalogLanRoute.parse(route).socket.equals(route))throw new IOException("invalid verified route");
 }
 private static boolean privateRegular(StructStat s){return OsConstants.S_ISREG(s.st_mode)&&(s.st_mode&07777)==0600&&s.st_uid==android.os.Process.myUid()&&s.st_nlink==1;}
 static CatalogPairPin read(Context c)throws IOException{
  final FileDescriptor fd;
  try{fd=Os.open(pin(c).getPath(),OsConstants.O_RDONLY|OsConstants.O_NOFOLLOW|OsConstants.O_NONBLOCK|OsConstants.O_CLOEXEC,0);}
  catch(ErrnoException e){if(e.errno==OsConstants.ENOENT)return null;throw new IOException("pin unavailable",e);}
  try{
   StructStat before=Os.fstat(fd);if(!privateRegular(before)||before.st_size<1||before.st_size>255)throw new IOException("invalid pin metadata");
   byte[] b=new byte[256];int n=0;while(n<b.length){int a=Os.read(fd,b,n,b.length-n);if(a==0)break;if(a<0)throw new IOException("pin read refused");n+=a;}
   StructStat after=Os.fstat(fd),named=Os.lstat(pin(c).getPath());if(n!=before.st_size||!privateRegular(after)||!privateRegular(named)||after.st_size!=n||named.st_size!=n||after.st_dev!=named.st_dev||after.st_ino!=named.st_ino||before.st_mtime!=after.st_mtime||before.st_ctime!=after.st_ctime)throw new IOException("pin changed");
   for(int i=0;i<n;i++)if((b[i]&255)>127)throw new IOException("invalid pin encoding");
   String[] pair=new String(b,0,n,StandardCharsets.US_ASCII).split("\\n",-1);if(pair.length!=2)throw new IOException("invalid pin format");
   validate(pair[0],pair[1]);return new CatalogPairPin(pair[0],pair[1]);
  }catch(ErrnoException e){throw new IOException("pin unavailable",e);}
  finally{try{Os.close(fd);}catch(ErrnoException e){throw new IOException("pin descriptor close unconfirmed",e);}}
 }
 private static void syncDir(File dir)throws IOException{
  FileDescriptor fd=null;try{fd=Os.open(dir.getPath(),OsConstants.O_RDONLY|OsConstants.O_NOFOLLOW|OsConstants.O_CLOEXEC,0);if(!OsConstants.S_ISDIR(Os.fstat(fd).st_mode))throw new IOException("not a directory");Os.fsync(fd);}
  catch(ErrnoException e){throw new IOException("pin directory sync failed",e);}
  finally{if(fd!=null)try{Os.close(fd);}catch(ErrnoException e){throw new IOException("pin directory close failed",e);}}
 }
 /** Integration must call only after successful current nativePair + lifecycle gate. */
 static void recordVerifiedPair(Context c,CatalogLifecycleGate.Lease lease,String owner,String route)throws IOException{
  lease.requireHeld();
  validate(owner,route);File target=pin(c),tmp=File.createTempFile("catalog-pin-",".tmp",target.getParentFile());
  try{
   Os.chmod(tmp.getPath(),0600);try(FileOutputStream out=new FileOutputStream(tmp)){out.write((owner+"\n"+route).getBytes(StandardCharsets.US_ASCII));out.getFD().sync();}
   Os.rename(tmp.getPath(),target.getPath());syncDir(target.getParentFile());
   CatalogPairPin actual=read(c);if(actual==null||!owner.equals(actual.owner)||!route.equals(actual.route))throw new IOException("pin readback refused");
  }catch(ErrnoException e){throw new IOException("pin commit refused",e);}
  finally{if(tmp.exists()&&!tmp.delete())throw new IOException("temporary pin cleanup refused");}
 }
 /** No arbitrary user-selected path; caller must have retired the other process. */
 static void forget(Context c,CatalogLifecycleGate.Lease lease)throws IOException{
  lease.requireHeld();
  File f=pin(c);try{if(OsConstants.S_ISDIR(Os.lstat(f.getPath()).st_mode)||!f.delete())throw new IOException("pin revoke refused");syncDir(f.getParentFile());}
  catch(ErrnoException e){if(e.errno!=OsConstants.ENOENT)throw new IOException("pin revoke failed",e);}
  if(read(c)!=null)throw new IOException("pin still present");
 }
}
