package org.microcore.genesis.lab;
final class ContactDiscoverySessionTest {
    public static void main(String[] args){
        int v=ContactDiscoveryConsent.VERSION,p=ContactDiscoveryConsent.PHONE,e=ContactDiscoveryConsent.EMAIL;
        ContactDiscoverySession s=new ContactDiscoverySession();
        s.configure(v,p,true,true,false);
        if(s.begin()!=null)throw new AssertionError("unverified adapter");
        s.configure(v,p,true,true,true);
        ContactDiscoverySession.Permit first=s.begin();
        if(first==null||!s.valid(first)||s.begin()!=null)throw new AssertionError("single pending");
        s.revoke();
        if(s.valid(first)||s.complete(first)||s.begin()!=null)throw new AssertionError("revoked work");
        s.configure(v,p,true,true,true);
        ContactDiscoverySession.Permit second=s.begin();
        if(second==null||s.valid(first)||!s.valid(second))throw new AssertionError("stale reply");
        s.configure(v,p|e,true,true,true);
        if(s.valid(second)||s.complete(second))throw new AssertionError("changed fields");
        ContactDiscoverySession.Permit third=s.begin();
        if(third==null||!s.complete(third)||s.complete(third))throw new AssertionError("duplicate result");
        ContactDiscoverySession.Permit fourth=s.begin();
        s.configure(v,p|e,false,true,true);
        if(s.valid(fourth)||s.begin()!=null)throw new AssertionError("permission lost");
        System.out.println("ContactDiscoverySessionTest passed");
    }
}
