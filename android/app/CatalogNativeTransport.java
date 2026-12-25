package org.microcore.genesis.lab;
import java.io.IOException;
import java.nio.*;
import java.util.Objects;
/** JNI session registry contract. Actual native transport implementation is not yet installed. */
final class CatalogNativeTransport implements CatalogDownloadController.Transport {
    private static native long nativeOpen(String stateDirectory,String owner,String route,long priorGeneration,String priorDigest);
    private static native byte[] nativeManifest(long session);
    private static native byte[] nativeChunk(long session,long generation,String id,String digest,long offset,int length);
    private static native void nativeClose(long session);
    private long handle;private boolean fetched;
    private CatalogNativeTransport(long h){handle=h;}
    static CatalogNativeTransport open(String stateDirectory,String owner,String route,CatalogReceipt prior)throws IOException{
        // Route must come from successful native pairing; native session ALSO verifies pinned remote identity.
        if(stateDirectory==null||stateDirectory.isEmpty()||stateDirectory.length()>4096||!CatalogDatasetSpec.digest(owner)
                ||route==null||route.isEmpty()||route.length()>512||prior!=null&&!owner.equals(prior.owner))
            throw new IOException("invalid paired catalog route");
        try{
            long h=nativeOpen(stateDirectory,owner,route,prior==null?0:prior.generation,prior==null?"":prior.digest);
            if(h<=0)throw new IOException("catalog transport unavailable");
            return new CatalogNativeTransport(h);
        }catch(LinkageError|RuntimeException e){throw new IOException("native transport unavailable",e);}
    }
    @Override public synchronized CatalogTrustStore.Envelope manifest()throws IOException{
        if(handle<=0||fetched)throw new IOException("catalog session invalid");
        try{
            byte[] raw=nativeManifest(handle);
            if(raw==null||raw.length<4+1+64||raw.length>4+8192+64)throw new IOException("manifest envelope invalid");
            ByteBuffer b=ByteBuffer.wrap(raw);int len=b.getInt();if(len<1||len>8192||raw.length!=4+len+64)throw new IOException("manifest envelope invalid");
            byte[] manifest=new byte[len],signature=new byte[64];b.get(manifest);b.get(signature);
            fetched=true;return new CatalogTrustStore.Envelope(manifest,signature);
        }catch(LinkageError|RuntimeException e){throw new IOException("native manifest unavailable",e);}
    }
    @Override public synchronized byte[] chunk(long generation,CatalogReceipt.Entry e,long offset,int length)throws IOException{
        if(handle<=0||!fetched||generation<=0||e==null||offset<0||length<1||length>CatalogPartWriter.CHUNK||offset>e.size-length)
            throw new IOException("invalid chunk");
        try{
            byte[] data=nativeChunk(handle,generation,e.spec.id,e.digest,offset,length);
            if(data==null||data.length!=length)throw new IOException("native exact chunk failed");
            return data;
        }catch(LinkageError|RuntimeException ex){throw new IOException("native chunk unavailable",ex);}
    }
    @Override public synchronized void close(){
        long old=handle;handle=0;fetched=false;
        if(old>0)try{nativeClose(old);}catch(LinkageError|RuntimeException ignored){}
    }
}
