package org.microcore.genesis.lab;
import java.io.IOException;
final class CatalogMeteredGateTest{
 static void need(boolean b){if(!b)throw new AssertionError();}
 interface Action{void go()throws IOException;}
 static void refused(Action a)throws IOException{try{a.go();throw new AssertionError("expected refusal");}catch(IOException e){}}
 static CatalogReceipt receipt(long g,char digest){return CatalogReceipt.parseNative(CatalogReceiptTest.fixture(g,CatalogReceiptTest.hex('a'),CatalogReceiptTest.hex(digest)));}
 static CatalogNetworkLease.Route route(long id){return new CatalogNetworkLease.Route(id,1,"192.168.1.11","192.168.1.10:9934",true);}
 public static void main(String[] args)throws Exception{
  CatalogReceipt one=receipt(1,'b'),two=receipt(2,'c');CatalogNetworkLease.Route a=route(1),b=route(2);
  // Former boolean can be reused by any new metered lease; exact route not encoded in consent.
  final boolean oldGrant=true;need(oldGrant&&b.metered);
  System.out.println("BASELINE: metered boolean reused on distinct selected network");
  CatalogMeteredGate g=new CatalogMeteredGate(a,one.owner);
  CatalogMeteredGate.Display meta=g.display(a,null);g.grantMetadata(meta,a);
  need(g.consumeMetadata(a,null)&&!g.consumeMetadata(a,null)&&!g.allowsPayload(a,one));
  refused(()->g.grantMetadata(meta,a));
  g.adopted(one);
  CatalogMeteredGate.Display d=g.display(a,one);g.grantPayload(d,a,one);
  need(g.allowsPayload(a,one)&&g.consumeMetadata(a,one)&&!g.allowsPayload(a,two));
  CatalogMeteredGate.Display outstanding=g.display(a,one);
  g.adopted(two);need(!g.allowsPayload(a,one)&&!g.allowsPayload(a,two));
  g.adopted(one);refused(()->g.grantPayload(outstanding,a,one));need(!g.allowsPayload(a,one));
  g.grantPayload(g.display(a,one),a,one);need(!g.allowsPayload(b,one)&&!g.allowsPayload(a,one));
  CatalogMeteredGate other=new CatalogMeteredGate(a,one.owner);other.adopted(one);
  refused(()->other.grantPayload(d,a,one));need(!other.allowsPayload(a,one)); // same values, new lease
  CatalogNetworkLease.Route free=new CatalogNetworkLease.Route(3,1,"192.168.1.11","192.168.1.10:9934",false);
  CatalogMeteredGate freeGate=new CatalogMeteredGate(free,one.owner);freeGate.adopted(two);
  need(freeGate.allowsPayload(free,two)&&!freeGate.allowsPayload(free,one));
  System.out.println("PASS exact route+lease+generation, one-shot metadata, changed/reverted manifest, stale display and route denied");
 }
}
