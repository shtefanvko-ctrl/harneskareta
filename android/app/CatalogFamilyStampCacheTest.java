package org.microcore.genesis.lab;
import java.io.IOException;import java.nio.file.*;import java.util.*;
final class CatalogFamilyStampCacheTest{
 static void yes(boolean b){if(!b)throw new AssertionError();}
 static CatalogVerifiedResolver.Result family(String owner,String digest,long generation){
  Map<String,Path> paths=new LinkedHashMap<>();for(String id:CatalogDatasetSpec.family("off-attribution"))paths.put(id,Paths.get("/fixture",id+".ready"));
  return new CatalogVerifiedResolver.Result(CatalogVerifiedResolver.State.CURRENT,generation,owner,digest,paths);
 }
 public static void main(String[] a)throws Exception{
  CatalogVerifiedResolver.Result r=family(CatalogReceiptTest.hex('a'),CatalogReceiptTest.hex('b'),1);
  Map<Path,String> stamps=new HashMap<>();for(Path p:r.files.values())stamps.put(p,"stamp1");
  int[] calls={0};CatalogFamilyStampCache.Verify good=x->{calls[0]++;return true;};
  CatalogFamilyStampCache cache=new CatalogFamilyStampCache(stamps::get);
  yes(cache.verify("off-attribution",r,good)&&calls[0]==1);
  yes(cache.verify("off-mobile-barcode-shard-02",r,good)&&calls[0]==1);
  Path p=r.files.get("off-mobile-barcode-shard-02");stamps.put(p,"stamp2");
  yes(cache.verify("off-attribution",r,good)&&calls[0]==2);
  stamps.remove(p);yes(cache.verify("off-attribution",r,good)&&calls[0]==3);
  yes(cache.verify("off-attribution",r,good)&&calls[0]==4);
  stamps.put(p,"stamp3");yes(cache.verify("off-attribution",r,good)&&calls[0]==5);
  CatalogVerifiedResolver.Result next=family(r.owner,CatalogReceiptTest.hex('c'),2);
  yes(cache.verify("off-attribution",next,good)&&calls[0]==6);
  CatalogVerifiedResolver.Result other=family(CatalogReceiptTest.hex('d'),next.manifestDigest,2);
  yes(cache.verify("off-attribution",other,good)&&calls[0]==7);
  stamps.put(p,"stamp4");
  yes(!cache.verify("off-attribution",other,x->{stamps.put(p,"stamp5");return true;}));
  yes(cache.verify("off-attribution",other,good)&&calls[0]==8);
  stamps.put(p,"stamp6");yes(!cache.verify("off-attribution",other,x->false));
  yes(cache.verify("off-attribution",other,good)&&calls[0]==9);
  int[] samples={0};boolean[] flip={false};
  CatalogFamilyStampCache race=new CatalogFamilyStampCache(x->{if(flip[0]&&x.equals(p)&&++samples[0]==2)stamps.put(p,"raced");return stamps.get(x);});
  yes(race.verify("off-attribution",other,good));flip[0]=true;
  yes(!race.verify("off-attribution",other,good));flip[0]=false;
  yes(race.verify("off-attribution",other,good));
  System.out.println("PASS complete family stamp cache: exact owner/generation/digest, alias, mutation, absent stamp slow validation, no cached failure");
 }
}
