package org.microcore.genesis.lab;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import java.io.IOException;
/** Exact sealed archive correction, or authenticated revised schema.
 * Historical records remain visible in all-city mode but excluded locally. */
final class ArchivePricePolicy {
 static final String ORIGINAL="50867bedcb2291ce638bdab16a8ef24afc3cd6a6dfc414c419f0ff985b452f11";
 private static final String SOURCE="https://sheberim.kz/goroda/ust-kamenogorsk/remont-stiralnyh-mashin";
 final boolean legacy,annotated;
 private ArchivePricePolicy(boolean old,boolean a){legacy=old;annotated=a;}
 static ArchivePricePolicy inspect(SQLiteDatabase db,String exactSha)throws IOException{
  if(ORIGINAL.equals(exactSha))return new ArchivePricePolicy(true,false);
  try{
   try(Cursor c=db.rawQuery("SELECT type FROM sqlite_master WHERE name='reference_price_annotations'",null)){
    if(!c.moveToFirst()||!"table".equals(c.getString(0)))return new ArchivePricePolicy(false,false);
   }
   // At least the exact documented two rows must remain excluded. Unknown
   // future revisions with changed identifiers require a new explicit mapping.
   for(int i=0;i<2;i++){
    String id=i==0?"436":"438",period=i==0?"2026-12-19":"2026-12-24";
    String[] args={id,"Замена сливного насоса",period,"Усть-Каменогорск","от 7000",SOURCE,ORIGINAL};
    try(Cursor c=db.rawQuery("SELECT count(*) FROM prices p JOIN reference_price_annotations a ON a.price_id=p.id WHERE p.id=? AND p.item=? AND p.period=? AND p.city=? AND p.price_kzt=? AND p.source_url=? AND a.source_archive_sha256=? AND a.excluded_local_comparison=1 AND length(trim(a.evidence))>0",args)){
     if(!c.moveToFirst()||c.getInt(0)<1)throw new IOException("archive correction incomplete");
    }
   }
   try(Cursor c=db.rawQuery("SELECT count(*) FROM reference_price_annotations a LEFT JOIN prices p ON p.id=a.price_id WHERE p.id IS NULL OR a.excluded_local_comparison IS NULL OR a.excluded_local_comparison<>1 OR a.evidence IS NULL OR length(trim(a.evidence))=0 OR a.source_archive_sha256 IS NULL OR length(a.source_archive_sha256)<>64 OR a.source_archive_sha256 GLOB '*[^0-9a-f]*'",null)){
    if(!c.moveToFirst()||c.getInt(0)!=0)throw new IOException("archive correction invalid");
   }
   return new ArchivePricePolicy(false,true);
  }catch(RuntimeException e){throw new IOException("archive correction schema unavailable",e);}
 }
 String localWhere()throws IOException{
  if(legacy)return " AND p.id NOT IN (436,438)";
  if(annotated)return " AND NOT EXISTS (SELECT 1 FROM reference_price_annotations a WHERE a.price_id=p.id AND a.excluded_local_comparison=1)";
  throw new IOException("локальная применимость архива не подтверждена");
 }
 String warningColumn(){
  if(legacy)return "CASE WHEN p.id IN (436,438) THEN 'Географическая применимость не подтверждена; только историческая запись, не локальная цена.' ELSE '' END";
  if(annotated)return "CASE WHEN EXISTS(SELECT 1 FROM reference_price_annotations a WHERE a.price_id=p.id AND a.excluded_local_comparison=1) THEN 'Географическая применимость не подтверждена; только историческая запись, не локальная цена.' ELSE '' END";
  return "'Локальная применимость не проверена; историческая запись.'";
 }
}
