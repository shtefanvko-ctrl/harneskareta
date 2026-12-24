package org.microcore.genesis.lab;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothSocket;
import java.io.*;
import java.net.SocketTimeoutException;
import java.util.UUID;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;

/** Owns one paired classic SPP adapter. All blocking work belongs on a worker, not the UI. */
final class ElmBluetooth implements AutoCloseable {
 private static final UUID SPP=UUID.fromString("00001101-0000-1000-8000-00805f9b34fb");
 private static final ScheduledExecutorService TIMER=Executors.newSingleThreadScheduledExecutor();
 private final BluetoothSocket socket;
 private final AtomicBoolean closed=new AtomicBoolean(false);
 private final Object closeLock=new Object();
 private boolean released;
 private volatile boolean timedOut;
 private InputStream in;private OutputStream out;
 ElmBluetooth(BluetoothDevice device)throws IOException{
  if(device==null||device.getBondState()!=BluetoothDevice.BOND_BONDED)throw new IOException("Adapter not paired");
  socket=device.createRfcommSocketToServiceRecord(SPP);
 }
 private interface IO<T>{T run()throws IOException;}
 /** Watchdog must close the socket without waiting for the blocking call's monitor. */
 private <T>T deadline(long millis,IO<T> task)throws IOException{
  if(closed.get())throw new IOException("Adapter closed");
  timedOut=false;
  final AtomicBoolean active=new AtomicBoolean(true);
  ScheduledFuture<?> alarm=TIMER.schedule(()->{
   if(active.compareAndSet(true,false)){
    timedOut=true;
    try{close();}catch(IOException ignored){}
   }
  },millis,TimeUnit.MILLISECONDS);
  try{
   T result=task.run();
   if(!active.compareAndSet(true,false)||timedOut)throw new SocketTimeoutException("ELM timeout");
   if(closed.get())throw new IOException("Adapter closed");
   return result;
  }catch(IOException e){
   if(timedOut)throw new SocketTimeoutException("ELM timeout");
   throw e;
  }finally{active.set(false);alarm.cancel(false);}
 }
 synchronized void connect()throws IOException{
  deadline(12000,()->{socket.connect();in=socket.getInputStream();out=socket.getOutputStream();return null;});
 }
 synchronized String read(ElmWire.Cmd cmd)throws IOException{
  if(in==null||out==null)throw new IOException("Not connected");
  long timeout=cmd==ElmWire.Cmd.SUPPORTED?20000:cmd==ElmWire.Cmd.RESET_ADAPTER?6000:4000;
  return deadline(timeout,()->ElmWire.exchange(in,out,cmd));
 }
 @Override public void close()throws IOException{
  synchronized(closeLock){
   if(released)return;
   closed.set(true);
   socket.close();
   released=true;
  }
 }
}
