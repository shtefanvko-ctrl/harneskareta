package org.microcore.genesis.lab;
import java.util.*;
final class ContactDiscoveryBatchTest {
    public static void main(String[] args){
        int v=ContactDiscoveryConsent.VERSION;
        int p=ContactDiscoveryConsent.PHONE,e=ContactDiscoveryConsent.EMAIL,n=ContactDiscoveryConsent.NAME;
        List<ContactDiscoveryBatch.Input> data=Arrays.asList(
            new ContactDiscoveryBatch.Input("Синтетический А",Arrays.asList("+1 (202) 555-0101","2025550101"),Arrays.asList("Demo@EXAMPLE.TEST","bad@")),
            new ContactDiscoveryBatch.Input("Синтетический Б",Arrays.asList("+12025550101"),Arrays.asList("other@example.test")));
        for(int bits=0;bits<7;bits++)if(!ContactDiscoveryBatch.prepare(v,p|e|n,(bits&1)!=0,(bits&2)!=0,(bits&4)!=0,data).isEmpty())
            throw new AssertionError("gate bypass");
        if(!ContactDiscoveryBatch.prepare(v+1,p|e,true,true,true,data).isEmpty())throw new AssertionError("stale version");
        List<ContactDiscoveryBatch.Item> onlyPhone=ContactDiscoveryBatch.prepare(v,p,true,true,true,data);
        if(onlyPhone.size()!=1||!onlyPhone.get(0).value.equals("+12025550101")||onlyPhone.get(0).displayName!=null)
            throw new AssertionError("phone normalize/dedup/name");
        List<ContactDiscoveryBatch.Item> all=ContactDiscoveryBatch.prepare(v,p|e|n,true,true,true,data);
        if(all.size()!=3||all.get(0).displayName!=null||!all.get(1).value.equals("Demo@example.test")||
            !all.get(1).displayName.equals("Синтетический А")||all.get(2).ref!=3)throw new AssertionError("consent fields or duplicate names");
        if(ContactDiscoveryBatch.canonicalPhone("8 705 123-45-67")!=null||ContactDiscoveryBatch.canonicalPhone("+7 123 ext 4")!=null||
            ContactDiscoveryBatch.canonicalEmail("invalid@@example.test")!=null||ContactDiscoveryBatch.canonicalEmail("a..b@example.test")!=null)
            throw new AssertionError("invalid identifier");
        List<ContactDiscoveryBatch.Item> emailOnly=ContactDiscoveryBatch.prepare(v,e,true,true,true,data);
        if(emailOnly.size()!=2||emailOnly.get(0).kind!=ContactDiscoveryBatch.Kind.EMAIL||emailOnly.get(0).displayName!=null)
            throw new AssertionError("unselected phone or name");
        List<ContactDiscoveryBatch.Input> tooMany=new ArrayList<>();
        for(int i=0;i<101;i++)tooMany.add(data.get(0));
        try { ContactDiscoveryBatch.prepare(v,p,true,true,true,tooMany); throw new AssertionError("unbounded batch"); }
        catch(IllegalArgumentException expected){}
        System.out.println("ContactDiscoveryBatchTest passed");
    }
}
