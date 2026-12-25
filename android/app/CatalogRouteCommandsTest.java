package org.microcore.genesis.lab;
import java.io.*;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.util.Arrays;
final class CatalogRouteCommandsTest {
 interface Action{void go()throws IOException;}
 static void reject(Action a)throws IOException{try{a.go();throw new AssertionError("accepted");}catch(IOException e){}}
 static void check(boolean v){if(!v)throw new AssertionError();}
 static byte[] signed(byte[] c){byte[] b=Arrays.copyOf(c,176);byte[] magic={77,67,82,71,82,49,0,0};System.arraycopy(magic,0,b,0,8);b[104]=(byte)192;b[105]=(byte)168;b[106]=1;b[107]=2;b[108]=38;b[109]=(byte)206;b[111]=60;return b;}
 public static void main(String[] args)throws Exception{
  File file=Files.createTempFile("catalog-command","lock").toFile();
  int[] opened={0},begun={0},accepted={0};boolean[] fail={false};
  CatalogRouteCommands r=new CatalogRouteCommands(()->{
   CatalogLifecycleGate.Lease lease=CatalogLifecycleGate.tryAcquire(()->{opened[0]++;RandomAccessFile a=new RandomAccessFile(file,"rw");return new CatalogLifecycleGate.Handle(){public FileChannel channel(){return a.getChannel();}public void close()throws IOException{a.close();}};});
   CatalogPilotRouteFlow.Authority authority=new CatalogPilotRouteFlow.Authority(){
    boolean active;public byte[] challenge(){byte[] b=new byte[104];b[8]=(byte)++begun[0];return b;}
    public String accept(byte[] b){accepted[0]++;active=true;return "192.168.1.2:9934";}
    public void requireApproved(String s)throws IOException{if(!active)throw new IOException();}
    public void revoke(){active=false;}
   };
   return new CatalogPilotLifecycle(lease,new CatalogPilotRouteFlow(authority,()->{if(fail[0])throw new IOException("uncertain");}));
  });
  Object old=new Object(),current=new Object();
  CatalogRouteCommands.Request first=r.begin(old);reject(()->r.begin(current));reject(()->r.confirm(current,first.epoch));check(accepted[0]==0);
  r.review(old,first.epoch,signed(first.challenge));check(accepted[0]==0);r.confirm(old,first.epoch);check(accepted[0]==1);
  r.cancel(old,first.epoch);CatalogRouteCommands.Request second=r.begin(current);check(second.epoch>first.epoch&&opened[0]==2);
  r.disconnected(old);reject(()->r.cancel(old,first.epoch));reject(()->r.confirm(current,first.epoch));
  r.review(current,second.epoch,signed(second.challenge));r.confirm(current,second.epoch);check(accepted[0]==2);
  fail[0]=true;reject(()->r.cancel(current,second.epoch));fail[0]=false;reject(()->r.begin(current));reject(()->r.cancel(current,second.epoch));check(opened[0]==2);
  System.out.println("PASS single owner, explicit review/confirm, stale epoch/foreign client/death isolation, poisoned shutdown denies reacquire");
 }
}
