package org.microcore.genesis.lab;
import java.io.*;import java.nio.file.*;import java.util.*;
final class CatalogStorageInventoryTest{
 static void yes(boolean b){if(!b)throw new AssertionError();}
 public static void main(String[] args)throws Exception{
  Path dir=Files.createTempDirectory("catalog-storage-fixture");
  try{
   String owner=String.join("",Collections.nCopies(64,"a")),digest=String.join("",Collections.nCopies(64,"b"));
   Map<String,Path> files=new HashMap<>();
   for(CatalogDatasetSpec spec:CatalogDatasetSpec.ALL.values()){
    Path f=dir.resolve(spec.filename);Files.write(f,new byte[(int)spec.min]);files.put(spec.id,f);
   }
   CatalogStorageInventory.Probe probe=new CatalogStorageInventory.Probe(){
    final Map<String,Integer> calls=new HashMap<>();
    public CatalogReadSelection.Selected select(String id){
     if(id.equals("kareta-offline-seed"))return CatalogReadSelection.select(id,null,null,x->true);
     if(id.equals("national-classifiers"))return CatalogReadSelection.select(id,null,null,x->false);
     List<String> family=CatalogDatasetSpec.family(id);Map<String,Path> group=new LinkedHashMap<>();
     for(String x:family)group.put(x,files.get(x));
     CatalogVerifiedResolver.State state=id.startsWith("off-")?CatalogVerifiedResolver.State.PREVIOUS:CatalogVerifiedResolver.State.CURRENT;
     return CatalogReadSelection.select(id,owner,x->new CatalogVerifiedResolver.Result(state,2,owner,digest,group),null);
    }
    public void require(CatalogReadSelection.Selected c,String id)throws Exception{
     // A geo snapshot that changes during final sweep is unavailable as a whole.
     if(CatalogDatasetSpec.family(id).contains("national-geo")&&calls.merge(id,1,Integer::sum)>1)throw new IOException("changed");
    }
   };
   CatalogStorageInventory data=CatalogStorageInventory.read(probe);
   yes(data.current==16&&data.previous==5&&data.bundled==1&&data.unavailable==6);
   yes(data.current+data.previous+data.bundled+data.unavailable==28);
   long expected=0;for(CatalogStorageInventory.Group g:data.groups)if(g.source==CatalogReadSelection.Source.SIGNED_CURRENT||g.source==CatalogReadSelection.Source.SIGNED_PREVIOUS)for(String id:g.members)expected+=CatalogDatasetSpec.ALL.get(id).min;
   yes(data.selectedBytes==expected);
   Path legacy=dir.resolve("vpic-raw-abcdefabcdefabcd.sqlite");Files.write(legacy,new byte[123]);
   Path personal=dir.resolve("personal.sqlite");Files.write(personal,new byte[456]);
   Files.createSymbolicLink(dir.resolve("national-geo-abcdefabcdefabcd.sqlite"),personal);
   CatalogStorageInventory.Legacy l=CatalogStorageInventory.legacy(dir.toFile());
   yes(l.count==1&&l.bytes==123&&Files.exists(personal)&&Files.exists(legacy));
   System.out.println("PASS exactly28 components, current/previous/bundled/unavailable counts, changed geo whole-group unavailable, legacy read-only and symlink ignored");
  }finally{try(java.util.stream.Stream<Path> walk=Files.walk(dir)){for(Path f:(Iterable<Path>)walk.sorted(Comparator.reverseOrder())::iterator)Files.deleteIfExists(f);}}
 }
}
