package org.microcore.genesis.lab;
import java.io.IOException;
/** One held cross-process lease across pin retirement, native pairing, current
 * UI ticket check, trust commit and authenticated pin creation. No socket here. */
final class CatalogPairMutation implements AutoCloseable {
 interface Pin {void forget()throws IOException;void record(String owner,String route)throws IOException;}
 interface Commit {boolean save();}
 private static volatile CatalogPairMutation poisonedOwner;
 private final CatalogLifecycleGate.Lease lease;private final Pin pin;private boolean used,poisoned,closed;
 CatalogPairMutation(CatalogLifecycleGate.Lease lease,Pin pin)throws IOException{
  if(lease==null||pin==null)throw new IOException("pair mutation unavailable");lease.requireHeld();this.lease=lease;this.pin=pin;
  try{pin.forget();}catch(IOException|RuntimeException e){
   // Old trust was not changed; close only because no new operation was allowed.
   try{lease.close();}catch(IOException close){e.addSuppressed(close);}
   throw new IOException("old catalog pin could not be retired",e);
  }
 }
 synchronized boolean finishManual(Commit commit)throws IOException{check();used=true;return commit.save();}
 synchronized boolean finishPair(boolean nativeAccepted,boolean currentTicket,String owner,String route,Commit commit)throws IOException{
  check();used=true;if(!nativeAccepted||!currentTicket)return false;
  if(!commit.save())return false;
  try{pin.record(owner,route);return true;}
  catch(IOException|RuntimeException e){
   try{pin.forget();}catch(IOException|RuntimeException cleanup){poisoned=true;poisonedOwner=this;e.addSuppressed(cleanup);}
   throw new IOException("verified pin could not be saved",e);
  }
 }
 private void check()throws IOException{if(closed||poisoned||used)throw new IOException("pair mutation already retired");lease.requireHeld();}
 @Override public synchronized void close()throws IOException{
  if(closed)return;if(poisoned)throw new IOException("pin retirement unconfirmed; retain lifecycle lock");
  lease.close();closed=true;
 }
}
