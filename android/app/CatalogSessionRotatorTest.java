package org.microcore.genesis.lab;
import java.io.IOException;
/** Synthetic network lifecycle only; no socket or native use. */
final class CatalogSessionRotatorTest {
 static void need(boolean b){if(!b)throw new AssertionError();}
 interface Action{void invoke()throws IOException;}
 static void refused(Action a)throws IOException{try{a.invoke();throw new AssertionError("expected refusal");}catch(IOException e){}}
 static final class Stub implements CatalogSessionRotator.Opener {
  int active,opens,closes,manifestReads,payloads;long now;boolean changed,failClose;
  @Override public CatalogSessionRotator.Session open(){
   need(active==0);active++;opens++;
   return new CatalogSessionRotator.Session(){
    boolean closed;
    public CatalogSessionRotator.SignedEnvelope manifest()throws IOException{
     need(!closed);manifestReads++;return new CatalogSessionRotator.SignedEnvelope(new byte[]{(byte)(changed?2:1)},new byte[64]);
    }
    public byte[] chunk(long g,CatalogReceipt.Entry e,long offset,int n){need(!closed);payloads++;return new byte[n];}
    public void closeChecked()throws IOException{
     if(failClose)throw new IOException("shutdown failed");
     need(!closed);closed=true;active--;closes++;
    }
   };
  }
 }
 public static void main(String[] args)throws Exception{
  Stub stub=new Stub();CatalogSessionRotator r=new CatalogSessionRotator(stub,()->stub.now);r.manifest();
  refused(()->r.manifest());
  for(int i=0;i<121;i++)need(r.chunk(1,null,i,1).length==1);
  need(stub.opens==2&&stub.closes==1&&stub.manifestReads==2&&stub.payloads==121);
  stub.now=CatalogSessionRotator.MAX_AGE_NANOS+1;need(r.chunk(1,null,121,1).length==1);
  need(stub.opens==3&&stub.closes==2&&stub.payloads==122);
  stub.changed=true;stub.now+=CatalogSessionRotator.MAX_AGE_NANOS;refused(()->r.chunk(1,null,122,1));
  need(stub.opens==4&&stub.closes==4&&stub.active==0&&stub.payloads==122);
  refused(()->r.chunk(1,null,122,1));r.close();
  Stub stuck=new Stub();CatalogSessionRotator x=new CatalogSessionRotator(stuck,()->stuck.now);x.manifest();
  stuck.failClose=true;stuck.now=CatalogSessionRotator.MAX_AGE_NANOS;refused(()->x.chunk(1,null,0,1));
  need(stuck.opens==1&&stuck.active==1&&stuck.payloads==0);refused(()->x.chunk(1,null,0,1));
  stuck.failClose=false;x.close();need(stuck.active==0);refused(()->x.chunk(1,null,0,1));
  System.out.println("PASS 120-chunk and age rollover, same-envelope, changed-generation no payload, uncertain shutdown no second session");
 }
}
