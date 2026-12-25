package org.microcore.genesis.lab;
import java.io.IOException;
import java.util.Arrays;
final class CatalogPilotRouteFlowTest {
 static void require(boolean b){if(!b)throw new AssertionError();}
 interface Call {void run()throws IOException;}
 static void refused(Call c)throws IOException{try{c.run();throw new AssertionError("accepted");}catch(IOException expected){}}
 static final class Fake implements CatalogPilotRouteFlow.Authority {
  boolean live;int begins,accepts,revokes;boolean fail,failRevoke;
  public byte[] challenge(){byte[] b=new byte[104];b[8]=(byte)++begins;return b;}
  public String accept(byte[] b)throws IOException{accepts++;if(fail)throw new IOException("signature");live=true;return "192.168.1.2:9934";}
  public void requireApproved(String r)throws IOException{if(!live)throw new IOException("expired");}
  public void revoke(){revokes++;if(failRevoke)throw new IllegalStateException("native revoke refused");live=false;}
 }
 static byte[] reply(CatalogPilotRouteFlow.Challenge c){byte[] b=Arrays.copyOf(c.bytes(),176);byte[] m={77,67,82,71,82,49,0,0};System.arraycopy(m,0,b,0,8);b[104]=(byte)192;b[105]=(byte)168;b[106]=1;b[107]=2;b[108]=38;b[109]=(byte)206;b[111]=60;return b;}
 public static void main(String[] args)throws Exception{
  Fake a=new Fake();boolean[] broken={false};int[] retire={0};
  CatalogPilotRouteFlow f=new CatalogPilotRouteFlow(a,()->{retire[0]++;if(broken[0])throw new IOException("shutdown");});
  CatalogPilotRouteFlow.Challenge c=f.begin();byte[] wire=reply(c);
  CatalogPilotRouteFlow.Display d=f.review(c,wire);require(a.accepts==0&&!a.live&&d.seconds==60);wire[107]=9;
  require("192.168.1.2:9934".equals(f.confirm(d)));require(a.accepts==1);require(f.approvedRoute().equals(d.route));
  refused(()->f.confirm(d));require(!a.live);refused(f::approvedRoute);
  CatalogPilotRouteFlow.Challenge old=f.begin();CatalogPilotRouteFlow.Challenge fresh=f.begin();
  refused(()->f.review(fresh,reply(old)));require(a.accepts==1);
  CatalogPilotRouteFlow.Challenge c2=f.begin();CatalogPilotRouteFlow.Display d2=f.review(c2,reply(c2));a.fail=true;
  refused(()->f.confirm(d2));require(!a.live);a.fail=false;
  CatalogPilotRouteFlow.Challenge c3=f.begin();f.confirm(f.review(c3,reply(c3)));a.live=false;
  refused(f::approvedRoute);require(!a.live);
  CatalogPilotRouteFlow.Challenge c4=f.begin();CatalogPilotRouteFlow.Display d4=f.review(c4,reply(c4));f.cancel();refused(()->f.confirm(d4));
  int starts=a.begins;broken[0]=true;refused(f::begin);broken[0]=false;refused(f::begin);refused(f::cancel);require(a.begins==starts&&!a.live);
  Fake b=new Fake();CatalogPilotRouteFlow g=new CatalogPilotRouteFlow(b,()->{});
  CatalogPilotRouteFlow.Challenge c5=g.begin();g.confirm(g.review(c5,reply(c5)));b.failRevoke=true;
  refused(g::cancel);b.failRevoke=false;refused(g::begin);refused(g::cancel);require(b.begins==1);
  System.out.println("PASS explicit display/confirmation, cloned response, stale/replayed/expired response, poisoned retirement and revoke refusal");
 }
}
