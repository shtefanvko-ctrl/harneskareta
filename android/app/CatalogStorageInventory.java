package org.microcore.genesis.lab;
import java.io.*;import java.nio.file.*;import java.util.*;
/** Read-only inventory. One family is never counted partly current and partly previous. */
final class CatalogStorageInventory{
 interface Probe { CatalogReadSelection.Selected select(String id)throws Exception;void require(CatalogReadSelection.Selected chosen,String id)throws Exception; }
 static final class Group{
  final List<String> members;final CatalogReadSelection.Source source;final long generation,bytes;
  Group(List<String> m,CatalogReadSelection.Source s,long g,long b){members=Collections.unmodifiableList(new ArrayList<>(m));source=s;generation=g;bytes=b;}
 }
 final List<Group> groups;final int current,previous,bundled,unavailable;final long selectedBytes;
 private CatalogStorageInventory(List<Group> g){
  groups=Collections.unmodifiableList(new ArrayList<>(g));int c=0,p=0,b=0,u=0;long sum=0;
  for(Group x:g){int n=x.members.size();switch(x.source){case SIGNED_CURRENT:c+=n;break;case SIGNED_PREVIOUS:p+=n;break;case BUNDLED_ARCHIVE:b+=n;break;default:u+=n;break;}sum=Math.addExact(sum,x.bytes);}
  current=c;previous=p;bundled=b;unavailable=u;selectedBytes=sum;
 }
 static CatalogStorageInventory read(Probe probe)throws Exception{
  Set<String> seen=new HashSet<>();List<Group> groups=new ArrayList<>();List<String> representatives=new ArrayList<>();List<CatalogReadSelection.Selected> selections=new ArrayList<>();
  for(String id:CatalogDatasetSpec.priority()){
   if(seen.contains(id))continue;List<String> family=CatalogDatasetSpec.family(id);seen.addAll(family);
   Group group=null;CatalogReadSelection.Selected held=null;
   try{
    CatalogReadSelection.Selected chosen=probe.select(id);
    if(chosen!=null&&chosen.source!=CatalogReadSelection.Source.UNAVAILABLE){
     boolean signed=chosen.source==CatalogReadSelection.Source.SIGNED_CURRENT||chosen.source==CatalogReadSelection.Source.SIGNED_PREVIOUS;
     long bytes=0;for(String member:family){
      if(!chosen.includes(member))throw new IOException("partial family");
      if(signed){Path f=chosen.signedPath(member);if(!Files.isRegularFile(f,LinkOption.NOFOLLOW_LINKS))throw new IOException("not regular");long n=Files.size(f);CatalogDatasetSpec spec=CatalogDatasetSpec.ALL.get(member);if(n<spec.min||n>spec.max)throw new IOException("asset bounds");bytes=Math.addExact(bytes,n);}
     }
     probe.require(chosen,id);
     group=new Group(family,chosen.source,chosen.generation,bytes);held=chosen;
    }
   }catch(Exception unavailable){/* Keep unknown distinct from empty. */}
   if(group==null)group=new Group(family,CatalogReadSelection.Source.UNAVAILABLE,0,0);
   groups.add(group);representatives.add(id);selections.add(held);
  }
  if(!seen.equals(CatalogDatasetSpec.ALL.keySet()))throw new IOException("inventory coverage");
  // Recheck all signed families before publishing, so a changed snapshot
  // cannot be combined with a stale result in this inventory.
  // Readers still make independent selections on use.
  for(int i=0;i<groups.size();i++){
   CatalogReadSelection.Selected selected=selections.get(i);
   if(selected==null||selected.source==CatalogReadSelection.Source.BUNDLED_ARCHIVE)continue;
   try{probe.require(selected,representatives.get(i));}
   catch(Exception changed){groups.set(i,new Group(groups.get(i).members,CatalogReadSelection.Source.UNAVAILABLE,0,0));}
  }
  return new CatalogStorageInventory(groups);
 }
 static final class Legacy{final int count;final long bytes;Legacy(int c,long b){count=c;bytes=b;}}
 static Legacy legacy(File root)throws IOException{
  File dir=root.getCanonicalFile();File[] entries=dir.listFiles();if(entries==null)throw new IOException("legacy unavailable");int count=0;long bytes=0;
  for(File f:entries){
   boolean known=false;for(String id:ReferenceCacheInspector.BASES)if(f.getName().matches(java.util.regex.Pattern.quote(id)+"-[a-f0-9]{16}\\.sqlite")){known=true;break;}
   if(!known||!Files.isRegularFile(f.toPath(),LinkOption.NOFOLLOW_LINKS)||!f.getAbsoluteFile().equals(f.getCanonicalFile())||!dir.equals(f.getCanonicalFile().getParentFile()))continue;
   count++;bytes=Math.addExact(bytes,f.length());
  }
  return new Legacy(count,bytes);
 }
}
