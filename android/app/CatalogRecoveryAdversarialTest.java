package org.microcore.genesis.lab;
import java.io.*;import java.nio.channels.*;import java.nio.file.*;import java.nio.charset.StandardCharsets;import java.util.*;
import static java.nio.file.StandardOpenOption.*;
final class CatalogRecoveryAdversarialTest {
 static void check(boolean b,String why){if(!b)throw new AssertionError(why);}
 public static void main(String[] args)throws Exception{
  String owner=CatalogReceiptTest.hex('a'),hash=CatalogReceiptTest.hex('b');
  Path root=Files.createTempDirectory("catalog-qa");
  CatalogTrustStore.Envelope envelope=new CatalogTrustStore.Envelope(CatalogReceiptTest.fixture(1,owner,hash).getBytes(StandardCharsets.US_ASCII),new byte[64]);
  CatalogTrustStore.Verify fake=(raw,sig,p,prev)->CatalogReceipt.parseNative(new String(raw,StandardCharsets.US_ASCII));
  CatalogTrustStore trust=new CatalogTrustStore(root.resolve("trust"),owner,fake,CatalogPartWriter.FSYNC);
  CatalogReceipt receipt=trust.adopt(envelope).highest;
  Path cache=root.resolve("cache");String[] failSyncId={null};boolean[] failAfterMarker={false},faultSeen={false};
  CatalogPartWriter.Sync sync=p->{
   if(failSyncId[0]!=null&&p.getFileName().toString().equals(failSyncId[0])){
    CatalogReceipt.Entry entry=receipt.entries.get(failSyncId[0]);
    if(!failAfterMarker[0]||Files.exists(p.resolve(entry.basename()+".ready.commit"))){
      faultSeen[0]=true;failSyncId[0]=null;throw new IOException("injected directory sync failure");
    }
   }
   CatalogPartWriter.FSYNC.directory(p);
  };
  CatalogPartWriter.Verifier v=(p,e)->{
   try{if(Files.size(p)!=e.size)return 0;for(byte x:Files.readAllBytes(p))if(x!=42)return 0;return 1;}catch(IOException ex){return -1;}
  };
  CatalogPartWriter w=new CatalogPartWriter(cache,v,sync);
  CatalogReceipt.Entry seed=receipt.entries.get("obdex-attribution");byte[] one={42};w.append(seed,0,one);check(w.publish(seed),"seed ready");
  Path lock=cache.resolve(seed.spec.id).resolve(seed.basename()+".publish.lock");
  try(FileChannel ch=FileChannel.open(lock,WRITE);FileLock held=ch.lock()){
   boolean denied=false;try{w.recover(seed);}catch(IOException e){denied=true;}check(denied,"held publish lock accepted");
  }
  check(w.readable(seed)!=null,"held lock damaged ready");System.out.println("PASS publication gate held lock");
  Map<String,Integer> requests=new HashMap<>();
  CatalogDownloadController.Factory f=()->new CatalogDownloadController.Transport(){
   public CatalogTrustStore.Envelope manifest(){return envelope;}
   public byte[] chunk(long g,CatalogReceipt.Entry e,long off,int len){requests.merge(e.spec.id,1,Integer::sum);byte[] b=new byte[len];Arrays.fill(b,(byte)42);return b;}
   public void close(){}
  };
  CatalogDownloadController ctl=new CatalogDownloadController(trust,w,()->CatalogDownloadController.Network.UNMETERED,f,r->true);
  // First read-only scan fails on an already durable file. Same manifest must rescan it.
  failSyncId[0]=seed.spec.id;
  // Essential seed is scanned first; the OBD evidence fault must still be caught.
  for(int i=0;i<CatalogDatasetSpec.priority().size()&&!faultSeen[0];i++)ctl.step();
  check(ctl.state()==CatalogDownloadController.State.RETRY&&faultSeen[0],"scan fault not caught");
  faultSeen[0]=false;
  // Fail exactly after a subsequent new file's marker was published.
  failSyncId[0]="obdex-license-data";failAfterMarker[0]=true;
  for(int i=0;i<300&&!faultSeen[0];i++)ctl.step();
  check(faultSeen[0],"post-marker fault not exercised");
  check(ctl.state()==CatalogDownloadController.State.RETRY,"post-marker fault reported ready");
  for(int i=0;i<500&&ctl.state()!=CatalogDownloadController.State.COMPLETE;i++)ctl.step();
  check(ctl.state()==CatalogDownloadController.State.COMPLETE,"retry did not converge");
  check(!requests.containsKey(seed.spec.id),"already ready seed downloaded again");
  check(requests.getOrDefault("obdex-license-data",0)==1,"post-marker file downloaded twice");
  check(ctl.totalBytes()==ctl.verifiedBytes(),"coverage wrong");
  check(trust.restore().readable.same(receipt),"readable checkpoint not durable");
  ctl.close();System.out.println("PASS same-manifest scan retry and post-marker failure: zero duplicate payload, complete durable checkpoint");
 }
}
