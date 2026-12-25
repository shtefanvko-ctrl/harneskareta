package org.microcore.genesis.lab;
import java.io.IOException;
import java.nio.file.Path;
import java.util.*;
/** One reference family is entirely signed, entirely bundled, or unavailable.
 * Independent families may have independent provenance; never mix inside one. */
final class CatalogReadSelection {
 enum Source{SIGNED_CURRENT,SIGNED_PREVIOUS,BUNDLED_ARCHIVE,UNAVAILABLE}
 interface Signed{CatalogVerifiedResolver.Result family(String id)throws IOException;}
 interface Bundled{boolean present(String id)throws IOException;}
 static final class Selected{
  final Source source;final long generation;final String owner,manifestDigest;
  private final Map<String,Path> files;private final Set<String> ids;
  private Selected(Source s,long n,String owner,String digest,Map<String,Path> f,List<String> ids){
   source=s;generation=n;this.owner=owner;manifestDigest=digest;files=Collections.unmodifiableMap(new LinkedHashMap<>(f));this.ids=Collections.unmodifiableSet(new LinkedHashSet<>(ids));
  }
  boolean includes(String id){return source!=Source.UNAVAILABLE&&ids.contains(id);}
  boolean sameSigned(Selected other){return other!=null&&(source==Source.SIGNED_CURRENT||source==Source.SIGNED_PREVIOUS)&&(other.source==Source.SIGNED_CURRENT||other.source==Source.SIGNED_PREVIOUS)&&generation==other.generation&&owner.equals(other.owner)&&manifestDigest.equals(other.manifestDigest)&&files.equals(other.files);}
  Path signedPath(String id)throws IOException{
   if(!includes(id)||(source!=Source.SIGNED_CURRENT&&source!=Source.SIGNED_PREVIOUS)||files.get(id)==null)throw new IOException("catalog source unavailable");
   return files.get(id);
  }
 }
 static Selected select(String id,String pinnedOwner,Signed signed,Bundled bundled){
  List<String> ids=CatalogDatasetSpec.family(id);
  if(CatalogDatasetSpec.digest(pinnedOwner)&&signed!=null)try{
   CatalogVerifiedResolver.Result r=signed.family(id);
   if(r!=null&&r.state!=CatalogVerifiedResolver.State.UNAVAILABLE&&r.generation>0&&pinnedOwner.equals(r.owner)&&CatalogDatasetSpec.digest(r.manifestDigest)&&
      r.files.keySet().equals(new LinkedHashSet<>(ids))&&!r.files.containsValue(null)){
    return new Selected(r.state==CatalogVerifiedResolver.State.CURRENT?Source.SIGNED_CURRENT:Source.SIGNED_PREVIOUS,r.generation,r.owner,r.manifestDigest,r.files,ids);
   }
  }catch(IOException|RuntimeException ignored){}
  if(bundled!=null)try{
   for(String wanted:ids)if(!bundled.present(wanted))return new Selected(Source.UNAVAILABLE,0,"","",Collections.emptyMap(),ids);
   return new Selected(Source.BUNDLED_ARCHIVE,0,"","",Collections.emptyMap(),ids);
  }catch(IOException|RuntimeException ignored){}
  return new Selected(Source.UNAVAILABLE,0,"","",Collections.emptyMap(),ids);
 }
}
