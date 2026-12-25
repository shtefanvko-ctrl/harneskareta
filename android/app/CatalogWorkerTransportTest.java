package org.microcore.genesis.lab;
import java.io.IOException;
final class CatalogWorkerTransportTest{
 static void need(boolean b){if(!b)throw new AssertionError();}
 interface Action{void run()throws IOException;}
 static void refused(Action a)throws IOException{try{a.run();throw new AssertionError("expected refusal");}catch(IOException e){}}
 static CatalogReceipt receipt(long g,char digest){return CatalogReceipt.parseNative(CatalogReceiptTest.fixture(g,CatalogReceiptTest.hex('a'),CatalogReceiptTest.hex(digest)));}
 static final class Platform implements CatalogNetworkLease.Platform{
  CatalogNetworkLease.Route route=new CatalogNetworkLease.Route(1,1,"192.168.1.11","192.168.1.10:9934",true),bound;int binds,unbinds;boolean live,failClose;
  public CatalogNetworkLease.Route current(){return route;}
  public boolean dedicatedProcess(){return true;}
  public void bind(CatalogNetworkLease.Route x){need(bound==null&&!live);bound=x;binds++;}
  public boolean boundTo(CatalogNetworkLease.Route r){return r.same(bound);}
  public void unbindChecked(){need(!live&&bound!=null);bound=null;unbinds++;}
 }
 static final class Stub implements CatalogWorkerTransport.NativeSession{
  final Platform p;final byte wire;int calls;boolean cancelled;
  Stub(Platform p,byte wire){this.p=p;this.wire=wire;}
  public void openChecked(CatalogNetworkLease.Route r){need(r.same(p.bound)&&!p.live);p.live=true;}
  public CatalogSessionRotator.SignedEnvelope manifest()throws IOException{need(p.live&&!cancelled);calls++;return new CatalogSessionRotator.SignedEnvelope(new byte[]{wire},new byte[64]);}
  public byte[] chunk(long g,CatalogReceipt.Entry e,long o,int l)throws IOException{need(p.live&&!cancelled);calls++;return new byte[l];}
  public void closeChecked()throws IOException{need(p.live);if(p.failClose)throw new IOException("unconfirmed");p.live=false;}
  public void cancel(){cancelled=true;}
 }
 public static void main(String[] args)throws Exception{
  Platform p=new Platform();CatalogReceipt one=receipt(1,'b'),two=receipt(2,'c');CatalogReceipt[] actual={null};Stub[] n={null};byte[] wire={1};long[] time={0};
  CatalogWorkerTransport.NativeFactory made=prior->n[0]=new Stub(p,wire[0]);
  CatalogWorkerTransport w=CatalogWorkerTransport.claim(p,p.route,one.owner,()->actual[0],made,()->time[0]);
  refused(()->CatalogWorkerTransport.claim(p,p.route,one.owner,()->actual[0],made,()->time[0]));
  CatalogDownloadController.Transport t=w.open();final CatalogDownloadController.Transport denied=t;refused(()->denied.manifest());t.close();need(p.binds==0);
  CatalogMeteredGate.Display meta=w.display();w.grantMetadata(meta);
  t=w.open();t.manifest();need(p.binds==1);actual[0]=one;
  CatalogReceipt.Entry e=one.entries.values().iterator().next();
  final CatalogDownloadController.Transport first=t;
  refused(()->first.chunk(1,e,0,1));t.close();need(p.unbinds==1&&!p.live);
  w.grantPayload(w.display(),one);
  t=w.open();t.manifest();need(t.chunk(1,e,0,1).length==1);
  // Bound rotation requires same receipt, exact route and checked shutdown.
  time[0]+=CatalogSessionRotator.MAX_AGE_NANOS;
  need(t.chunk(1,e,0,1).length==1);need(p.binds==3&&p.unbinds==2);
  // New signed envelope on rotation invalidates grants (no new chunk).
  wire[0]=2;time[0]+=CatalogSessionRotator.MAX_AGE_NANOS;
  final CatalogDownloadController.Transport second=t;
  refused(()->second.chunk(1,e,0,1));need(!p.live&&p.unbinds==4);t.close();w.closeChecked();w.closeChecked();
  // New process-level worker cannot inherit stale display token or old grant.
  actual[0]=two;wire[0]=3;
  CatalogWorkerTransport x=CatalogWorkerTransport.claim(p,p.route,one.owner,()->actual[0],made,()->time[0]);
  refused(()->x.grantMetadata(meta));x.grantMetadata(x.display());t=x.open();t.manifest();
  x.invalidate();need(n[0].cancelled);p.failClose=true;t.close();refused(x::closeChecked);refused(x::closeChecked);
  refused(()->CatalogWorkerTransport.claim(p,p.route,one.owner,()->actual[0],made,()->time[0]));need(p.live&&p.unbinds==4);
  System.out.println("PASS process claim, exact consent before metadata/payload/rotation, changed manifest invalidation, cancellation and poisoned close");
 }
}
