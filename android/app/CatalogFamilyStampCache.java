package org.microcore.genesis.lab;
import java.io.IOException;
import java.nio.file.Path;
import java.util.*;
/** Cache only successful semantic validation of a family already cryptographically
 * verified by the resolver; a current complete immutable protected-file stamp
 * on every family member is required to reuse it. No persistence or age guess. */
final class CatalogFamilyStampCache{
 interface Stamp{String read(Path p);}
 interface Verify{boolean verify(CatalogVerifiedResolver.Result r)throws IOException;}
 private static final class CachedFamily{
  final String owner,digest;final long generation;final Map<String,Path> paths;final Map<String,String> stamps;
  CachedFamily(CatalogVerifiedResolver.Result r,Map<String,String> s){owner=r.owner;digest=r.manifestDigest;generation=r.generation;paths=new LinkedHashMap<>(r.files);stamps=new LinkedHashMap<>(s);}
  boolean same(CatalogVerifiedResolver.Result r,Map<String,String> s){return generation==r.generation&&owner.equals(r.owner)&&digest.equals(r.manifestDigest)&&paths.equals(r.files)&&stamps.equals(s);}
 }
 private final Stamp stamp;
 private final LinkedHashMap<String,CachedFamily> successful=new LinkedHashMap<String,CachedFamily>(32,0.75f,true){@Override protected boolean removeEldestEntry(Map.Entry<String,CachedFamily> e){return size()>28;}};
 CatalogFamilyStampCache(Stamp stamp){this.stamp=Objects.requireNonNull(stamp);}
 private Map<String,String> snapshot(CatalogVerifiedResolver.Result r){
  try{Map<String,String> s=new LinkedHashMap<>();for(Map.Entry<String,Path> e:r.files.entrySet()){
   String x=stamp.read(e.getValue());if(x==null||x.isEmpty())return null;s.put(e.getKey(),x);
  }return s;}catch(RuntimeException e){return null;}
 }
 synchronized boolean verify(String id,CatalogVerifiedResolver.Result r,Verify verifier)throws IOException{
  if(r==null||r.state==CatalogVerifiedResolver.State.UNAVAILABLE||r.generation<=0||
     !CatalogDatasetSpec.digest(r.owner)||!CatalogDatasetSpec.digest(r.manifestDigest)||
     !r.files.keySet().equals(new LinkedHashSet<>(CatalogDatasetSpec.family(id)))||r.files.containsValue(null))return false;
  // One entry per canonical family; aliases cannot bypass invalidation.
  String key=CatalogDatasetSpec.family(id).get(0);
  Map<String,String> before=snapshot(r);CachedFamily old=successful.get(key);
  if(before!=null&&old!=null&&old.same(r,before)){
   Map<String,String> after=snapshot(r);if(before.equals(after))return true;
   successful.remove(key);return false; // evidence changed during the fast gate
  }
  successful.remove(key);
  // Unavailable stamp means full slow validation, never the old cached PASS.
  if(!verifier.verify(r))return false;
  Map<String,String> after=snapshot(r);
  if(before!=null&&after!=null){
   if(!before.equals(after))return false;
   successful.put(key,new CachedFamily(r,after));
  }else if(before!=null||after!=null)return false; // changing availability is ambiguity
  return true;
 }
}
