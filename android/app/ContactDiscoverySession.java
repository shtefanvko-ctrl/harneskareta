package org.microcore.genesis.lab;

/** In-memory lifecycle gate for queued or returned discovery work. No contact data stored.
 * Work must recheck its permit immediately before transmission and before applying a result.
 */
final class ContactDiscoverySession {
    static final class Permit {
        private final long generation;
        final int version,fields;
        private Permit(long generation,int version,int fields){
            this.generation=generation;this.version=version;this.fields=fields;
        }
    }
    private long generation;
    private int version,fields;
    private boolean permission,authenticated,verifiedAdapter,active;
    private Permit pending;

    synchronized void configure(int policyVersion,int mask,boolean osPermission,
                                boolean sessionVerified,boolean adapterVerified) {
        int allowed=ContactDiscoveryConsent.current(policyVersion,mask);
        if(version!=policyVersion||fields!=allowed||permission!=osPermission||
           authenticated!=sessionVerified||verifiedAdapter!=adapterVerified) {
            invalidate();
            version=policyVersion;fields=allowed;permission=osPermission;
            authenticated=sessionVerified;verifiedAdapter=adapterVerified;
        }
        active=ContactDiscoveryConsent.maySend(version,fields,permission,authenticated,verifiedAdapter);
    }
    synchronized Permit begin(){
        if(!active||pending!=null)return null;
        pending=new Permit(generation,version,fields);
        return pending;
    }
    synchronized boolean valid(Permit permit){
        return active&&pending==permit&&permit!=null&&permit.generation==generation
            &&permit.version==version&&permit.fields==fields;
    }
    synchronized boolean complete(Permit permit){
        if(!valid(permit))return false;
        pending=null;return true;
    }
    /** Clears any queued authorization, including late results. The caller clears its view/cache. */
    synchronized void revoke(){
        invalidate();version=0;fields=0;permission=false;authenticated=false;verifiedAdapter=false;
    }
    private void invalidate(){
        generation++;active=false;pending=null;
    }
}
