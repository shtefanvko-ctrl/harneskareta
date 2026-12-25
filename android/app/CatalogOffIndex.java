package org.microcore.genesis.lab;
import java.io.*;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.*;
import org.json.*;
/** Semantic index check after BLAKE3-signed family resolution, independent of fixed count. */
final class CatalogOffIndex {
    static final class Shard{
        final String id,sha,first,last;final long size,records,blocks,payload;
        Shard(String id,String sha,String first,String last,long size,long records,long blocks,long payload){
            this.id=id;this.sha=sha;this.first=first;this.last=last;this.size=size;this.records=records;this.blocks=blocks;this.payload=payload;
        }
    }
    static final class Stats{
        final long blocks,records,payload;final String first,last;
        Stats(long blocks,long records,String first,String last,long payload){this.blocks=blocks;this.records=records;this.first=first;this.last=last;this.payload=payload;}
    }
    static final class SemanticMismatch extends IOException {SemanticMismatch(String message){super(message);}}
    interface StatsReader{Stats read(Path path)throws Exception;}
    final List<Shard> shards;final long total,named,unnamed;final String source,license,sourceUrl;
    private CatalogOffIndex(List<Shard> shards,long total,long named,long unnamed,String source,String license,String sourceUrl){
        this.shards=Collections.unmodifiableList(shards);this.total=total;this.named=named;this.unnamed=unnamed;this.source=source;this.license=license;this.sourceUrl=sourceUrl;
    }
    private static String text(JSONObject o,String name,int max)throws JSONException{
        Object x=o.get(name);if(!(x instanceof String)||((String)x).isEmpty()||((String)x).length()>max)throw new JSONException("invalid "+name);return (String)x;
    }
    private static long number(JSONObject o,String name,long min,long max)throws JSONException{
        Object x=o.get(name);
        if(!(x instanceof Integer)&&!(x instanceof Long))throw new JSONException("not exact integer "+name);
        long n=((Number)x).longValue();if(n<min||n>max)throw new JSONException("bounds "+name);return n;
    }
    private static boolean code(String x){return x!=null&&x.length()>=1&&x.length()<=80&&x.matches("[0-9]+");}
    static CatalogOffIndex parse(byte[] raw)throws JSONException{
        if(raw==null||raw.length==0||raw.length>CatalogDatasetSpec.MIB)throw new JSONException("index bounds");
        String decoded;
        try{decoded=java.nio.charset.StandardCharsets.UTF_8.newDecoder().decode(java.nio.ByteBuffer.wrap(raw)).toString();}
        catch(java.nio.charset.CharacterCodingException e){throw new JSONException("invalid UTF-8");}
        JSONTokener tokener=new JSONTokener(decoded);Object root=tokener.nextValue();
        if(!(root instanceof JSONObject)||tokener.nextClean()!=0)throw new JSONException("invalid index document");
        JSONObject o=(JSONObject)root;
        String source=text(o,"source",256),license=text(o,"license",128),url=text(o,"source_url",1024);
        // Metadata only. Never use this URL to fetch assets.
        if(!source.equals("Open Food Facts mobile export")||!license.equals("ODbL 1.0")||!url.equals("https://openfoodfacts-ds.s3.eu-west-3.amazonaws.com/openfoodfacts-mobile-dump-products.tsv.gz"))
            throw new JSONException("unrecognized provenance");
        long total=number(o,"total_unique_codes",1,60_000_000),named=number(o,"nonempty_name_lists",0,total),unnamed=number(o,"empty_name_lists",0,total);
        if(named+unnamed!=total)throw new JSONException("name coverage");
        JSONArray a=o.getJSONArray("shards");if(a.length()!=3)throw new JSONException("shard count");
        ArrayList<Shard> list=new ArrayList<>();long sum=0;String previous=null;
        for(int i=0;i<3;i++){
            JSONObject s=a.getJSONObject(i);String id="off-mobile-barcode-shard-0"+(i+1);
            if(!text(s,"file",128).equals(id+".sqlite"))throw new JSONException("wrong shard file");
            long size=number(s,"size",100,CatalogDatasetSpec.ALL.get(id).max);
            long records=number(s,"records",1,20_000_000),blocks=number(s,"blocks",1,records),payload=number(s,"payload_bytes",1,size);
            if(records>blocks*256)throw new JSONException("block record capacity");
            String hash=text(s,"sha256",64),first=text(s,"first",80),last=text(s,"last",80);
            if(!CatalogDatasetSpec.digest(hash)||!code(first)||!code(last)||first.compareTo(last)>0||previous!=null&&previous.compareTo(first)>=0)
                throw new JSONException("range/hash");
            list.add(new Shard(id,hash,first,last,size,records,blocks,payload));sum+=records;previous=last;
        }
        if(sum!=total)throw new JSONException("record coverage");return new CatalogOffIndex(list,total,named,unnamed,source,license,url);
    }
    Shard select(String code){
        if(!code(code))return null;
        for(Shard s:shards)if(code.compareTo(s.first)>=0&&code.compareTo(s.last)<=0)return s;return null;
    }
    private static String sha(Path p,long expected)throws Exception{
        MessageDigest d=MessageDigest.getInstance("SHA-256");long count=0;
        try(InputStream in=Files.newInputStream(p,StandardOpenOption.READ,LinkOption.NOFOLLOW_LINKS)){
            byte[] b=new byte[65536];for(int n;(n=in.read(b))!=-1;){count+=n;if(count>expected)throw new IOException("shard length");d.update(b,0,n);}
        }
        if(count!=expected)throw new IOException("shard length");
        StringBuilder s=new StringBuilder(64);for(byte b:d.digest())s.append(String.format(Locale.ROOT,"%02x",b&255));return s.toString();
    }
    /** Caller provides only complete same-generation resolver family. Never a .part or raw asset locator.
        Full content/semantic verification runs on worker; no cache based on filename/size alone. */
    void verify(Map<String,Path> files,StatsReader reader)throws Exception{
        Set<String> expected=new HashSet<>(CatalogDatasetSpec.family("off-attribution"));
        if(files==null||!files.keySet().equals(expected))throw new IOException("incomplete OFF family");
        for(String id:expected){
            Path p=files.get(id);CatalogDatasetSpec spec=CatalogDatasetSpec.ALL.get(id);
            if(p==null||!Files.isRegularFile(p,LinkOption.NOFOLLOW_LINKS)||Files.size(p)<spec.min||Files.size(p)>spec.max)throw new IOException("missing OFF asset");
        }
        for(Shard s:shards){
            Path p=files.get(s.id);
            if(p==null||!Files.isRegularFile(p,LinkOption.NOFOLLOW_LINKS))throw new IOException("OFF shard unavailable");
            if(Files.size(p)!=s.size||!sha(p,s.size).equals(s.sha))throw new SemanticMismatch("OFF shard hash mismatch");
            Stats a=reader.read(p);
            if(a==null||a.blocks!=s.blocks||a.records!=s.records||a.payload!=s.payload||!s.first.equals(a.first)||!s.last.equals(a.last))throw new SemanticMismatch("OFF index differs from database");
        }
    }
}
