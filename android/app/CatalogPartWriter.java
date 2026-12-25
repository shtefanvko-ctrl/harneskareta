package org.microcore.genesis.lab;
import java.io.*;
import java.nio.*;
import java.nio.channels.*;
import java.nio.file.*;
import java.util.*;
import static java.nio.file.StandardOpenOption.*;
import static java.nio.file.LinkOption.NOFOLLOW_LINKS;

/** App-private, single owner per controller. No data visible without verified durable marker. */
final class CatalogPartWriter {
    interface Verifier {int status(Path path,CatalogReceipt.Entry entry);}
    interface Sync {void directory(Path path)throws IOException;}
    static final Sync FSYNC=p->{try(FileChannel fc=FileChannel.open(p,READ)){fc.force(true);}};
    static final int CHUNK=65536;
    private final Path root;private final Verifier verifier;private final Sync sync;
    CatalogPartWriter(Path root,Verifier verifier,Sync sync)throws IOException{
        this.root=root.toAbsolutePath().normalize();this.verifier=Objects.requireNonNull(verifier);
        this.sync=Objects.requireNonNull(sync);
        Files.createDirectories(this.root);
        if(!Files.isDirectory(this.root,NOFOLLOW_LINKS)||!this.root.equals(this.root.toRealPath()))throw new IOException("unsafe catalog root");
    }
    private Path dir(CatalogReceipt.Entry e)throws IOException{
        Path p=root.resolve(e.spec.id);Files.createDirectories(p);
        if(!Files.isDirectory(p,NOFOLLOW_LINKS)||!p.equals(p.toRealPath()))throw new IOException("unsafe dataset directory");
        return p;
    }
    private Path path(CatalogReceipt.Entry e,String suffix)throws IOException{return dir(e).resolve(e.basename()+suffix);}
    private static long size(Path p)throws IOException{
        if(!Files.exists(p,NOFOLLOW_LINKS))return 0;
        if(!Files.isRegularFile(p,NOFOLLOW_LINKS))throw new IOException("unsafe catalog file");
        return Files.size(p);
    }
    long usableSpace()throws IOException{return Files.getFileStore(root).getUsableSpace();}
    long written(CatalogReceipt.Entry e)throws IOException{
        long n=size(path(e,".part"));if(n>e.size)throw new IOException("oversized partial");return n;
    }
    void append(CatalogReceipt.Entry e,long offset,byte[] payload)throws IOException{
        if(payload==null||payload.length==0||payload.length>CHUNK||offset<0||offset>e.size-payload.length)
            throw new IOException("invalid chunk range");
        try(FileChannel gate=FileChannel.open(path(e,".publish.lock"),CREATE,WRITE,NOFOLLOW_LINKS);FileLock publish=gate.tryLock()){
            if(publish==null||Files.exists(path(e,".ready"),NOFOLLOW_LINKS))throw new IOException("publication busy or ready exists");
            appendLocked(e,offset,payload);
        }catch(OverlappingFileLockException ex){throw new IOException("publication busy",ex);}
    }
    private void appendLocked(CatalogReceipt.Entry e,long offset,byte[] payload)throws IOException{
        Path part=path(e,".part");
        try(FileChannel ch=FileChannel.open(part,CREATE,READ,WRITE,NOFOLLOW_LINKS);FileLock lock=ch.tryLock()){
            if(lock==null||ch.size()!=offset)throw new IOException("partial offset changed");
            ch.position(offset);ByteBuffer b=ByteBuffer.wrap(payload);while(b.hasRemaining())ch.write(b);ch.force(true);
        }catch(OverlappingFileLockException ex){throw new IOException("partial busy",ex);}
    }
    private byte[] marker(CatalogReceipt.Entry e){return (e.spec.id+"|"+e.basename()+"\n").getBytes(java.nio.charset.StandardCharsets.US_ASCII);}
    private boolean markerValid(Path p,CatalogReceipt.Entry e)throws IOException{
        byte[] expected=marker(e);if(size(p)!=expected.length)return false;
        return Arrays.equals(Files.readAllBytes(p),expected);
    }
    Path readable(CatalogReceipt.Entry e)throws IOException{
        Path ready=path(e,".ready"),commit=path(e,".ready.commit");
        if(size(ready)!=e.size||!markerValid(commit,e))return null;
        // Re-sync after any interrupted marker publication before exposing a file.
        sync.directory(ready.getParent());sync.directory(root);
        return verifier.status(ready,e)==1?ready:null;
    }
    /** Single controller calls publish/recover; no overwrite of an existing verified file. */
    boolean publish(CatalogReceipt.Entry e)throws IOException{
        try(FileChannel gate=FileChannel.open(path(e,".publish.lock"),CREATE,WRITE,NOFOLLOW_LINKS);FileLock lock=gate.tryLock()){
            if(lock==null)throw new IOException("publication busy");return publishLocked(e);
        }catch(OverlappingFileLockException ex){throw new IOException("publication busy",ex);}
    }
    private boolean publishLocked(CatalogReceipt.Entry e)throws IOException{
        Path part=path(e,".part"),ready=path(e,".ready");
        if(Files.exists(ready,NOFOLLOW_LINKS))return recoverLocked(e);
        if(size(part)!=e.size)return false;
        try(FileChannel ch=FileChannel.open(part,READ,WRITE,NOFOLLOW_LINKS);FileLock lock=ch.tryLock()){
            if(lock==null||ch.size()!=e.size||verifier.status(part,e)!=1)return false;
            ch.force(true);
            if(Files.exists(ready,NOFOLLOW_LINKS))return false;
            Files.move(part,ready,StandardCopyOption.ATOMIC_MOVE);
        }catch(OverlappingFileLockException ex){throw new IOException("partial busy",ex);}
        return recoverLocked(e);
    }
    /** A lone .ready is not readable; explicit recovery verifies and durably publishes it. */
    boolean recover(CatalogReceipt.Entry e)throws IOException{
        try(FileChannel gate=FileChannel.open(path(e,".publish.lock"),CREATE,WRITE,NOFOLLOW_LINKS);FileLock lock=gate.tryLock()){
            if(lock==null)throw new IOException("publication busy");return recoverLocked(e);
        }catch(OverlappingFileLockException ex){throw new IOException("publication busy",ex);}
    }
    private boolean recoverLocked(CatalogReceipt.Entry e)throws IOException{
        Path ready=path(e,".ready"),commit=path(e,".ready.commit"),pending=path(e,".ready.commit.tmp");
        if(size(ready)!=e.size||verifier.status(ready,e)!=1)return false;
        try(FileChannel ch=FileChannel.open(ready,READ,WRITE,NOFOLLOW_LINKS)){ch.force(true);}
        sync.directory(ready.getParent());sync.directory(root);
        if(!markerValid(commit,e)){
            // Only reached after exact content verification and fsync. Safely rebuild
            // damaged publication metadata, not data bytes.
            discardMarker(commit);sync.directory(ready.getParent());sync.directory(root);
            // prior temp marker only, never delete a data file
            if(Files.exists(pending,NOFOLLOW_LINKS)){
                if(!Files.isRegularFile(pending,NOFOLLOW_LINKS))throw new IOException("unsafe marker temp");
                Files.delete(pending);
            }
            try(FileChannel ch=FileChannel.open(pending,CREATE_NEW,WRITE,NOFOLLOW_LINKS)){
                ByteBuffer b=ByteBuffer.wrap(marker(e));while(b.hasRemaining())ch.write(b);ch.force(true);
            }
            Files.move(pending,commit,StandardCopyOption.ATOMIC_MOVE);
        }
        sync.directory(ready.getParent());sync.directory(root);
        return readable(e)!=null;
    }
    /**
     * Prepare one exact signed entry for network repair. No request should be issued while
     * an existing ready file cannot be verified. Preserve one proven-bad copy, not a valid
     * earlier generation. Caller has already obtained explicit network-policy consent.
     */
    void prepareDownload(CatalogReceipt.Entry e)throws IOException{
        try(FileChannel gate=FileChannel.open(path(e,".publish.lock"),CREATE,WRITE,NOFOLLOW_LINKS);FileLock lock=gate.tryLock()){
            if(lock==null)throw new IOException("publication busy");
            Path ready=path(e,".ready"),commit=path(e,".ready.commit"),bad=path(e,".corrupt");
            if(!Files.exists(ready,NOFOLLOW_LINKS)){
                // A marker without data is not a valid publication.
                discardMarker(commit);sync.directory(ready.getParent());sync.directory(root);return;
            }
            if(!Files.isRegularFile(ready,NOFOLLOW_LINKS)||verifier.status(ready,e)!=0)
                throw new IOException("ready verification unavailable or already valid");
            if(Files.exists(bad,NOFOLLOW_LINKS)){
                if(!Files.isRegularFile(bad,NOFOLLOW_LINKS)||verifier.status(bad,e)!=0)
                    throw new IOException("existing quarantine not proven corrupt");
                Files.delete(bad); // exact proven-invalid quarantine only
            }
            // Remove marker before relocating the damaged data. Interruption leaves a
            // non-readable ready file or an absent ready file; neither can be published.
            discardMarker(commit);sync.directory(ready.getParent());sync.directory(root);
            Files.move(ready,bad,StandardCopyOption.ATOMIC_MOVE);
            sync.directory(ready.getParent());sync.directory(root);
        }catch(OverlappingFileLockException ex){throw new IOException("publication busy",ex);}
    }
    private static void discardMarker(Path marker)throws IOException{
        if(Files.exists(marker,NOFOLLOW_LINKS)){
            if(!Files.isRegularFile(marker,NOFOLLOW_LINKS))throw new IOException("unsafe marker");
            Files.delete(marker);
        }
    }
    /**
     * Remove only an exact already-proven-corrupt quarantine after a replacement
     * has a durable marker and matching bytes. Optional storage recovery; no
     * general cache eviction, no removal of a previous valid generation.
     */
    boolean cleanupRepaired(CatalogReceipt.Entry e){
        try(FileChannel gate=FileChannel.open(path(e,".publish.lock"),CREATE,WRITE,NOFOLLOW_LINKS);FileLock lock=gate.tryLock()){
            if(lock==null)return false;
            Path bad=path(e,".corrupt");
            if(!Files.exists(bad,NOFOLLOW_LINKS))return true;
            if(!Files.isRegularFile(bad,NOFOLLOW_LINKS)||readable(e)==null||verifier.status(bad,e)!=0)return false;
            Files.delete(bad);sync.directory(bad.getParent());sync.directory(root);return true;
        }catch(IOException|RuntimeException ex){return false;}
    }
    /** Only a definite mismatch may discard this exact unpublished partial. Never an old ready asset. */
    boolean resetProvenCorrupt(CatalogReceipt.Entry e)throws IOException{
        try(FileChannel gate=FileChannel.open(path(e,".publish.lock"),CREATE,WRITE,NOFOLLOW_LINKS);FileLock lock=gate.tryLock()){
            if(lock==null||Files.exists(path(e,".ready"),NOFOLLOW_LINKS))return false;
            return resetLocked(e);
        }catch(OverlappingFileLockException ex){throw new IOException("publication busy",ex);}
    }
    private boolean resetLocked(CatalogReceipt.Entry e)throws IOException{
        Path p=path(e,".part");if(size(p)!=e.size)return false;
        try(FileChannel ch=FileChannel.open(p,READ,WRITE,NOFOLLOW_LINKS);FileLock lock=ch.tryLock()){
            if(lock==null||verifier.status(p,e)!=0)return false;
            ch.truncate(0);ch.force(true);return true;
        }catch(OverlappingFileLockException ex){throw new IOException("partial busy",ex);}
    }
}
