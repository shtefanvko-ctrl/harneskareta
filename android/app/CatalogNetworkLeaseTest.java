package org.microcore.genesis.lab;
import java.io.IOException;
final class CatalogNetworkLeaseTest {
 static void need(boolean b){if(!b)throw new AssertionError();}
 interface Action{void run()throws IOException;}
 static void refused(Action a)throws IOException{try{a.run();throw new AssertionError("expected refusal");}catch(IOException e){}}
 static CatalogNetworkLease.Route r(long id,long e,boolean metered){return new CatalogNetworkLease.Route(id,e,"192.168.1.11","192.168.1.10:9934",metered);}
 static final class Stub implements CatalogNetworkLease.Platform,CatalogNetworkLease.Endpoint{
  CatalogNetworkLease.Route route=r(1,1,false),bound;boolean dedicated=true,live,closeFails,openFails,dropDuringBind;int binds,opens,closes,unbinds;
  public CatalogNetworkLease.Route current(){return route;}
  public boolean dedicatedProcess(){return dedicated;}
  public void bind(CatalogNetworkLease.Route x){need(bound==null&&!live);binds++;bound=x;if(dropDuringBind)route=null;}
  public boolean boundTo(CatalogNetworkLease.Route x){return x.same(bound);}
  public void unbindChecked(){need(!live&&bound!=null);unbinds++;bound=null;}
  public void openChecked(CatalogNetworkLease.Route x)throws IOException{need(!live&&x.same(bound));opens++;live=true;if(openFails)throw new IOException("unknown partial open");}
  public void closeChecked()throws IOException{need(live);if(closeFails)throw new IOException("unknown shutdown");live=false;closes++;}
 }
 public static void main(String[] args)throws Exception{
  Stub s=new Stub();CatalogNetworkLease l=new CatalogNetworkLease(s,s);
  s.dedicated=false;refused(()->l.bind(s.route,false));need(s.binds==0);s.dedicated=true;
  s.route=r(1,1,true);refused(()->l.bind(s.route,false));need(s.binds==0);
  s.route=r(1,1,false);l.bind(s.route,false);l.open();l.guard();l.closeEndpoint();l.open();
  need(s.opens==2&&s.closes==1&&s.binds==1&&s.unbinds==0);
  // Same local IP on a different network is not the approved network.
  s.route=r(2,2,false);refused(()->l.guard());need(!s.live&&s.closes==2);
  l.release();need(s.unbinds==1&&l.state()==CatalogNetworkLease.State.IDLE);
  s.route=r(2,3,false);l.bind(s.route,false);l.open();
  s.route=r(2,4,true);s.closeFails=true;refused(()->l.guard());
  need(l.state()==CatalogNetworkLease.State.POISONED&&s.live);refused(()->l.release());refused(()->l.bind(s.route,true));need(s.unbinds==1&&s.opens==3);
  Stub x=new Stub();CatalogNetworkLease y=new CatalogNetworkLease(x,x);x.openFails=true;y.bind(x.route,false);refused(()->y.open());
  refused(()->y.release());refused(()->y.bind(x.route,false));need(x.live&&x.unbinds==0);
  Stub z=new Stub();CatalogNetworkLease w=new CatalogNetworkLease(z,z);z.dropDuringBind=true;refused(()->w.bind(z.route,false));refused(()->w.release());need(z.opens==0&&z.unbinds==0);
  System.out.println("PASS dedicated process, metered consent, same-IP different network, rotation checked close, lost capability, poisoned lease refuses unbind/reuse");
 }
}
