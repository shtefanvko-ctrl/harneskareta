package org.microcore.genesis.lab;
import java.io.*;
import java.nio.*;
import java.nio.channels.*;
import java.nio.file.*;
import java.util.*;
import static java.nio.file.StandardOpenOption.*;
import static java.nio.file.LinkOption.NOFOLLOW_LINKS;

/** Store signed envelopes, not unauthenticated decoded descriptors. Caller supplies owner pinned by successful nativePair. */
final class CatalogTrustStore {
    interface Verify {CatalogReceipt verify(byte[] raw,byte[] sig,String pinned,CatalogReceipt prior);}
    interface Ready {boolean allReadable(CatalogReceipt receipt)throws IOException;}
    static final class Envelope {
        private final byte[] raw,sig;
        Envelope(byte[] raw,byte[] sig){
            if(raw==null||raw.length<1||raw.length>8192||sig==null||sig.length!=64)throw new IllegalArgumentException("manifest envelope");
            this.raw=raw.clone();this.sig=sig.clone();
        }
    }
    static final class View {
        final CatalogReceipt highest,readable;private final Envelope highEnv,readEnv;
        private final CatalogReceipt seed,obd,geo;private final Envelope seedEnv,obdEnv,geoEnv;
        private View(CatalogReceipt h,CatalogReceipt r,Envelope he,Envelope re,CatalogReceipt s,Envelope se,CatalogReceipt o,Envelope oe,CatalogReceipt g,Envelope ge){
            highest=h;readable=r;highEnv=he;readEnv=re;seed=s;seedEnv=se;obd=o;obdEnv=oe;geo=g;geoEnv=ge;
        }
        CatalogReceipt retained(String id){
            if(CatalogPayloadScope.SEED.permits(id))return seed;
            if(CatalogPayloadScope.OBD.permits(id))return obd;
            if(CatalogPayloadScope.GEO.permits(id))return geo;
            return null;
        }
    }
    private final Path root,file; private final String owner;private final Verify verifier;private final CatalogPartWriter.Sync sync;
    CatalogTrustStore(Path root,String owner,Verify verify,CatalogPartWriter.Sync sync)throws IOException{
        if(!CatalogDatasetSpec.digest(owner))throw new IOException("unpaired owner");
        this.owner=owner;this.root=root.toAbsolutePath().normalize();this.file=this.root.resolve("catalog-trust-v1");
        this.verifier=Objects.requireNonNull(verify);this.sync=Objects.requireNonNull(sync);
        Files.createDirectories(this.root);
        if(!Files.isDirectory(this.root,NOFOLLOW_LINKS)||!this.root.equals(this.root.toRealPath()))throw new IOException("unsafe trust root");
    }
    private CatalogReceipt checked(Envelope e,CatalogReceipt prior)throws IOException{
        if(e==null)return null;
        CatalogReceipt r=verifier.verify(e.raw.clone(),e.sig.clone(),owner,prior);
        if(r==null||!owner.equals(r.owner)||!r.canFollow(prior))throw new IOException("unverified envelope");
        return r;
    }
    private static Envelope readEnvelope(DataInputStream in)throws IOException{
        int n=in.readInt();if(n==0)return null;if(n<1||n>8192)throw new IOException("invalid envelope size");
        byte[] raw=new byte[n],sig=new byte[64];in.readFully(raw);in.readFully(sig);return new Envelope(raw,sig);
    }
    private static void envelope(DataOutputStream out,Envelope e)throws IOException{
        if(e==null){out.writeInt(0);return;}
        out.writeInt(e.raw.length);out.write(e.raw);out.write(e.sig);
    }
    private View readLocked()throws IOException{
        if(!Files.exists(file,NOFOLLOW_LINKS))return new View(null,null,null,null,null,null,null,null,null,null);
        if(!Files.isRegularFile(file,NOFOLLOW_LINKS)||Files.size(file)>42000)throw new IOException("invalid trust file");
        try(DataInputStream in=new DataInputStream(Files.newInputStream(file,READ,NOFOLLOW_LINKS))){
            int version=in.readInt();
            if((version!=0x4d434331&&version!=0x4d434332&&version!=0x4d434333)||!owner.equals(in.readUTF()))throw new IOException("trust format or owner changed");
            Envelope high=readEnvelope(in),read=readEnvelope(in);
            Envelope seed=version>=0x4d434332?readEnvelope(in):null,obd=version>=0x4d434332?readEnvelope(in):null;
            Envelope geo=version==0x4d434333?readEnvelope(in):null;
            if(high==null||version==0x4d434333&&geo==null||in.read()!=-1)throw new IOException("invalid trust record");
            CatalogReceipt h=checked(high,null),r=checked(read,null),s=checked(seed,null),o=checked(obd,null),g=checked(geo,null);
            CatalogReceipt[] history={r,s,o,g};
            for(CatalogReceipt prior:history){
                if(prior==null)continue;
                if(!h.canFollow(prior))throw new IOException("inconsistent trusted history");
                for(CatalogReceipt other:history)
                    if(other!=null&&prior.generation==other.generation&&!prior.same(other))throw new IOException("equivocal retained history");
            }
            return new View(h,r,high,read,s,seed,o,obd,g,geo);
        }
    }
    private void persist(View v)throws IOException{
        Path tmp=root.resolve("catalog-trust-v1.tmp");
        if(Files.exists(tmp,NOFOLLOW_LINKS)){
            if(!Files.isRegularFile(tmp,NOFOLLOW_LINKS))throw new IOException("unsafe trust temp");
            Files.delete(tmp);
        }
        ByteArrayOutputStream bytes=new ByteArrayOutputStream();
        try(DataOutputStream out=new DataOutputStream(bytes)){boolean geo=v.geoEnv!=null,extended=geo||v.seedEnv!=null||v.obdEnv!=null;out.writeInt(geo?0x4d434333:extended?0x4d434332:0x4d434331);out.writeUTF(owner);envelope(out,v.highEnv);envelope(out,v.readEnv);if(extended){envelope(out,v.seedEnv);envelope(out,v.obdEnv);}if(geo)envelope(out,v.geoEnv);}
        try(FileChannel c=FileChannel.open(tmp,CREATE_NEW,WRITE,NOFOLLOW_LINKS)){
            ByteBuffer b=ByteBuffer.wrap(bytes.toByteArray());while(b.hasRemaining())c.write(b);c.force(true);
        }
        Files.move(tmp,file,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
        sync.directory(root);
        View actual=readLocked();
        if(!v.highest.same(actual.highest)||!same(v.readable,actual.readable)||!same(v.seed,actual.seed)||!same(v.obd,actual.obd)||!same(v.geo,actual.geo))throw new IOException("trust readback differs");
    }
    private static boolean same(CatalogReceipt a,CatalogReceipt b){return a==null?b==null:a.same(b);}
    private interface Operation<T>{T run()throws IOException;}
    private <T>T locked(Operation<T> op)throws IOException{
        try(FileChannel ch=FileChannel.open(root.resolve("catalog-trust.lock"),CREATE,WRITE,NOFOLLOW_LINKS);FileLock lock=ch.tryLock()){
            if(lock==null)throw new IOException("trust busy");return op.run();
        }catch(OverlappingFileLockException e){throw new IOException("trust busy",e);}
    }
    View restore()throws IOException{return locked(()->{sync.directory(root);return readLocked();});}
    View adopt(Envelope next)throws IOException{
        return locked(()->{
            // A prior failed directory sync must be retried even for the same envelope.
            sync.directory(root);View old=readLocked();
            CatalogReceipt h=checked(next,old.highest);
            if(h==null)throw new IOException("missing envelope");
            if(h.same(old.highest))return old;
            View v=new View(h,old.readable,next,old.readEnv,old.seed,old.seedEnv,old.obd,old.obdEnv,old.geo,old.geoEnv);persist(v);return v;
        });
    }
    View promote(CatalogReceipt expected,Ready ready)throws IOException{
        return locked(()->{
            sync.directory(root);View old=readLocked();
            if(old.highest==null||!old.highest.same(expected)||!ready.allReadable(old.highest))throw new IOException("generation not completely readable");
            if(old.highest.same(old.readable))return old;
            View v=new View(old.highest,old.highest,old.highEnv,old.highEnv,old.seed,old.seedEnv,old.obd,old.obdEnv,old.geo,old.geoEnv);persist(v);return v;
        });
    }
    /** Semantic reader check occurs before this call (it reads this trust file).
     * Revalidate exact authenticated bytes under the publication lock; no nested bridge lock.
     * Only explicitly completed independent families are retained; never a network rollback.
     */
    View promotePartial(CatalogReceipt expected,CatalogPayloadScope scope,Ready exact)throws IOException{
        if(scope==null||scope==CatalogPayloadScope.FULL)throw new IOException("not an independent retained family");
        return locked(()->{
            sync.directory(root);View old=readLocked();
            if(old.highest==null||!old.highest.same(expected)||!exact.allReadable(old.highest))throw new IOException("family not completely readable");
            CatalogReceipt prior=old.retained(scope.familyId());
            if(old.highest.same(prior))return old;
            boolean seed=scope==CatalogPayloadScope.SEED,obd=scope==CatalogPayloadScope.OBD,geo=scope==CatalogPayloadScope.GEO;
            View v=new View(old.highest,old.readable,old.highEnv,old.readEnv,
                seed?old.highest:old.seed,seed?old.highEnv:old.seedEnv,
                obd?old.highest:old.obd,obd?old.highEnv:old.obdEnv,
                geo?old.highest:old.geo,geo?old.highEnv:old.geoEnv);
            persist(v);return v;
        });
    }
}
