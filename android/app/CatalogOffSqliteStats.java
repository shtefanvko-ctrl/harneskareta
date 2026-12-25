package org.microcore.genesis.lab;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import java.nio.file.Path;
import java.io.IOException;
/** Android read-only metadata verifier; execute outside the UI thread. */
final class CatalogOffSqliteStats implements CatalogOffIndex.StatsReader{
 public CatalogOffIndex.Stats read(Path p)throws Exception{
  try(SQLiteDatabase db=SQLiteDatabase.openDatabase(p.toString(),null,SQLiteDatabase.OPEN_READONLY)){
   try(Cursor c=db.rawQuery("SELECT count(*),sum(records),min(first_code),max(last_code),sum(length(payload)),min(records),max(records),min(raw_bytes),max(raw_bytes) FROM blocks",null)){
    if(!c.moveToFirst()||c.isNull(1)||c.isNull(2)||c.isNull(3)||c.isNull(4)||c.getLong(5)<1||c.getLong(6)>256||c.getLong(7)<2||c.getLong(8)>1048576)throw new IOException("invalid shard stats");
    return new CatalogOffIndex.Stats(c.getLong(0),c.getLong(1),c.getString(2),c.getString(3),c.getLong(4));
   }
  }
 }
}
