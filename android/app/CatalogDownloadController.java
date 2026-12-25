package org.microcore.genesis.lab;
import java.io.IOException;
import java.util.*;
/** Serial worker; one bounded chunk or one verification per step. Synthetic transport until native H2. */
final class CatalogDownloadController implements AutoCloseable {
    enum Network {OFFLINE,UNMETERED,METERED}
    enum State {PAUSED,OFFLINE,WAIT_NETWORK_CONSENT,WAIT_STORAGE,MANIFEST,DOWNLOADING,VERIFYING,COMPLETE,SEED_COMPLETE,OBD_COMPLETE,RETRY,INVALID_SNAPSHOT}
    interface NetworkProbe {Network current();}
    interface SpaceProbe {long usableBytes()throws IOException;}
    static final long STORAGE_RESERVE=32*CatalogDatasetSpec.MIB;
    interface Transport extends AutoCloseable {
        CatalogTrustStore.Envelope manifest()throws IOException;
        /** Must validate exact request echo and payload digest in native code. */
        byte[] chunk(long generation,CatalogReceipt.Entry entry,long offset,int length)throws IOException;
        void close();
    }
    interface Factory {Transport open()throws IOException;}
    private final CatalogTrustStore trust;private final CatalogPartWriter writer;private final NetworkProbe network;private final Factory factory;
    private final CatalogVerifiedResolver resolver;private final CatalogTrustStore.Ready semantic;private final SpaceProbe space;private final Set<String> verified=new HashSet<>(),resetOnce=new HashSet<>(),prepared=new HashSet<>();
    private volatile CatalogReceipt current,consent;private CatalogReceipt rejected;private volatile boolean paused,refreshRequested=true,metadataConsent;
    private boolean explicitAll;private CatalogPayloadScope scope=CatalogPayloadScope.FULL;private final EnumMap<CatalogPayloadScope,CatalogTrustStore.Ready> partialVerifiers=new EnumMap<>(CatalogPayloadScope.class);
    private Transport transport;private int position;private boolean scanned;
    private volatile State state=State.MANIFEST;private volatile long totalBytes,verifiedBytes;
    private long readableGeneration,reusedVerifiedBytes,requestedPayloadBytes,receivedPayloadBytes,grantStartRequested;
    // Full files verified without any payload request in this controller session. Partial reuse is not claimed.
    private final Set<String> requestedEntries=new HashSet<>();
    CatalogDownloadController(CatalogTrustStore trust,CatalogPartWriter writer,NetworkProbe network,Factory factory,CatalogTrustStore.Ready semantic){
        this(trust,writer,network,factory,semantic,writer::usableSpace);
    }
    CatalogDownloadController(CatalogTrustStore trust,CatalogPartWriter writer,NetworkProbe network,Factory factory,CatalogTrustStore.Ready semantic,SpaceProbe space){
        this.trust=trust;this.writer=writer;this.network=network;this.factory=factory;
        resolver=new CatalogVerifiedResolver(writer::readable);this.semantic=Objects.requireNonNull(semantic);this.space=Objects.requireNonNull(space);
    }
    /** Pilot explicitly requests metadata then the exact payload on any network. */
    synchronized void requireExplicitConsent(){if(current!=null||transport!=null)throw new IllegalStateException("controller already started");explicitAll=true;}
    synchronized void seedVerifier(CatalogTrustStore.Ready verifier){partialVerifier(CatalogPayloadScope.SEED,verifier);}
    synchronized void partialVerifier(CatalogPayloadScope partial,CatalogTrustStore.Ready verifier){if(current!=null||transport!=null||partial==null||partial==CatalogPayloadScope.FULL)throw new IllegalStateException("invalid partial verifier");partialVerifiers.put(partial,Objects.requireNonNull(verifier));}
    synchronized CatalogReceipt currentReceipt(){return current;}
    State state(){return state;}long totalBytes(){return totalBytes;}long verifiedBytes(){return verifiedBytes;}
    // Call on serial worker, then post immutable snapshot to UI.
    synchronized CatalogProgress progress(){
        long scopedTotal=0,scopedVerified=0,scopedReused=0;
        if(current!=null){scopedTotal=scope.bytes(current);for(String id:scope.members())if(verified.contains(id)){
            long size=current.entries.get(id).size;scopedVerified+=size;if(!requestedEntries.contains(id))scopedReused+=size;
        }}
        return new CatalogProgress(state,current==null?0:current.generation,readableGeneration,verifiedBytes,totalBytes,reusedVerifiedBytes,requestedPayloadBytes,receivedPayloadBytes,grantRemaining(),scope,scopedTotal,scopedVerified,scopedReused);
    }
    private long grantRemaining(){return explicitAll&&current!=null&&current.same(consent)?Math.max(0,scope.bytes(current)-(requestedPayloadBytes-grantStartRequested)):0;}
    private void markVerified(CatalogReceipt.Entry e){if(verified.add(e.spec.id)){verifiedBytes+=e.size;if(!requestedEntries.contains(e.spec.id))reusedVerifiedBytes+=e.size;}}
    synchronized void allowMeteredCurrent(){if(!explicitAll){scope=CatalogPayloadScope.FULL;consent=current;}}
    // H3B explicit consent is accepted only for the same verified receipt that
    // is currently visible in this controller, never for a future generation.
    synchronized boolean allowMeteredExact(CatalogReceipt receipt){
        return allowMeteredExact(receipt,CatalogPayloadScope.FULL);
    }
    synchronized boolean allowMeteredExact(CatalogReceipt receipt,CatalogPayloadScope requested){
        if(receipt==null||current==null||!current.same(receipt)||requested==null||
           requested!=CatalogPayloadScope.FULL&&(!explicitAll||!partialVerifiers.containsKey(requested)))return false;
        scope=requested;consent=current;metadataConsent=false;grantStartRequested=requestedPayloadBytes;return true;
    }
    synchronized void allowMeteredMetadata(){if(explicitAll){consent=null;scope=CatalogPayloadScope.FULL;disconnect();}metadataConsent=true;refreshRequested=true;}
    /** A stopped explicit transfer cannot retain permission to reconnect or request bytes.
     * The next displayed user choice starts a new bounded grant. */
    synchronized void revokeExplicitGrant(){if(explicitAll){consent=null;metadataConsent=false;disconnect();}}
    // Cancel closes on the serial worker after its bounded native operation. UI must not wait here.
    void pause(){paused=true;}
    void resume(){paused=false;}
    void requestRefresh(){refreshRequested=true;}
    private void disconnect(){if(transport!=null){try{transport.close();}catch(RuntimeException ignored){}transport=null;}}
    private void adopt(CatalogTrustStore.View view){
        CatalogReceipt next=view.highest;
        readableGeneration=view.readable==null?0:view.readable.generation;
        if(next==null)return;
        if(!next.same(current)){
            current=next;consent=null;rejected=null;position=0;scanned=false;verified.clear();resetOnce.clear();prepared.clear();
            verifiedBytes=0;reusedVerifiedBytes=0;totalBytes=0;for(CatalogReceipt.Entry e:next.entries.values())totalBytes+=e.size;
        }
    }
    private boolean allowed(Network n,boolean metadata){
        if(n==Network.UNMETERED&&!explicitAll)return true;
        if(n!=Network.METERED&&n!=Network.UNMETERED)return false;
        return metadata?metadataConsent||current!=null&&current.same(consent):current!=null&&current.same(consent);
    }
    synchronized State step(){
        if(paused){disconnect();return state=State.PAUSED;}
        try{
            CatalogTrustStore.View view=trust.restore();adopt(view);
            Network n=network.current();
            if(n==null)n=Network.OFFLINE;
            // Legacy offline behavior retains its full local scan. The explicit
            // pilot must show metadata before hashing unrelated local payloads.
            // Only a FULL grant authorizes the large scan; SEED verifies its
            // one independent file in the scoped loop below (or known verified).
            boolean scanFull=!explicitAll||!metadataConsent&&current!=null&&current.same(consent)&&scope==CatalogPayloadScope.FULL;
            if(current!=null&&!scanned&&scanFull){
                List<String> order=CatalogDatasetSpec.priority();
                if(position<order.size()){
                    CatalogReceipt.Entry e=current.entries.get(order.get(position));
                    if(writer.readable(e)!=null||writer.recover(e)){markVerified(e);writer.cleanupRepaired(e);}
                    position++;return state=State.VERIFYING;
                }
                scanned=true;position=0;
            }
            // A seed-only grant cannot promote the full generation, even when
            // every asset was already cached. Verify this independent family and retire.
            if(explicitAll&&scope!=CatalogPayloadScope.FULL&&current!=null){
                if(!current.same(consent)){disconnect();return state=State.WAIT_NETWORK_CONSENT;}
                if(verified.containsAll(scope.members())){
                    CatalogTrustStore.Ready verifier=partialVerifiers.get(scope);boolean ok=verifier!=null&&verifier.allReadable(current);
                    // Android's semantic reader opens trust itself; do not hold its lock then.
                    // Persist only after rechecking exact verified bytes under the trust lock.
                    if(ok){String id=scope==CatalogPayloadScope.SEED?CatalogPayloadScope.SEED_ID:CatalogPayloadScope.OBD_ID;
                        trust.promotePartial(current,scope,r->resolver.exactFamily(id,r).state==CatalogVerifiedResolver.State.CURRENT);}
                    consent=null;metadataConsent=false;disconnect();
                    return state=ok?(scope==CatalogPayloadScope.SEED?State.SEED_COMPLETE:State.OBD_COMPLETE):State.INVALID_SNAPSHOT;
                }
            }
            if(current!=null&&verified.size()==current.entries.size()&&(!explicitAll||scope==CatalogPayloadScope.FULL&&current.same(consent))){
                // Never announce COMPLETE without durable full-generation readback.
                if(!current.same(rejected)){
                    // Verify once under the trust publication lock. A false semantic
                    // result is distinct from a transient read/lock/fsync failure.
                    try {
                        CatalogTrustStore.View promoted=trust.promote(current,r->{
                            if(!resolver.allReadable(r))throw new IOException("incomplete snapshot");
                            if(!semantic.allReadable(r)){rejected=r;return false;}
                            return true;
                        });
                        readableGeneration=promoted.readable.generation;
                    }catch(IOException ex){if(!current.same(rejected))throw ex;}
                }
                if(current.same(rejected)){
                    // Preserve the old readable checkpoint, never retry permanently invalid
                    // payload for this generation. A deliberate refresh can fetch a newer manifest.
                    if(!refreshRequested||!allowed(n,true)){disconnect();return state=State.INVALID_SNAPSHOT;}
                }else if(!refreshRequested||!allowed(n,true)){disconnect();return state=State.COMPLETE;}
                disconnect();
            }
            if(n==Network.OFFLINE){disconnect();return state=State.OFFLINE;}
            if(transport==null){
                if(!allowed(n,true))return state=State.WAIT_NETWORK_CONSENT;
                // Metadata permission is one attempt, even when factory/open fails.
                metadataConsent=false;
                transport=factory.open();CatalogTrustStore.Envelope env=transport.manifest();
                // Recheck after network operation before allowing any payload. A new generation revokes earlier consent.
                CatalogTrustStore.View next=trust.adopt(env);adopt(next);
                metadataConsent=false;refreshRequested=false;return state=State.MANIFEST;
            }
            if(!allowed(n,false)){disconnect();return state=State.WAIT_NETWORK_CONSENT;}
            List<String> order=CatalogDatasetSpec.priority();
            for(String id:order){
                if(verified.contains(id)||explicitAll&&!scope.permits(id))continue;
                CatalogReceipt.Entry e=current.entries.get(id);
                // A previous publish may have completed before transient readback failed.
                if(writer.readable(e)!=null||writer.recover(e)){markVerified(e);writer.cleanupRepaired(e);return state=State.VERIFYING;}
                // Do not fetch payload until a proven corrupt ready file is quarantined
                // or there is no ready file. Unknown verifier status is a retry, not loss.
                if(!prepared.contains(id)){writer.prepareDownload(e);prepared.add(id);}
                long offset=writer.written(e);
                if(offset==e.size){
                    if(writer.publish(e)){markVerified(e);writer.cleanupRepaired(e);return state=State.VERIFYING;}
                    if(!resetOnce.contains(id)&&writer.resetProvenCorrupt(e)){resetOnce.add(id);return state=State.RETRY;}
                    disconnect();return state=State.RETRY;
                }
                // Keep old generations and quarantine intact. Require space for this
                // entire remaining priority asset plus a conservative metadata reserve
                // before requesting any new payload. Recheck for each bounded chunk.
                long usable=space.usableBytes();
                if(usable<STORAGE_RESERVE||e.size-offset>usable-STORAGE_RESERVE){disconnect();return state=State.WAIT_STORAGE;}
                int len=(int)Math.min(CatalogPartWriter.CHUNK,e.size-offset);
                if(paused||!allowed(network.current(),false)){disconnect();return state=paused?State.PAUSED:State.WAIT_NETWORK_CONSENT;}
                // Debit before the bounded request. Failure is not a free retry; one new
                // explicitly reviewed grant is required when this snapshot-sized budget runs out.
                if(explicitAll&&len>grantRemaining()){consent=null;metadataConsent=false;disconnect();return state=State.WAIT_NETWORK_CONSENT;}
                requestedPayloadBytes=Math.addExact(requestedPayloadBytes,len);requestedEntries.add(id);
                byte[] chunk=transport.chunk(current.generation,e,offset,len);
                if(chunk==null||chunk.length!=len)throw new IOException("wrong chunk");
                receivedPayloadBytes=Math.addExact(receivedPayloadBytes,chunk.length);
                writer.append(e,offset,chunk);return state=State.DOWNLOADING;
            }
            throw new IOException("incomplete catalog");
        }catch(IOException|RuntimeException ex){
            disconnect();
            // A failed scan/promotion must not produce a false result or skip retry.
            scanned=false;position=0;verified.clear();prepared.clear();verifiedBytes=0;reusedVerifiedBytes=0;
            return state=State.RETRY;
        }
    }
    @Override public synchronized void close(){paused=true;disconnect();}
}
