package org.microcore.genesis.lab;
import java.io.*;import java.nio.file.*;import java.nio.charset.StandardCharsets;import java.util.*;
final class CatalogStoragePolicyTest{
 static void check(boolean b,String why){if(!b)throw new AssertionError(why);}
 public static void main(String[] args)throws Exception{
  String owner=CatalogReceiptTest.hex('a'),hash=CatalogReceiptTest.hex('b');
  String text=CatalogReceiptTest.fixture(1,owner,hash).replace("archive-extras|1|100|"+hash,"archive-extras|1|80000|"+hash);
  CatalogTrustStore.Envelope env=new CatalogTrustStore.Envelope(text.getBytes(StandardCharsets.US_ASCII),new byte[64]);
  Path root=Files.createTempDirectory("catalog-space");
  CatalogTrustStore trust=new CatalogTrustStore(root.resolve("trust"),owner,(raw,sig,o,prev)->CatalogReceipt.parseNative(new String(raw,StandardCharsets.US_ASCII)),CatalogPartWriter.FSYNC);
  CatalogPartWriter writer=new CatalogPartWriter(root.resolve("cache"),(p,e)->{
    try{if(Files.size(p)!=e.size)return 0;for(byte b:Files.readAllBytes(p))if(b!=7)return 0;return 1;}catch(IOException ex){return -1;}
  },CatalogPartWriter.FSYNC);
  long[] usable={CatalogDownloadController.STORAGE_RESERVE+5000};Map<String,List<Long>> requests=new HashMap<>();
  CatalogDownloadController ctl=new CatalogDownloadController(trust,writer,()->CatalogDownloadController.Network.UNMETERED,()->new CatalogDownloadController.Transport(){
   public CatalogTrustStore.Envelope manifest(){return env;}
   public byte[] chunk(long g,CatalogReceipt.Entry e,long off,int n){requests.computeIfAbsent(e.spec.id,k->new ArrayList<>()).add(off);byte[] b=new byte[n];Arrays.fill(b,(byte)7);return b;}
   public void close(){}
  },r->true,()->usable[0]);
  for(int i=0;i<300&&ctl.state()!=CatalogDownloadController.State.WAIT_STORAGE;i++)ctl.step();
  check(ctl.state()==CatalogDownloadController.State.WAIT_STORAGE,"must stop before large asset");
  check(!requests.containsKey("archive-extras")&&requests.containsKey("obdex-mobile"),"priority small assets first, no wasted large payload");
  check(trust.restore().readable==null&&!ctl.progress().ready,"not falsely complete");
  int before=requests.size();
  for(int i=0;i<10;i++)ctl.step();
  check(requests.size()==before,"low-storage repeat caused payload");
  usable[0]=CatalogDownloadController.STORAGE_RESERVE+80000;
  for(int i=0;i<400&&ctl.state()!=CatalogDownloadController.State.COMPLETE;i++)ctl.step();
  check(ctl.state()==CatalogDownloadController.State.COMPLETE&&requests.get("archive-extras").equals(Arrays.asList(0L,65536L)),"resume exact after storage freed");
  check(ctl.progress().ready&&trust.restore().readable.generation==1,"durable completion");
  for(List<Long> offsets:requests.values())check(new HashSet<>(offsets).size()==offsets.size(),"duplicate download");
  ctl.close();System.out.println("PASS storage reserve, essential-first, no payload while insufficient, exact resume without duplicates.");
 }
}
