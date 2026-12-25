package org.microcore.genesis.lab;
import android.content.Context;
import android.database.sqlite.SQLiteDatabase;
import android.os.Looper;
import java.io.*;
import java.nio.file.*;
import java.util.*;
/** Worker-only reference read bridge. No download, no cache deletion or UI scheduling.
 * Bundled SQL opening stays on existing SHA-verified path until each pane migrates.
 */
final class CatalogReaderBridge{
 private final Context app;
 private CatalogLocalCache cached;
 private final Map<CatalogReadSelection.Selected,Map<String,String>> readStamps=Collections.synchronizedMap(new WeakHashMap<>());
 CatalogReaderBridge(Context c){app=c.getApplicationContext();}
 private static void worker()throws IOException{
  if(Looper.myLooper()==Looper.getMainLooper())throw new IOException("catalog read requires worker");
 }
 private boolean bundled(String id)throws IOException{
  CatalogDatasetSpec s=CatalogDatasetSpec.ALL.get(id);if(s==null)throw new IOException("unknown asset");
  try(InputStream ignored=app.getAssets().open(s.filename)){return true;}
  catch(IOException e){return false;}
 }
 // Reuse the verifier and semantic cache in this pane only. Always reread
 // the protected pin; a changed/revoked owner or route drops the old instance.
 private synchronized CatalogLocalCache currentCache()throws IOException{
  worker();CatalogPairPin pin=CatalogPairPin.read(app);
  if(pin==null){cached=null;return null;}
  if(cached!=null&&pin.owner.equals(cached.pin.owner)&&pin.route.equals(cached.pin.route))return cached;
  cached=null;CatalogLocalCache opened=CatalogLocalCache.open(app);
  if(opened==null||!pin.owner.equals(opened.pin.owner)||!pin.route.equals(opened.pin.route))throw new IOException("catalog pin changed");
  cached=opened;return cached;
 }
 CatalogReadSelection.Selected select(String id)throws IOException{
  worker();CatalogLocalCache cache=null;
  try{cache=currentCache();}catch(IOException|RuntimeException ignored){synchronized(this){cached=null;}}
  final CatalogLocalCache snapshot=cache;
  CatalogReadSelection.Selected selected=CatalogReadSelection.select(id,snapshot==null?null:snapshot.pin.owner,snapshot==null?null:snapshot::family,this::bundled);
  if(selected.source==CatalogReadSelection.Source.SIGNED_CURRENT||selected.source==CatalogReadSelection.Source.SIGNED_PREVIOUS){
   Map<String,String> stamps=stamps(selected,id);
   if(stamps==null)return CatalogReadSelection.select(id,null,null,this::bundled);
   readStamps.put(selected,stamps);
  }
  return selected;
 }
 // Bind every read to the protected file identities observed at selection.
 // Missing stamp cannot safely authorize a signed result; old sealed archive
 // remains usable, or the source is unavailable if it was not bundled.
 private Map<String,String> stamps(CatalogReadSelection.Selected chosen,String id)throws IOException{
  Map<String,String> value=new LinkedHashMap<>();
  for(String member:CatalogDatasetSpec.family(id)){
   String stamp=CatalogNativeFileVerifier.stamp(chosen.signedPath(member));if(stamp==null||stamp.isEmpty())return null;value.put(member,stamp);
  }
  return value;
 }
 private void requireReadStamps(CatalogReadSelection.Selected chosen,String id)throws IOException{
  Map<String,String> expected=readStamps.get(chosen);
  if(expected==null||!expected.equals(stamps(chosen,id)))throw new IOException("catalog file identity changed; retry read");
 }

 private Path signed(CatalogReadSelection.Selected chosen,String id)throws IOException{
  worker();requireReadStamps(chosen,id);CatalogPairPin now=CatalogPairPin.read(app);
  if(now==null||!now.owner.equals(chosen.owner))throw new IOException("catalog owner changed");
  CatalogLocalCache current=currentCache();if(current==null||!now.owner.equals(current.pin.owner)||!now.route.equals(current.pin.route))throw new IOException("catalog cache unavailable");
  CatalogReadSelection.Selected exact=CatalogReadSelection.select(id,current.pin.owner,current::family,null);
  if(!chosen.sameSigned(exact))throw new IOException("catalog generation changed; retry read");
  requireReadStamps(chosen,id);
  Path p=chosen.signedPath(id);if(!Files.isRegularFile(p,LinkOption.NOFOLLOW_LINKS))throw new IOException("catalog file unavailable");
  return p;
 }
 void requireStillSelected(CatalogReadSelection.Selected chosen,String family)throws IOException{
  worker();if(chosen==null||!chosen.includes(family))throw new IOException("family unavailable");
  if(chosen.source!=CatalogReadSelection.Source.BUNDLED_ARCHIVE)signed(chosen,family);
 }
 SQLiteDatabase openSignedDatabase(CatalogReadSelection.Selected chosen,String id)throws IOException{
  CatalogDatasetSpec spec=CatalogDatasetSpec.ALL.get(id);if(spec==null||!spec.database)throw new IOException("not a catalog database");
  return SQLiteDatabase.openDatabase(signed(chosen,id).toString(),null,SQLiteDatabase.OPEN_READONLY);
 }
 InputStream openCompanion(CatalogReadSelection.Selected chosen,String id)throws IOException{
  worker();CatalogDatasetSpec spec=CatalogDatasetSpec.ALL.get(id);
  if(spec==null||spec.database||!chosen.includes(id))throw new IOException("catalog companion unavailable");
  if(chosen.source==CatalogReadSelection.Source.BUNDLED_ARCHIVE)return app.getAssets().open(spec.filename);
  return Files.newInputStream(signed(chosen,id),StandardOpenOption.READ,LinkOption.NOFOLLOW_LINKS);
 }
}
