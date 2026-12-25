package org.microcore.genesis.lab;
final class CatalogSetupGuideTest{
 static void yes(boolean b){if(!b)throw new AssertionError();}
 public static void main(String[] args){
  CatalogSetupGuide.Pin n=CatalogSetupGuide.Pin.NONE,i=CatalogSetupGuide.Pin.INVALID,y=CatalogSetupGuide.Pin.CONFIRMED;
  CatalogSetupGuide.Action none=CatalogSetupGuide.Action.NONE,pair=CatalogSetupGuide.Action.PAIR_QR,route=CatalogSetupGuide.Action.OPEN_ROUTE;
  yes(CatalogSetupGuide.resolve(30,false,false,y,true).action==none);
  yes(CatalogSetupGuide.resolve(35,true,false,y,true).action==none);
  yes(CatalogSetupGuide.resolve(35,false,true,y,true).action==none);
  yes(CatalogSetupGuide.resolve(35,false,false,n,true).action==pair);
  yes(CatalogSetupGuide.resolve(35,false,false,i,true).action==pair);
  yes(CatalogSetupGuide.resolve(35,false,false,y,false).action==route);
  CatalogSetupGuide.State ok=CatalogSetupGuide.resolve(35,false,false,y,true);
  yes(ok.action==route&&ok.status.contains("Начальный")&&ok.status.contains("Полный состав")&&!ok.status.contains("Все базы"));
  System.out.println("PASS start guide: unsupported/busy, missing/invalid pin, paired only with explicit route, verified seed not full catalog");
 }
}
