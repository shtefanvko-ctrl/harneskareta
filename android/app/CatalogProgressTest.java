package org.microcore.genesis.lab;
final class CatalogProgressTest{
 static void check(boolean ok){if(!ok)throw new AssertionError();}
 public static void main(String[] args){
  CatalogProgress rejected=new CatalogProgress(CatalogDownloadController.State.INVALID_SNAPSHOT,2,1,100,100);
  check(rejected.percent==100&&!rejected.ready&&rejected.hasPrevious);
  CatalogProgress partial=new CatalogProgress(CatalogDownloadController.State.OFFLINE,2,1,25,100);
  check(partial.percent==25&&partial.remainingBytes==75&&!partial.ready&&partial.hasPrevious);
  check(!partial.canFit(80,10)&&partial.canFit(85,10)&&!partial.canFit(Long.MAX_VALUE,-1));
  CatalogProgress done=new CatalogProgress(CatalogDownloadController.State.COMPLETE,2,2,100,100);
  check(done.ready&&!done.hasPrevious);
  check(!new CatalogProgress(CatalogDownloadController.State.COMPLETE,2,1,100,100).ready);
  check(!new CatalogProgress(CatalogDownloadController.State.MANIFEST,0,0,0,0).ready);
  System.out.println("Progress: 100% verified != ready, exact old generation, conservative space estimate PASS");
 }
}
