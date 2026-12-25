package org.microcore.genesis.lab;
import java.nio.file.Path;
import java.util.*;
/** Cache successful native verification only under a reliable protected-file change stamp.
    Missing stamp falls back to full verification; never uses mtime/size alone. */
final class CatalogStampVerifier implements CatalogPartWriter.Verifier {
    interface Stamp {String read(Path p);}
    private static final class Verified {
        final long size;final String digest,stamp;
        Verified(CatalogReceipt.Entry e,String stamp){size=e.size;digest=e.digest;this.stamp=stamp;}
        boolean matches(CatalogReceipt.Entry e,String x){return size==e.size&&digest.equals(e.digest)&&stamp.equals(x);}
    }
    private final CatalogPartWriter.Verifier full;private final Stamp stamp;
    private final LinkedHashMap<Path,Verified> checked=new LinkedHashMap<Path,Verified>(32,0.75f,true){
        @Override protected boolean removeEldestEntry(Map.Entry<Path,Verified> e){return size()>128;}
    };
    CatalogStampVerifier(CatalogPartWriter.Verifier full,Stamp stamp){this.full=Objects.requireNonNull(full);this.stamp=Objects.requireNonNull(stamp);}
    @Override public synchronized int status(Path p,CatalogReceipt.Entry e){
        Path key=p.toAbsolutePath().normalize();
        try{
            String before=stamp.read(key);Verified prior=checked.get(key);
            // A full verify for .part is never bypassed.
            boolean ready=key.getFileName().toString().endsWith(".ready");
            if(ready&&before!=null&&prior!=null&&prior.matches(e,before))return 1;
            checked.remove(key);
            int result=full.status(key,e);
            if(result!=1)return result==0?0:-1;
            String after=stamp.read(key);
            if(before!=null&&after!=null&&!before.equals(after))return -1;
            if(ready&&before!=null&&before.equals(after))checked.put(key,new Verified(e,after));
            return 1;
        }catch(RuntimeException ex){checked.remove(key);return -1;}
    }
}
