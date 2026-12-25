package org.microcore.genesis.lab;
import android.content.Context;
import android.system.Os;
import android.system.OsConstants;
import android.system.StructStat;
import android.system.ErrnoException;
import java.io.*;
import java.nio.channels.FileChannel;
/** App-private shared lock, no externally supplied path and no lock-file removal. */
final class CatalogAndroidLifecycle {
 static CatalogLifecycleGate.Lease tryAcquire(Context c)throws IOException{
  final File file=new File(c.getNoBackupFilesDir(),"catalog-lifecycle-v1.lock");
  return CatalogLifecycleGate.tryAcquire(()->{
   final FileDescriptor fd;
   try{fd=Os.open(file.getPath(),OsConstants.O_RDWR|OsConstants.O_CREAT|OsConstants.O_NOFOLLOW|OsConstants.O_NONBLOCK|OsConstants.O_CLOEXEC,0600);}
   catch(ErrnoException e){throw new IOException("catalog lock unavailable",e);}
   try{
    StructStat s=Os.fstat(fd);
    if(!OsConstants.S_ISREG(s.st_mode)||s.st_uid!=android.os.Process.myUid()||s.st_nlink!=1||(s.st_mode&07777)!=0600||s.st_size!=0)throw new IOException("catalog lock metadata rejected");
    final FileOutputStream out=new FileOutputStream(fd);
    return new CatalogLifecycleGate.Handle(){
     public FileChannel channel(){return out.getChannel();}
     public void close()throws IOException{
      IOException failure=null;try{out.close();}catch(IOException e){failure=e;}
      // Android may not own externally supplied FD; close only if still valid.
      if(fd.valid())try{Os.close(fd);}catch(ErrnoException e){if(failure==null)failure=new IOException("lock descriptor close",e);else failure.addSuppressed(e);}
      if(failure!=null)throw failure;
     }
    };
   }catch(IOException|ErrnoException|RuntimeException e){
    try{Os.close(fd);}catch(ErrnoException ignored){}
    throw new IOException("catalog lock rejected",e);
   }
  });
 }
}
