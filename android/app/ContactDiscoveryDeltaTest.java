package org.microcore.genesis.lab;
import java.util.*;
final class ContactDiscoveryDeltaTest {
    public static void main(String[] args){
        int v=ContactDiscoveryConsent.VERSION,p=ContactDiscoveryConsent.PHONE,e=ContactDiscoveryConsent.EMAIL;
        byte[] key=new byte[32];Arrays.fill(key,(byte)1); // synthetic test key only
        List<ContactDiscoveryBatch.Item> input=ContactDiscoveryBatch.prepare(v,p|e,true,true,true,
            Arrays.asList(new ContactDiscoveryBatch.Input(null,Arrays.asList("+12025550101"),Arrays.asList("person@example.test"))));
        ContactDiscoveryDelta.Receipt previous=ContactDiscoveryDelta.confirmed(v,p|e,true,true,true,key,input);
        if(!ContactDiscoveryDelta.changed(v,p|e,true,true,true,key,input,previous).isEmpty())throw new AssertionError("unchanged retransmission");
        ContactDiscoveryDelta.Receipt partial=ContactDiscoveryDelta.confirmed(v,p|e,true,true,true,key,input.subList(0,1));
        if(ContactDiscoveryDelta.changed(v,p|e,true,true,true,key,input,partial).size()!=1)throw new AssertionError("partial receipt");
        if(ContactDiscoveryDelta.changed(v,p|e,true,true,true,new byte[32],input,previous).size()!=2)throw new AssertionError("wrong key baseline");
        if(!ContactDiscoveryDelta.changed(v,p|e,false,true,true,key,input,previous).isEmpty())throw new AssertionError("revoked permission");
        List<ContactDiscoveryBatch.Item> phone=ContactDiscoveryBatch.prepare(v,p,true,true,true,
            Arrays.asList(new ContactDiscoveryBatch.Input(null,Arrays.asList("+12025550101"),Arrays.asList("person@example.test"))));
        if(ContactDiscoveryDelta.changed(v,p,true,true,true,key,phone,previous).size()!=1)throw new AssertionError("changed consent baseline");
        try{ContactDiscoveryDelta.changed(v,p,true,true,true,key,input,previous);throw new AssertionError("unselected email");}
        catch(IllegalArgumentException expected){}
        if(ContactDiscoveryDelta.changed(v,p,true,true,true,key,Arrays.asList(phone.get(0),phone.get(0)),null).size()!=1)
            throw new AssertionError("duplicated change");
        try{new ContactDiscoveryDelta.Receipt(v,p,new HashSet<>(Arrays.asList("not-a-fingerprint")));throw new AssertionError("malformed receipt");}
        catch(IllegalArgumentException expected){}
        System.out.println("ContactDiscoveryDeltaTest passed");
    }
}
