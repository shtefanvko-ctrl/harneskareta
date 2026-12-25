package org.microcore.genesis.lab;
import android.content.Context;import android.database.sqlite.SQLiteDatabase;import java.io.*;import java.security.MessageDigest;import java.util.*;import java.nio.charset.StandardCharsets;
/** Complete geo family, not a mixture of standalone companion revisions. */
final class CatalogGeoFamily{
 static final String ID="national-geo", ARCHIVE_SHA="57ddbb316b33e45f7141ab06c1632a99f07e53eed6d92c6df2eb004eeea8c03a";
 static final long ARCHIVE_SIZE=25653248;
 private static final Map<String,String> SHA;
 static{Map<String,String> m=new HashMap<>();m.put("kz-city-region-boundaries","7c09ddbc1e9d6d070432c46f2f2d11d27f91e9f9310a2b1230fd62dba3393bcd");m.put("osk-open-places","53b00d64a3c0f9ac63f68a22272e50f6be83b002fc468faa4caf1cdd5d1ee527");m.put("osk-overview","fe9345165fd7388530f7809da507f41cd323f64a62aed9c6670a28a7a2291f83");m.put("osm-attribution","af015f65e781775924bbd63408846fe5721adf04642600c64b3f732829bf7e50");SHA=Collections.unmodifiableMap(m);}
 static byte[] companion(CatalogReaderBridge bridge,CatalogReadSelection.Selected chosen,String id)throws Exception{
  CatalogDatasetSpec spec=CatalogDatasetSpec.ALL.get(id);
  if(spec==null||!SHA.containsKey(id)||!chosen.includes(id))throw new IOException("geo companion unavailable");
  byte[] raw;try(InputStream in=bridge.openCompanion(chosen,id);ByteArrayOutputStream b=new ByteArrayOutputStream()){
   byte[] buf=new byte[8192];long count=0;for(int n;(n=in.read(buf))!=-1;){count+=n;if(count>spec.max)throw new IOException("geo companion too large");b.write(buf,0,n);}raw=b.toByteArray();
  }
  if(raw.length<spec.min)throw new IOException("geo companion missing");
  if(chosen.source==CatalogReadSelection.Source.BUNDLED_ARCHIVE){
   StringBuilder h=new StringBuilder();for(byte x:MessageDigest.getInstance("SHA-256").digest(raw))h.append(String.format(Locale.ROOT,"%02x",x&255));
   if(!SHA.get(id).equals(h.toString()))throw new IOException("geo archive companion mismatch");
  }
  return raw;
 }
 static String verifyAttribution(CatalogReaderBridge bridge,CatalogReadSelection.Selected chosen)throws Exception{
  // Signed selection has semantic readiness across all five; the sealed
  // legacy fallback checks all four exact companion hashes before any result.
  if(chosen.source==CatalogReadSelection.Source.BUNDLED_ARCHIVE)
   for(String id:SHA.keySet())if(!id.equals("osm-attribution"))companion(bridge,chosen,id);
  String text=StandardCharsets.UTF_8.newDecoder().decode(java.nio.ByteBuffer.wrap(companion(bridge,chosen,"osm-attribution"))).toString();
  if(text.trim().isEmpty())throw new IOException("geo attribution absent");return text;
 }
 static SQLiteDatabase open(Context app,CatalogReaderBridge bridge,CatalogReadSelection.Selected chosen)throws Exception{
  return chosen.source==CatalogReadSelection.Source.BUNDLED_ARCHIVE?SQLiteDatabase.openDatabase(CatalogSealedArchive.open(app,ID,ARCHIVE_SIZE,ARCHIVE_SHA).getAbsolutePath(),null,SQLiteDatabase.OPEN_READONLY):bridge.openSignedDatabase(chosen,ID);
 }
}
