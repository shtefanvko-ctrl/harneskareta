package org.microcore.genesis.lab;
import java.io.IOException;
import java.util.Arrays;
import java.util.Objects;
/** H3B candidate: bounded native sessions rotate before the server's hard limit.
 * No real network or JNI hookup. Each opener MUST enforce the same network lease,
 * pinned owner, literal route, and verified shutdown of the former endpoint.
 */
final class CatalogSessionRotator implements CatalogDownloadController.Transport {
    // Server accepts manifest + 127 chunks, expires in 120s. Leave headroom.
    static final int MAX_CHUNKS=120;
    static final long MAX_AGE_NANOS=90_000_000_000L;
    interface Session {
        SignedEnvelope manifest() throws IOException;
        byte[] chunk(long generation,CatalogReceipt.Entry e,long offset,int length)throws IOException;
        /** Returns only after endpoint shutdown is confirmed. */
        void closeChecked()throws IOException;
    }
    static final class SignedEnvelope {
        private final byte[] wire,signature;
        SignedEnvelope(byte[] wire,byte[] signature)throws IOException{
            if(wire==null||wire.length<1||wire.length>8192||signature==null||signature.length!=64)
                throw new IOException("invalid manifest envelope");
            this.wire=wire.clone();this.signature=signature.clone();
        }
        CatalogTrustStore.Envelope forTrust(){return new CatalogTrustStore.Envelope(wire,signature);}
    }
    interface Opener { Session open()throws IOException; }
    interface Clock { long nanoTime(); }
    private final Opener opener;
    private final Clock clock;
    private final Runnable changed;
    private Session session;
    private SignedEnvelope expected;
    private long opened;
    private int chunks;
    private boolean closed, poisoned;
    CatalogSessionRotator(Opener opener,Clock clock){this(opener,clock,()->{});}
    CatalogSessionRotator(Opener opener,Clock clock,Runnable changed){this.opener=Objects.requireNonNull(opener);this.clock=Objects.requireNonNull(clock);this.changed=Objects.requireNonNull(changed);}
    private void begin()throws IOException{
        if(closed||poisoned||session!=null)throw new IOException("catalog session unavailable");
        opened=clock.nanoTime();chunks=0;session=opener.open();
        if(session==null)throw new IOException("native endpoint unavailable");
    }
    private void shutdown()throws IOException{
        Session prior=session;
        if(prior==null)return;
        // Retain the handle on uncertain shutdown. Never open another endpoint.
        try{prior.closeChecked();session=null;}catch(IOException|RuntimeException e){poisoned=true;throw new IOException("endpoint shutdown unconfirmed",e);}
    }
    @Override public synchronized CatalogTrustStore.Envelope manifest()throws IOException{
        if(expected!=null)throw new IOException("manifest already fetched");
        begin();
        expected=session.manifest();
        if(expected==null)throw new IOException("missing manifest");
        return expected.forTrust();
    }
    @Override public synchronized byte[] chunk(long generation,CatalogReceipt.Entry entry,long offset,int length)throws IOException{
        if(closed||poisoned||expected==null||session==null)throw new IOException("catalog session unavailable");
        if(chunks>=MAX_CHUNKS||clock.nanoTime()-opened>=MAX_AGE_NANOS){
            shutdown();begin();
            SignedEnvelope next=session.manifest();
            if(next==null||!Arrays.equals(expected.wire,next.wire)||!Arrays.equals(expected.signature,next.signature)){
                // Never receive data for a replacement without controller re-adoption,
                // generation-bound consent, and durable checkpoint verification.
                changed.run();shutdown();closed=true;throw new IOException("catalog manifest changed; refresh required");
            }
        }
        chunks++;return session.chunk(generation,entry,offset,length);
    }
    @Override public synchronized void close(){
        closed=true;
        // Factory's network lease must retain failed shutdown state across instances.
        try{shutdown();}catch(IOException ignored){/* no new endpoint through this rotator */}
    }
}
