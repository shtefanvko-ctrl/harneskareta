package org.microcore.genesis.lab;
import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
/** All processes share one protected lock file, never unlink or replace it.
 * The only permitted open/close path for the file. No same-process second
 * descriptor (on POSIX closing it may release the first process's lock).
 */
final class CatalogLifecycleGate {
 interface Handle extends AutoCloseable {FileChannel channel();void close()throws IOException;}
 interface Open {Handle open()throws IOException;}
 private static boolean busy,poisoned;
 private CatalogLifecycleGate(){}
 static synchronized Lease tryAcquire(Open open)throws IOException {
  if(busy||poisoned)throw new IOException("catalog lifecycle busy or poisoned");
  busy=true;Handle handle=null;
  try{
   handle=open.open();FileLock lock=handle.channel().tryLock();
   if(lock==null)throw new IOException("catalog lifecycle busy in another process");
   return new Lease(handle,lock);
  }catch(IOException|RuntimeException e){
   if(handle!=null)try{handle.close();}catch(IOException|RuntimeException x){poisoned=true;e.addSuppressed(x);}
   busy=false;throw new IOException("catalog lifecycle unavailable",e);
  }
 }
 static final class Lease implements AutoCloseable{
  private final Handle handle;private final FileLock lock;private boolean closed;
  private Lease(Handle h,FileLock l){handle=h;lock=l;}
  synchronized void requireHeld()throws IOException{if(closed||!lock.isValid())throw new IOException("catalog lifecycle lease lost");}
  @Override public void close()throws IOException{
   synchronized(CatalogLifecycleGate.class){synchronized(this){
    if(closed)return;closed=true;
    IOException failure=null;
    try{lock.release();}catch(IOException|RuntimeException e){failure=new IOException("catalog lifecycle release refused",e);}
    try{handle.close();}catch(IOException|RuntimeException e){if(failure==null)failure=new IOException("catalog lifecycle close refused",e);else failure.addSuppressed(e);}
    if(failure!=null)poisoned=true;busy=false;if(failure!=null)throw failure;
   }}
  }
 }
}
