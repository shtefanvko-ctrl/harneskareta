package org.microcore.genesis.lab;
import static org.microcore.genesis.lab.CatalogDownloadController.State.*;
import java.io.IOException;
final class CatalogTransferUiPolicyTest{
 static void yes(boolean b){if(!b)throw new AssertionError();}
 static CatalogProgress p(CatalogDownloadController.State s,long g,long v,long total){return new CatalogProgress(s,g,0,v,total);}
 public static void main(String[] args)throws Exception{
  CatalogTransferUiPolicy u=new CatalogTransferUiPolicy();
  String a=CatalogReceiptTest.hex('a');u.startMetadata();
  yes(u.progress(p(VERIFYING,1,1,100))==CatalogTransferUiPolicy.Next.CONTINUE);
  yes(u.progress(p(MANIFEST,1,0,100))==CatalogTransferUiPolicy.Next.SHOW_RECEIPT);
  yes(u.progress(p(DOWNLOADING,1,1,100))==CatalogTransferUiPolicy.Next.IGNORE);
  try{u.startPayload(1,a,100,false);throw new AssertionError("old cached receipt accepted");}catch(IOException expected){}
  u.startPayload(1,a,100,true);yes(u.exactDisplayed(1,a));
  yes(u.progress(p(DOWNLOADING,1,5,100))==CatalogTransferUiPolicy.Next.CONTINUE);
  yes(u.progress(p(MANIFEST,2,0,100))==CatalogTransferUiPolicy.Next.SHOW_RECEIPT);
  u.startPayload(2,a,100,true);yes(u.progress(p(WAIT_STORAGE,2,5,100))==CatalogTransferUiPolicy.Next.STOP);
  u.startPayload(2,a,100,true);yes(u.progress(new CatalogProgress(COMPLETE,2,2,100,100))==CatalogTransferUiPolicy.Next.READY);
  u.startPayload(2,a,100,true);yes(u.progress(p(COMPLETE,2,100,100))==CatalogTransferUiPolicy.Next.STOP);
  u.startPayload(2,a,5,true,CatalogPayloadScope.SEED);yes(u.progress(p(SEED_COMPLETE,2,5,100))==CatalogTransferUiPolicy.Next.SEED_READY);
  yes(u.progress(p(DOWNLOADING,2,6,100))==CatalogTransferUiPolicy.Next.IGNORE);
  u.startPayload(2,a,100,true);yes(u.progress(p(SEED_COMPLETE,2,5,100))==CatalogTransferUiPolicy.Next.STOP);
  u.startPayload(2,a,5,true,CatalogPayloadScope.SEED);yes(u.progress(new CatalogProgress(COMPLETE,2,2,100,100))==CatalogTransferUiPolicy.Next.STOP);
  u.close();yes(u.progress(p(DOWNLOADING,2,5,100))==CatalogTransferUiPolicy.Next.IGNORE);
  System.out.println("PASS metadata halts at signed list, payload explicit fresh, generation/storage/error stop, COMPLETE only semantic/ready, retired step ignored");
 }
}
