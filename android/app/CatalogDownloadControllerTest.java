package org.microcore.genesis.lab;
import java.io.*;import java.nio.file.*;import java.nio.charset.StandardCharsets;import java.util.*;
final class CatalogDownloadControllerTest{
 static void check(boolean b){if(!b)throw new AssertionError();}
 public static void main(String[] args)throws Exception{
  Path root=Files.createTempDirectory("catalog-controller");String a=CatalogReceiptTest.hex('a'),b=CatalogReceiptTest.hex('b'),c=CatalogReceiptTest.hex('c');
  String wire=CatalogReceiptTest.fixture(1,a,b).replace("archive-extras|1|100|"+b,"archive-extras|1|80000|"+b);
  CatalogTrustStore.Envelope[] env={new CatalogTrustStore.Envelope(wire.getBytes(StandardCharsets.US_ASCII),new byte[64])};
  CatalogTrustStore.Verify v=(raw,sig,owner,prev)->CatalogReceipt.parseNative(new String(raw,StandardCharsets.US_ASCII));
  CatalogTrustStore trust=new CatalogTrustStore(root.resolve("trust"),a,v,CatalogPartWriter.FSYNC);
  CatalogPartWriter.Verifier verify=(p,e)->{try{if(Files.size(p)!=e.size)return 0;for(byte x:Files.readAllBytes(p))if(x!=7)return 0;return 1;}catch(IOException ex){return -1;}};
  CatalogPartWriter writer=new CatalogPartWriter(root.resolve("cache"),verify,CatalogPartWriter.FSYNC);
  CatalogDownloadController.Network[] network={CatalogDownloadController.Network.METERED};
  int[] opens={0},chunks={0};boolean[] broken={false};List<Long> offsets=new ArrayList<>();
  CatalogDownloadController.Factory f=()->{opens[0]++;return new CatalogDownloadController.Transport(){
   public CatalogTrustStore.Envelope manifest(){return env[0];}
   public byte[] chunk(long g,CatalogReceipt.Entry e,long off,int n)throws IOException{
    if(broken[0]){broken[0]=false;throw new IOException("connection lost");}
    if(e.spec.id.equals("archive-extras"))offsets.add(off);
    chunks[0]++;byte[] data=new byte[n];Arrays.fill(data,(byte)7);return data;
   }
   public void close(){}
  };};
  CatalogDownloadController ctl=new CatalogDownloadController(trust,writer,()->network[0],f,r->true);
  check(ctl.step()==CatalogDownloadController.State.WAIT_NETWORK_CONSENT&&opens[0]==0);
  ctl.allowMeteredMetadata();check(ctl.step()==CatalogDownloadController.State.MANIFEST);
  for(int i=0;i<29;i++)ctl.step();check(chunks[0]==0);
  ctl.allowMeteredCurrent();network[0]=CatalogDownloadController.Network.UNMETERED;
  for(int i=0;i<200&&offsets.isEmpty();i++)ctl.step();
  check(offsets.equals(Arrays.asList(0L)));
  CatalogProgress first=ctl.progress();check(first.receivedPayloadBytes>=65536&&first.requestedPayloadBytes==first.receivedPayloadBytes);
  broken[0]=true;ctl.step();CatalogProgress failed=ctl.progress();check(failed.receivedPayloadBytes==first.receivedPayloadBytes&&failed.requestedPayloadBytes>first.requestedPayloadBytes);ctl.close();
  CatalogDownloadController restart=new CatalogDownloadController(trust,writer,()->network[0],f,r->true);
  restart.pause();check(restart.step()==CatalogDownloadController.State.PAUSED);restart.resume();
  for(int i=0;i<300&&restart.state()!=CatalogDownloadController.State.COMPLETE;i++)restart.step();
  check(restart.state()==CatalogDownloadController.State.COMPLETE&&offsets.equals(Arrays.asList(0L,65536L)));
  check(restart.verifiedBytes()==restart.totalBytes());
  CatalogProgress resumed=restart.progress();check(resumed.receivedPayloadBytes==resumed.requestedPayloadBytes&&resumed.receivedPayloadBytes<resumed.totalBytes&&resumed.reusedVerifiedBytes>0&&resumed.reusedVerifiedBytes<=resumed.verifiedBytes);
  int old=chunks[0];
  network[0]=CatalogDownloadController.Network.METERED;restart.allowMeteredCurrent();restart.requestRefresh();
  String next=wire.replaceFirst("^1\\|","2|").replace("archive-extras|1|80000|"+b,"archive-extras|1|80000|"+c);
  // update checkpoint digest (header) too
  next=next.replaceFirst("^2\\|"+a+"\\|"+b,"2|"+a+"|"+c);
  env[0]=new CatalogTrustStore.Envelope(next.getBytes(StandardCharsets.US_ASCII),new byte[64]);
  restart.step();
  for(int i=0;i<35;i++)restart.step();
  check(chunks[0]==old&&restart.state()==CatalogDownloadController.State.WAIT_NETWORK_CONSENT);check(restart.progress().receivedPayloadBytes==resumed.receivedPayloadBytes&&restart.progress().requestedPayloadBytes==resumed.requestedPayloadBytes);
  CatalogTrustStore.View view=trust.restore();check(view.highest.generation==2&&view.readable.generation==1);
  restart.close();
  System.out.println("Controller actual IO with synthetic transport: consent, forced offset resume/restart, complete, refresh revokes consent, prior readable PASS");
 }
}
