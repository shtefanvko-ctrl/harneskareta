package org.microcore.genesis.lab;

import java.io.*;
import java.util.*;
import java.security.MessageDigest;

/** Recognises only signed-reference copies, not personal databases. No removal without explicit call. */
final class ReferenceCacheInspector {
    static final String[] BASES={"vpic-raw","national-geo","national-classifiers","national-prices","archive-reference-prices","archive-extras","global-products-mobile","kz-food-products-mobile","open-observed-prices","open-repair-mobile","onet-mobile","nhtsa-recall-mobile","epa-vehicle-mobile","nhtsa-tsb-packed","historical-fuel-guide-mobile","off-mobile-barcode-shard-01","off-mobile-barcode-shard-02","off-mobile-barcode-shard-03","obdex-mobile"};
    static final class OldCopy {final File file;final String digest;final long bytes;OldCopy(File f,String h){file=f;digest=h;bytes=f.length();}}
    static final class Inventory {
        long currentBytes,oldBytes;int currentCount,unverifiedCount;final List<OldCopy> old=new ArrayList<>();
    }
    static String checksum(File file)throws Exception{
        MessageDigest m=MessageDigest.getInstance("SHA-256");try(InputStream in=new FileInputStream(file)){byte[] b=new byte[8192];int n;while((n=in.read(b))!=-1)m.update(b,0,n);}
        StringBuilder s=new StringBuilder();for(byte x:m.digest())s.append(String.format(Locale.ROOT,"%02x",x&255));return s.toString();
    }
    private static String base(String name,Map<String,String> current){
        for(String b:BASES){String digest=current.get(b);if(digest!=null&&digest.matches("[a-f0-9]{64}")&&name.matches(java.util.regex.Pattern.quote(b)+"-[a-f0-9]{16}\\.sqlite"))return b;}
        return null;
    }
    private static boolean regular(File root,File f)throws IOException{
        return f.isFile()&&f.getAbsoluteFile().equals(f.getCanonicalFile())&&root.equals(f.getCanonicalFile().getParentFile());
    }
    static Inventory scan(File dir,Map<String,String> current)throws Exception{
        Inventory out=new Inventory();File root=dir.getCanonicalFile();File[] fs=root.listFiles();if(fs==null)return out;
        for(File f:fs){
            String b=base(f.getName(),current);if(b==null||!regular(root,f))continue;
            String prefix=f.getName().substring(b.length()+1,b.length()+17);
            String actual=checksum(f);
            if(current.get(b).startsWith(prefix)){if(current.get(b).equals(actual)){out.currentCount++;out.currentBytes+=f.length();}else out.unverifiedCount++;continue;}
            if(actual.startsWith(prefix)){OldCopy copy=new OldCopy(f,actual);out.old.add(copy);out.oldBytes+=copy.bytes;}else out.unverifiedCount++;
        }
        return out;
    }
    static long removeConfirmed(File dir,Map<String,String> current,List<OldCopy> approved)throws Exception{
        File root=dir.getCanonicalFile();long bytes=0;
        for(OldCopy copy:approved){
            File f=copy.file;String b=base(f.getName(),current);
            if(b==null||!regular(root,f)||f.length()!=copy.bytes||current.get(b).startsWith(copy.digest.substring(0,16))||!checksum(f).equals(copy.digest))continue;
            if(f.delete())bytes+=copy.bytes;
        }
        return bytes;
    }
}
