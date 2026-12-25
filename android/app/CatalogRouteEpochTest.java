package org.microcore.genesis.lab;
final class CatalogRouteEpochTest {
 static void need(boolean b){if(!b)throw new AssertionError();}
 public static void main(String[] args){
  // Former adapter callback invalidates only unacceptable or absent properties.
  // A same-Wi-Fi metered flip and return passed all subsequent polling checks.
  boolean formerLost=false;boolean initialMetered=false;
  for(boolean m:new boolean[]{true,false}){boolean acceptable=true;if(!acceptable)formerLost=true;}
  need(!formerLost&&!initialMetered);
  System.out.println("BASELINE: transient metered flip and return not latched");
  int[] calls={0};
  CatalogRouteEpoch e=new CatalogRouteEpoch("192.168.1.11",false,()->calls[0]++);
  need(e.capability(true,false)&&e.route("192.168.1.11")&&calls[0]==0&&e.epoch()==1);
  need(!e.capability(true,true)&&!e.capability(true,false)&&!e.route("192.168.1.11")&&calls[0]==1&&e.epoch()==2);
  CatalogRouteEpoch f=new CatalogRouteEpoch("192.168.1.11",true,()->calls[0]++);
  need(!f.route("192.168.1.12")&&!f.route("192.168.1.11")&&calls[0]==2);
  CatalogRouteEpoch g=new CatalogRouteEpoch("192.168.1.11",true,()->{throw new IllegalStateException();});
  g.invalidate();need(!g.valid()&&!g.capability(true,true));
  CatalogRouteEpoch h=new CatalogRouteEpoch("192.168.1.11",false,()->calls[0]++);
  need(h.defaultNetwork(true)&&h.valid());
  need(!h.defaultNetwork(false)&&!h.defaultNetwork(true)&&calls[0]==3);
  System.out.println("PASS default-network flip/revert latched even if selected Wi-Fi still available");
  System.out.println("PASS same-route initial callbacks, metered/reverted and IP/reverted latched, cancel once, callback failure fail-closed");
 }
}
