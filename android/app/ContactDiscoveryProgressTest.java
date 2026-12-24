package org.microcore.genesis.lab;
import java.util.*;
final class ContactDiscoveryProgressTest {
    public static void main(String[] args){
        if(ContactDiscoveryProgress.unchecked().verifiedAt!=0||
           ContactDiscoveryProgress.unavailable().verifiedAt!=0||
           ContactDiscoveryProgress.failed().verifiedAt!=0)throw new AssertionError("invented date");
        List<ContactDiscoveryResult.Item> values=Arrays.asList(
            new ContactDiscoveryResult.Item(1,ContactDiscoveryResult.State.MATCHED),
            new ContactDiscoveryResult.Item(2,ContactDiscoveryResult.State.UNKNOWN));
        ContactDiscoveryProgress state=ContactDiscoveryProgress.verified(123456L,values,true,true,true);
        if(state.phase!=ContactDiscoveryProgress.Phase.VERIFIED||state.verifiedAt!=123456L||
          state.matched!=1||state.noMatch!=0||state.unknown!=1)throw new AssertionError("partial treated as negative");
        for(int mask=0;mask<7;mask++){
            ContactDiscoveryProgress v=ContactDiscoveryProgress.verified(123456L,values,(mask&1)!=0,(mask&2)!=0,(mask&4)!=0);
            if(v.phase!=ContactDiscoveryProgress.Phase.FAILED||v.verifiedAt!=0)throw new AssertionError("unverified date");
        }
        ContactDiscoveryProgress unknown=ContactDiscoveryProgress.verified(123456L,
            Arrays.asList(new ContactDiscoveryResult.Item(2,ContactDiscoveryResult.State.UNKNOWN)),true,true,true);
        if(unknown.verifiedAt!=0||unknown.matched!=0||unknown.noMatch!=0)throw new AssertionError("unknown treated as checked");
        System.out.println("ContactDiscoveryProgressTest passed");
    }
}
