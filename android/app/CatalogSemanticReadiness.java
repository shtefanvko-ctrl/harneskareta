package org.microcore.genesis.lab;
import android.database.Cursor;import android.database.sqlite.SQLiteDatabase;
import java.nio.file.*;import java.nio.charset.*;import java.nio.ByteBuffer;import java.io.*;import java.util.*;
import org.json.*;
/** Candidate full semantic gate. Call on worker before promoting all 28 ready signed assets.
    Definite schema/metadata inconsistency returns false; IO/unavailability retries. */
final class CatalogSemanticReadiness implements CatalogTrustStore.Ready {
 private final CatalogVerifiedResolver resolver;
 CatalogSemanticReadiness(CatalogVerifiedResolver r){resolver=r;}
 private static void require(boolean b)throws JSONException{if(!b)throw new JSONException("catalog semantic mismatch");}
 private static byte[] content(Path p,long max)throws IOException{
  if(p==null||!Files.isRegularFile(p,LinkOption.NOFOLLOW_LINKS)||Files.size(p)>max)throw new IOException("missing/oversize companion");
  return Files.readAllBytes(p);
 }
 private static String utf8(Path p,long max)throws IOException,JSONException{
  try{return StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(content(p,max))).toString();}
  catch(CharacterCodingException e){throw new JSONException("invalid UTF8");}
 }
 private static void verifyDb(String id,Path p,Map<String,Set<String>> required)throws JSONException{
  try(SQLiteDatabase db=SQLiteDatabase.openDatabase(p.toString(),null,SQLiteDatabase.OPEN_READONLY)){
   try(Cursor c=db.rawQuery("PRAGMA quick_check",null)){require(c.moveToFirst()&&"ok".equals(c.getString(0))&&!c.moveToNext());}
   for(Map.Entry<String,Set<String>> e:required.entrySet()){
    String table=e.getKey();
    // sqlite_master must describe a real ordinary table, not a view with
    // matching column names or a virtual implementation substituted in its place.
    try(Cursor c=db.rawQuery("SELECT type,sql FROM sqlite_master WHERE name=? COLLATE BINARY",new String[]{table})){
     require(c.moveToFirst()&&"table".equals(c.getString(0))&&c.getString(1)!=null&&
       c.getString(1).trim().toUpperCase(Locale.ROOT).startsWith("CREATE TABLE ")&&!c.moveToNext());
    }
    Set<String> columns=new HashSet<>();
    // Table identifiers are internal fixed constants, never input from manifest.
    try(Cursor c=db.rawQuery("PRAGMA table_info(\""+e.getKey()+"\")",null)){
     while(c.moveToNext())columns.add(c.getString(1));
    }require(columns.containsAll(e.getValue()));
    // The signed manifest asserts complete usable datasets, not empty carrier tables.
    // Read one row without projecting large blobs through CursorWindow.
    try(Cursor c=db.rawQuery("SELECT 1 FROM \""+table+"\" LIMIT 1",null)){
     boolean present=c.moveToFirst();
     require(present||!CatalogSchemaSpec.requiresRows(id,table));
    }
   }
  }
 }
 @Override public boolean allReadable(CatalogReceipt receipt)throws IOException{
  CatalogVerifiedResolver.Result full=resolver.exactAll(receipt);
  if(full.state==CatalogVerifiedResolver.State.UNAVAILABLE)throw new IOException("catalog files not completely readable");
  return validate(full.files);
 }
 boolean familyReady(CatalogVerifiedResolver.Result family)throws IOException{
  if(family.state==CatalogVerifiedResolver.State.UNAVAILABLE)throw new IOException("catalog family unavailable");
  return validate(family.files);
 }
 private boolean validate(Map<String,Path> files)throws IOException{
  try{
   for(Map.Entry<String,Map<String,Set<String>>> e:CatalogSchemaSpec.DB.entrySet())
    if(files.containsKey(e.getKey()))verifyDb(e.getKey(),files.get(e.getKey()),e.getValue());
   if(files.containsKey("kareta-offline-seed"))CatalogCompanionSpec.seed(utf8(files.get("kareta-offline-seed"),8L*1048576));
   if(files.containsKey("kz-city-region-boundaries"))CatalogCompanionSpec.boundaries(utf8(files.get("kz-city-region-boundaries"),16L*1048576));
   if(files.containsKey("osk-open-places"))CatalogCompanionSpec.places(utf8(files.get("osk-open-places"),8L*1048576));
   for(String id:Arrays.asList("obdex-attribution","obdex-license-data","off-attribution","osm-attribution"))
    if(files.containsKey(id))require(!utf8(files.get(id),65536).trim().isEmpty());
   if(files.containsKey("osk-overview")){
    byte[] png=content(files.get("osk-overview"),1048576);CatalogCompanionSpec.png(png);
    // The existing map reader has fixed projection bounds. A merely decodable
    // replacement must not shadow the retained older usable GEO family.
    require(CatalogMapProjectionGuard.known(png));
    android.graphics.BitmapFactory.Options options=new android.graphics.BitmapFactory.Options();
    options.inJustDecodeBounds=true;android.graphics.BitmapFactory.decodeByteArray(png,0,png.length,options);
    require(options.outWidth>0&&options.outHeight>0&&(long)options.outWidth*options.outHeight<=CatalogCompanionSpec.MAX_PIXELS);
    android.graphics.Bitmap bitmap=android.graphics.BitmapFactory.decodeByteArray(png,0,png.length);
    require(bitmap!=null);
    bitmap.recycle();
   }
   if(files.containsKey("off-mobile-barcode-shards")){
    Map<String,Path> off=new HashMap<>();for(String id:CatalogDatasetSpec.family("off-attribution"))off.put(id,files.get(id));
    CatalogOffIndex.parse(content(off.get("off-mobile-barcode-shards"),1048576)).verify(off,new CatalogOffSqliteStats());
   }
   return true;
  }catch(JSONException|android.database.sqlite.SQLiteDatabaseCorruptException|CatalogOffIndex.SemanticMismatch e){return false;}
  catch(android.database.sqlite.SQLiteException e){throw new IOException("SQLite semantic preflight unavailable",e);}
  catch(IOException e){throw e;}
  catch(Exception e){throw new IOException("semantic preflight unavailable",e);}
 }
}
