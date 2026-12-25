package org.microcore.genesis.lab;
import java.io.*;
import java.nio.file.*;
import java.util.*;
final class CatalogPartWriterTest {
 static void check(boolean b){if(!b)throw new AssertionError();}
 public static void main(String[] a)throws Exception{
  Path root=Files.createTempDirectory("catalog-test");
  String x=CatalogReceiptTest.hex('a');
  CatalogReceipt.Entry e=CatalogReceipt.parseNative(CatalogReceiptTest.fixture(1,x,x)).entries.get("archive-extras");
  byte[] data=new byte[100];Arrays.fill(data,(byte)7);
  int[] verify={1};boolean[] fail={false};
  CatalogPartWriter.Verifier v=(p,entry)->{try{return verify[0]==1?Arrays.equals(Files.readAllBytes(p),data)?1:0:verify[0];}catch(IOException ex){return -1;}};
  CatalogPartWriter.Sync sync=p->{if(fail[0])throw new IOException("injected directory sync failure");CatalogPartWriter.FSYNC.directory(p);};
  CatalogPartWriter w=new CatalogPartWriter(root,v,sync);
  w.append(e,0,Arrays.copyOf(data,50));check(w.written(e)==50&&w.readable(e)==null);
  boolean wrong=false;try{w.append(e,0,new byte[]{7});}catch(IOException ex){wrong=true;}check(wrong);
  CatalogPartWriter restart=new CatalogPartWriter(root,v,sync);restart.append(e,50,Arrays.copyOf(data,50));
  verify[0]=-1;check(!restart.publish(e)&&restart.written(e)==100&&!restart.resetProvenCorrupt(e));
  verify[0]=1;fail[0]=true;boolean denied=false;try{restart.publish(e);}catch(IOException ex){denied=true;}check(denied);
  check(restart.readable(e)==null);fail[0]=false;check(restart.recover(e)&&restart.readable(e)!=null);
  byte[] bad=data.clone();bad[0]=8;Files.write(restart.readable(e),bad);
  check(restart.readable(e)==null&&!restart.recover(e)); // never serve corrupt ready
  System.out.println("Part writer actual IO: resume, forced offsets, unavailable verifier, interrupted publish/recovery, corruption PASS");
 }
}
