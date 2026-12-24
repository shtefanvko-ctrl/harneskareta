package org.microcore.genesis.lab;
import java.util.*;
final class ContactDiscoveryResultTest {
    public static void main(String[] args){
        List<ContactDiscoveryBatch.Item> input=ContactDiscoveryBatch.prepare(ContactDiscoveryConsent.VERSION,
            ContactDiscoveryConsent.PHONE,true,true,true, Arrays.asList(
            new ContactDiscoveryBatch.Input(null,Arrays.asList("+12025550101","+12025550102","+12025550103"),Collections.emptyList())));
        List<ContactDiscoveryResult.Reply> partial=Arrays.asList(
            new ContactDiscoveryResult.Reply(1,ContactDiscoveryResult.State.MATCHED),
            new ContactDiscoveryResult.Reply(2,ContactDiscoveryResult.State.NO_MATCH));
        List<ContactDiscoveryResult.Item> out=ContactDiscoveryResult.classify(input,"synthetic-request","synthetic-request",partial,true,true,true);
        assertState(out,0,ContactDiscoveryResult.State.MATCHED);
        assertState(out,1,ContactDiscoveryResult.State.NO_MATCH);
        assertState(out,2,ContactDiscoveryResult.State.UNKNOWN);
        for(int gate=0;gate<7;gate++)
            allUnknown(ContactDiscoveryResult.classify(input,"synthetic-request","synthetic-request",partial,(gate&1)!=0,(gate&2)!=0,(gate&4)!=0));
        allUnknown(ContactDiscoveryResult.classify(input,"synthetic-request","stale",partial,true,true,true));
        allUnknown(ContactDiscoveryResult.classify(input,"synthetic-request","synthetic-request",Arrays.asList(partial.get(0),partial.get(0)),true,true,true));
        allUnknown(ContactDiscoveryResult.classify(input,"synthetic-request","synthetic-request",Arrays.asList(new ContactDiscoveryResult.Reply(123,ContactDiscoveryResult.State.MATCHED)),true,true,true));
        allUnknown(ContactDiscoveryResult.classify(input,"synthetic-request","synthetic-request",null,true,true,true));
        System.out.println("ContactDiscoveryResultTest passed");
    }
    static void assertState(List<ContactDiscoveryResult.Item> out,int i,ContactDiscoveryResult.State state){
        if(out.get(i).state!=state)throw new AssertionError("incorrect state");
    }
    static void allUnknown(List<ContactDiscoveryResult.Item> out){
        for(ContactDiscoveryResult.Item item:out)if(item.state!=ContactDiscoveryResult.State.UNKNOWN)throw new AssertionError("unverified result exposed");
    }
}
