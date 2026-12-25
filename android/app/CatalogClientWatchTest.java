package org.microcore.genesis.lab;
final class CatalogClientWatchTest {
 static void require(boolean b){if(!b)throw new AssertionError();}
 public static void main(String[] args)throws Exception{
  CatalogClientWatch w=new CatalogClientWatch();Object sameBinder=new Object();CatalogClientWatch.Session first=w.begin(sameBinder);
  require(w.begin(sameBinder)==first);require(w.clear(first));
  CatalogClientWatch.Session second=w.begin(sameBinder);require(first!=second);
  require(!w.clear(first)&&w.current(second)&&w.find(sameBinder)==second);
  CatalogClientWatch otherService=new CatalogClientWatch();CatalogClientWatch.Session newOwner=otherService.begin(sameBinder);
  require(newOwner!=second&&!otherService.clear(second)&&otherService.current(newOwner));
  System.out.println("PASS stale death callback with same binder after rebind and service recreation cannot close newer session");
 }
}
