package org.microcore.genesis.lab;
import java.io.*;import java.nio.file.*;import java.nio.charset.StandardCharsets;import java.util.*;
final class CatalogReadyRepairTest {
 static void check(boolean b,String why){if(!b)throw new AssertionError(why);}
 public static void main(String[] args)throws Exception{
  String owner=CatalogReceiptTest.hex('a'),hash=CatalogReceiptTest.hex('b');
  Path root=Files.createTempDirectory("qa-ready-repair");
  CatalogTrustStore.Envelope env=new CatalogTrustStore.Envelope(CatalogReceiptTest.fixture(1,owner,hash).getBytes(StandardCharsets.US_ASCII),new byte[64]);
  CatalogTrustStore trust=new CatalogTrustStore(root.resolve("trust"),owner,(r,s,p,pr)->CatalogReceipt.parseNative(new String(r,StandardCharsets.US_ASCII)),CatalogPartWriter.FSYNC);
  CatalogReceipt receipt=trust.adopt(env).highest;
  CatalogReceipt.Entry e=receipt.entries.get("obdex-attribution"),good=receipt.entries.get("obdex-license-data");
  Path cache=root.resolve("cache");boolean[] unavailable={false};
  CatalogPartWriter.Verifier v=(p,x)->{try{
    if(unavailable[0]&&x.spec.id.equals(e.spec.id))return -1;
    if(Files.size(p)!=x.size)return 0;for(byte z:Files.readAllBytes(p))if(z!=42)return 0;return 1;
  }catch(IOException ex){return -1;}};
  CatalogPartWriter w=new CatalogPartWriter(cache,v,CatalogPartWriter.FSYNC);
  for(CatalogReceipt.Entry x:receipt.entries.values()){byte[] data=new byte[(int)x.size];Arrays.fill(data,(byte)42);w.append(x,0,data);check(w.publish(x),"publish initial");}
  CatalogVerifiedResolver resolver=new CatalogVerifiedResolver(w::readable);
  trust.promote(receipt,resolver::allReadable);
  Path ready=w.readable(e),valid=w.readable(good);Files.write(ready,new byte[]{99});
  byte[] prior=Files.readAllBytes(valid);
  Map<String,Integer> requests=new HashMap<>();
  CatalogDownloadController.Factory factory=()->new CatalogDownloadController.Transport(){
   public CatalogTrustStore.Envelope manifest(){return env;}
   public byte[] chunk(long gen,CatalogReceipt.Entry x,long offset,int length){requests.merge(x.spec.id,1,Integer::sum);byte[] b=new byte[length];Arrays.fill(b,(byte)42);return b;}
   public void close(){}
  };
  CatalogDownloadController ctl=new CatalogDownloadController(trust,w,()->CatalogDownloadController.Network.UNMETERED,factory,r->true);
  unavailable[0]=true;
  for(int i=0;i<70;i++)ctl.step();
  check(Files.exists(ready)&&Arrays.equals(Files.readAllBytes(ready),new byte[]{99}),"unavailable verifier must preserve original");
  int unverifiedRequests=requests.getOrDefault(e.spec.id,0);
  unavailable[0]=false;
  for(int i=0;i<500&&ctl.state()!=CatalogDownloadController.State.COMPLETE;i++)ctl.step();
  System.out.println("FACT state="+ctl.state()+" corrupt-ready="+Files.exists(ready)+" readable="+(w.readable(e)!=null)+" requests="+requests+" unverified="+unverifiedRequests);
  check(ctl.state()==CatalogDownloadController.State.COMPLETE&&w.readable(e)!=null,"corrupt published asset must be repaired automatically");
  check(unverifiedRequests==0&&requests.getOrDefault(e.spec.id,0)==1&&requests.size()==1,"only one changed payload; none while verification unavailable");
  check(Arrays.equals(prior,Files.readAllBytes(valid)),"unrelated good asset changed");
  check(trust.restore().readable.same(receipt),"ready checkpoint incorrect");
  ctl.close();System.out.println("PASS safe automatic repair, exact existing digest, unrelated good asset preserved.");
 }
}
