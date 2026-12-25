package org.microcore.genesis.lab;
import java.nio.file.*;import java.util.*;
final class CatalogReaderSourceTest{
 static final String ID="epa-vehicle-mobile", A=CatalogReceiptTest.hex('a'), B=CatalogReceiptTest.hex('b'), C=CatalogReceiptTest.hex('c'), D=CatalogReceiptTest.hex('d');
 static void yes(boolean b){if(!b)throw new AssertionError();}
 static CatalogReadSelection.Selected s(CatalogVerifiedResolver.State state,String owner,String hash,long gen){
  Map<String,Path> paths=new LinkedHashMap<>();paths.put(ID,Paths.get("/fixture/epa.ready"));
  return CatalogReadSelection.select(ID,owner,id->new CatalogVerifiedResolver.Result(state,gen,owner,hash,paths),null);
 }
 public static void main(String... args){
  CatalogReadSelection.Selected first=s(CatalogVerifiedResolver.State.CURRENT,A,B,1);
  String key=CatalogReaderSource.key(first,C);yes(CatalogReaderSource.matches(key,first,C));
  yes(CatalogReaderSource.matches(key,s(CatalogVerifiedResolver.State.PREVIOUS,A,B,1),C));
  yes(!CatalogReaderSource.matches(key,s(CatalogVerifiedResolver.State.CURRENT,A,B,2),C));
  yes(!CatalogReaderSource.matches(key,s(CatalogVerifiedResolver.State.CURRENT,A,D,1),C));
  yes(!CatalogReaderSource.matches(key,s(CatalogVerifiedResolver.State.CURRENT,D,B,1),C));
  CatalogReadSelection.Selected archive=CatalogReadSelection.select(ID,null,null,id->true);
  yes(!CatalogReaderSource.matches(key,archive,C));yes(!CatalogReaderSource.matches("",first,C));
  String old=CatalogReaderSource.key(archive,C);yes(CatalogReaderSource.matches(old,archive,C));yes(!CatalogReaderSource.matches(old,archive,D));
  CatalogReadSelection.Selected missing=CatalogReadSelection.select(ID,null,null,id->false);
  yes(!CatalogReaderSource.matches(old,missing,C));
  System.out.println("PASS stable EPA detail ID binding; reject owner/generation/digest/source change and missing old binding");
 }
}
