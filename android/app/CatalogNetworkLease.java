package org.microcore.genesis.lab;

import java.io.IOException;
import java.util.Objects;

/** Process-wide serialized catalog lease candidate, not yet hooked to Android/JNI.
 * Create exactly one in the dedicated :catalog process, never in the UI process.
 * Native endpoint close must positively attest that all sockets are closed.
 */
final class CatalogNetworkLease {
    enum State {IDLE,BOUND,OPEN,POISONED}
    static final class Route {
        final long network,epoch; final String localIpv4,peerSocket; final boolean metered;
        Route(long network,long epoch,String localIpv4,String peerSocket,boolean metered){
            this.network=network;this.epoch=epoch;this.localIpv4=Objects.requireNonNull(localIpv4);
            this.peerSocket=Objects.requireNonNull(peerSocket);this.metered=metered;
        }
        boolean same(Route x){return x!=null&&network==x.network&&epoch==x.epoch&&metered==x.metered&&
            localIpv4.equals(x.localIpv4)&&peerSocket.equals(x.peerSocket);}
    }
    interface Platform {
        /** Exact selected route, or null if lost, no longer allowed, or changed. */
        Route current()throws IOException;
        boolean dedicatedProcess();
        void bind(Route route)throws IOException;
        boolean boundTo(Route route)throws IOException;
        void unbindChecked()throws IOException;
    }
    interface Endpoint {
        /** Returns after native endpoint has exclusively opened under exact bound network. */
        void openChecked(Route route)throws IOException;
        /** Returns only after native endpoint and all owned sockets terminate. */
        void closeChecked()throws IOException;
    }
    private final Platform platform;
    private final Endpoint endpoint;
    private State state=State.IDLE;
    private Route pinned;
    CatalogNetworkLease(Platform platform,Endpoint endpoint){this.platform=Objects.requireNonNull(platform);this.endpoint=Objects.requireNonNull(endpoint);}
    synchronized State state(){return state;}
    synchronized void bind(Route approved,boolean meteredAllowed)throws IOException{
        if(state!=State.IDLE||approved==null||approved.network==0||!platform.dedicatedProcess()||
                approved.metered&&!meteredAllowed||!approved.same(platform.current()))throw new IOException("catalog network is not approved");
        pinned=approved;
        // If binding outcome is uncertain, never open sockets or bind another network.
        state=State.POISONED;
        platform.bind(approved);
        if(!approved.same(platform.current())||!platform.boundTo(approved))throw new IOException("catalog route changed during bind");
        state=State.BOUND;
    }
    synchronized void open()throws IOException{
        if(state!=State.BOUND)throw new IOException("catalog network is not bound");
        guardBound();
        // Unknown partial native open is treated as potentially live sockets.
        state=State.POISONED;
        endpoint.openChecked(pinned);
        state=State.OPEN;
        guard();
    }
    private void guardBound()throws IOException{
        if(!platform.dedicatedProcess()||!pinned.same(platform.current())||!platform.boundTo(pinned))
            throw new IOException("catalog network lost or changed");
    }
    synchronized void guard()throws IOException{
        if(state!=State.OPEN)throw new IOException("catalog endpoint not open");
        try{guardBound();}catch(IOException|RuntimeException e){
            // The worker will not request more data. Shutdown still has to be confirmed.
            try{closeEndpoint();}catch(IOException close){e.addSuppressed(close);}
            throw new IOException("catalog route unavailable",e);
        }
    }
    /** Close native endpoint before a normal same-network session rotation. */
    synchronized void closeEndpoint()throws IOException{
        if(state!=State.OPEN)throw new IOException("no confirmed catalog endpoint");
        state=State.POISONED;
        try{endpoint.closeChecked();state=State.BOUND;}
        catch(IOException|RuntimeException e){throw new IOException("catalog endpoint shutdown unconfirmed",e);}
    }
    /** Never unbind on ambiguous native open/close; process must be terminated safely. */
    synchronized void release()throws IOException{
        if(state==State.IDLE)return;
        if(state==State.OPEN)closeEndpoint();
        if(state!=State.BOUND)throw new IOException("catalog lease poisoned; no unbind or reuse");
        state=State.POISONED;
        try{platform.unbindChecked();pinned=null;state=State.IDLE;}
        catch(IOException|RuntimeException e){throw new IOException("catalog unbind unconfirmed",e);}
    }
}
