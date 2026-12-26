package org.microcore.genesis.lab;
import java.io.*;
import java.nio.file.*;
public final class KatoCityIndexTest {
 public static void main(String[] args)throws Exception{
  byte[] bytes=Files.readAllBytes(Paths.get(args[0]));
  KatoCityIndex index=KatoCityIndex.read(new ByteArrayInputStream(bytes));
  if(index.search("").size()!=90||!index.search("").get(0).kato.equals("631010000"))throw new AssertionError("count/local ordering");
  if(!index.search("Өскемен").get(0).kato.equals("631010000")||!index.search("Усть-Каменогорск").get(0).kato.equals("631010000"))throw new AssertionError("bilingual city");
  if(index.search("631010000").size()!=1||index.search("несуществующий-город").size()!=0)throw new AssertionError("search");
  if(!index.search("Семей").get(0).referenceRegion().equals("Абайская область")||!index.search("Астана").get(0).referenceRegion().equals("Астана"))throw new AssertionError("region");
  bytes[bytes.length-2]^=1;
  try{KatoCityIndex.read(new ByteArrayInputStream(bytes));throw new AssertionError("corrupt asset accepted");}catch(IOException expected){}
  System.out.println("PASS official KATO 90 cities, bilingual search, region normalization and corrupt seed fail closed");
 }
}
