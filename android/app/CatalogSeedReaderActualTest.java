package org.microcore.genesis.lab;
import java.io.*;import java.nio.file.*;import java.util.*;
final class CatalogSeedReaderActualTest {
 public static void main(String[] args)throws Exception{
  byte[] raw=Files.readAllBytes(Paths.get(args[0]));
  String text=CatalogSeedReader.decode(new ByteArrayInputStream(raw),true);
  ArchiveCatalog result=ArchiveCatalog.parse(text,null);
  Map<String,Integer> counts=new TreeMap<>();for(ArchiveCatalog.Item it:result.items)counts.put(it.kind,counts.getOrDefault(it.kind,0)+1);
  if(result.items.isEmpty())throw new AssertionError("no rows");
  raw[raw.length-1]^=1;
  try{CatalogSeedReader.decode(new ByteArrayInputStream(raw),true);throw new AssertionError("mutated seed accepted");}catch(IOException expected){}
  try{CatalogSeedReader.decode(new ByteArrayInputStream(Arrays.copyOf(raw,raw.length-1)),true);throw new AssertionError("truncated seed accepted");}catch(IOException expected){}
  System.out.println("PASS actual signed-format sealed seed, "+result.items.size()+" rows "+counts+"; same-size altered/truncated refused");
 }
}
