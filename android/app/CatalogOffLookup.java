package org.microcore.genesis.lab;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import java.nio.file.*;
import java.io.*;
import java.util.*;
/** Worker-side downloaded catalog route; never falls back to a mixture of embedded and downloaded assets. */
final class CatalogOffLookup {
    enum Outcome{FOUND,NOT_FOUND,UNAVAILABLE,INVALID_CODE}
    static final class Result{
        final Outcome outcome;final CatalogVerifiedResolver.State freshness;final long generation,total;final String[] row;
        Result(Outcome o,CatalogVerifiedResolver.State f,long g,long t,String[] row){outcome=o;freshness=f;generation=g;total=t;this.row=row==null?null:row.clone();}
    }
    private final CatalogTrustStore trust;private final CatalogVerifiedResolver resolver;
    private final CatalogOffIndex.StatsReader stats;
    private String validatedKey="";private Map<String,Path> validatedPaths=Collections.emptyMap();private CatalogOffIndex index;
    CatalogOffLookup(CatalogTrustStore trust,CatalogVerifiedResolver resolver,CatalogOffIndex.StatsReader stats){
        this.trust=trust;this.resolver=resolver;this.stats=stats;
    }
    private static Result unavailable(Outcome o){return new Result(o,CatalogVerifiedResolver.State.UNAVAILABLE,0,0,null);}
    private boolean validateFamily(CatalogVerifiedResolver.Result family)throws Exception{
        String key=family.owner+"|"+family.generation+"|"+family.manifestDigest;
        if(index!=null&&validatedKey.equals(key)&&validatedPaths.equals(family.files))return true;
        Path indexPath=family.files.get("off-mobile-barcode-shards");
        if(Files.size(indexPath)>CatalogDatasetSpec.MIB)throw new IOException("index bounds");
        CatalogOffIndex candidate=CatalogOffIndex.parse(Files.readAllBytes(indexPath));
        candidate.verify(family.files,stats);
        index=candidate;validatedKey=key;validatedPaths=family.files;return true;
    }
    // Reuse the exact block decoder with a previously selected and validated
    // family. The caller must revalidate that selection after the read.
    static String[] readExact(Path path,String code)throws Exception{
        if(!PackedBarcode.validCode(code)||!Files.isRegularFile(path,LinkOption.NOFOLLOW_LINKS))
            throw new IOException("OFF shard unavailable");
        try(SQLiteDatabase db=SQLiteDatabase.openDatabase(path.toString(),null,SQLiteDatabase.OPEN_READONLY);
            Cursor c=db.rawQuery("SELECT first_code,last_code,records,raw_bytes,payload FROM blocks WHERE prefix=? AND first_code<=? ORDER BY first_code DESC LIMIT 1",new String[]{PackedBarcode.prefix(code),code})){
            return c.moveToFirst()?PackedBarcode.find(code,c.getString(0),c.getString(1),c.getInt(2),c.getInt(3),c.getBlob(4)):null;
        }
    }
    synchronized Result find(String code){
        if(!PackedBarcode.validCode(code))return unavailable(Outcome.INVALID_CODE);
        try{
            CatalogVerifiedResolver.Result family=resolver.resolveValidated("off-attribution",trust.restore(),this::validateFamily);
            if(family.state==CatalogVerifiedResolver.State.UNAVAILABLE)return unavailable(Outcome.UNAVAILABLE);
            CatalogOffIndex.Shard s=index.select(code);
            String[] row=null;
            if(s!=null){
                Path path=family.files.get(s.id);
                row=readExact(path,code);
            }
            return new Result(row==null?Outcome.NOT_FOUND:Outcome.FOUND,family.state,family.generation,index.total,row);
        }catch(Exception e){index=null;validatedKey="";validatedPaths=Collections.emptyMap();return unavailable(Outcome.UNAVAILABLE);}
    }
}
