package org.microcore.genesis.lab;
import java.io.IOException;
import java.nio.file.*;
import java.util.*;
final class CatalogReadSelectionTest {
 static void check(boolean b){if(!b)throw new AssertionError();}
 static Map<String,Path> paths(String id){Map<String,Path> m=new LinkedHashMap<>();for(String x:CatalogDatasetSpec.family(id))m.put(x,Paths.get("test",x));return m;}
 public static void main(String[] args)throws Exception{
  String a=String.join("",Collections.nCopies(64,"a")),b=String.join("",Collections.nCopies(64,"b"));
  String id="off-mobile-barcode-shard-01";Map<String,Path> m=paths(id);
  CatalogVerifiedResolver.Result r=new CatalogVerifiedResolver.Result(CatalogVerifiedResolver.State.PREVIOUS,4,a,b,m);
  CatalogReadSelection.Selected s=CatalogReadSelection.select(id,a,k->r,k->false);
  check(s.source==CatalogReadSelection.Source.SIGNED_PREVIOUS&&s.generation==4&&s.includes("off-attribution"));
  m.clear();check(s.signedPath("off-attribution").equals(Paths.get("test","off-attribution")));
  check(CatalogReadSelection.select(id,a,k->r,k->true).source==CatalogReadSelection.Source.BUNDLED_ARCHIVE);
  check(CatalogReadSelection.select(id,a,k->r,k->!k.equals("off-attribution")).source==CatalogReadSelection.Source.UNAVAILABLE);
  CatalogVerifiedResolver.Result valid=new CatalogVerifiedResolver.Result(CatalogVerifiedResolver.State.CURRENT,5,a,b,paths(id));
  check(CatalogReadSelection.select(id,b,k->valid,k->false).source==CatalogReadSelection.Source.UNAVAILABLE);
  CatalogReadSelection.Selected cur=CatalogReadSelection.select(id,a,k->valid,k->false);check(cur.source==CatalogReadSelection.Source.SIGNED_CURRENT&&!s.sameSigned(cur));
  check(cur.sameSigned(CatalogReadSelection.select(id,a,k->valid,null)));
  check(CatalogReadSelection.select(id,null,k->{throw new AssertionError("unpaired signed read");},k->true).source==CatalogReadSelection.Source.BUNDLED_ARCHIVE);
  check(CatalogReadSelection.select(id,a,k->{throw new IOException();},k->false).source==CatalogReadSelection.Source.UNAVAILABLE);
  System.out.println("PASS exact complete family, pinned owner, immutable paths, prior/embedded labels, missing assets unavailable; never mixed");
 }
}
