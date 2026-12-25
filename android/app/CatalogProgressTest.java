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
  CatalogProgress counted=new CatalogProgress(CatalogDownloadController.State.DOWNLOADING,2,1,25,100,20,80,55,20);
  check(counted.reusedVerifiedBytes==20&&counted.requestedPayloadBytes==80&&counted.receivedPayloadBytes==55&&counted.grantRemainingBytes==20&&counted.remainingBytes==75);
  try{new CatalogProgress(CatalogDownloadController.State.DOWNLOADING,2,1,25,100,26,80,55,20);throw new AssertionError();}catch(IllegalArgumentException expected){}
  try{new CatalogProgress(CatalogDownloadController.State.DOWNLOADING,2,1,25,100,20,55,80,20);throw new AssertionError();}catch(IllegalArgumentException expected){}
  CatalogProgress scoped=new CatalogProgress(CatalogDownloadController.State.OBD_COMPLETE,2,1,55,100,40,15,15,0,CatalogPayloadScope.OBD,40,40,25);
  check(scoped.percent==55&&scoped.scopePercent==100&&!scoped.ready&&scoped.scopeReusedBytes==25);
  try{new CatalogProgress(CatalogDownloadController.State.OBD_COMPLETE,2,1,55,100,40,15,15,0,CatalogPayloadScope.OBD,40,41,25);throw new AssertionError();}catch(IllegalArgumentException expected){}
  try{new CatalogProgress(CatalogDownloadController.State.DOWNLOADING,2,1,55,100,40,15,15,41,CatalogPayloadScope.OBD,40,20,15);throw new AssertionError();}catch(IllegalArgumentException expected){}
  try{new CatalogProgress(CatalogDownloadController.State.DOWNLOADING,2,1,55,100,40,15,15,0,CatalogPayloadScope.FULL,40,20,15);throw new AssertionError();}catch(IllegalArgumentException expected){}
  System.out.println("Progress: 100% verified != ready, exact old generation, conservative space estimate PASS");
 }
}
