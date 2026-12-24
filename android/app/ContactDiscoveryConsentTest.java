package org.microcore.genesis.lab;
final class ContactDiscoveryConsentTest {
    public static void main(String[] args) {
        int v=ContactDiscoveryConsent.VERSION;
        int all=ContactDiscoveryConsent.ALL;
        if(ContactDiscoveryConsent.current(v,all)!=all ||
           ContactDiscoveryConsent.current(v,ContactDiscoveryConsent.PHONE)!=ContactDiscoveryConsent.PHONE ||
           ContactDiscoveryConsent.current(v,ContactDiscoveryConsent.EMAIL)!=ContactDiscoveryConsent.EMAIL ||
           ContactDiscoveryConsent.current(v,ContactDiscoveryConsent.NAME)!=0 ||
           ContactDiscoveryConsent.current(v+1,all)!=0 ||
           ContactDiscoveryConsent.current(v,99)!=0) throw new AssertionError("Invalid consent accepted");
        for(int m:new int[]{0,ContactDiscoveryConsent.NAME,all}) {
            for(int bits=0;bits<8;bits++) {
                boolean eligible=ContactDiscoveryConsent.maySend(v,m,(bits&1)!=0,(bits&2)!=0,(bits&4)!=0);
                if(eligible!=(m==all && bits==7)) throw new AssertionError("Missing permission or session");
            }
        }
        System.out.println("ContactDiscoveryConsentTest passed");
    }
}
