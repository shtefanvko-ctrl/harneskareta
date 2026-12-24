package org.microcore.genesis.lab;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Internal response contract. Only a verified authenticated adapter may produce a result.
 * No network, no database calls; all tests use synthetic data.
 */
final class ContactDiscoveryResult {
    enum State { UNKNOWN, MATCHED, NO_MATCH }
    static final class Reply {
        final int ref;
        final State state;
        Reply(int ref,State state){this.ref=ref;this.state=state;}
    }
    static final class Item {
        final int ref;
        final State state;
        Item(int ref,State state){this.ref=ref;this.state=state;}
    }

    static List<Item> classify(List<ContactDiscoveryBatch.Item> request,
            String requestNonce,String responseNonce,List<Reply> responses,
            boolean authenticated, boolean adapterVerified, boolean consentStillValid) {
        if(request==null || request.size()>ContactDiscoveryBatch.MAX_IDENTIFIERS)
            throw new IllegalArgumentException("invalid request");
        Set<Integer> expected=new HashSet<>();
        for(ContactDiscoveryBatch.Item item:request)
            if(item==null||item.ref<1||!expected.add(item.ref))throw new IllegalArgumentException("invalid reference");
        if(!authenticated||!adapterVerified||!consentStillValid||requestNonce==null||requestNonce.isEmpty()||
                !requestNonce.equals(responseNonce)||responses==null||responses.size()>request.size())
            return unknown(request);
        Map<Integer,State> accepted=new HashMap<>();
        for(Reply reply:responses){
            // Unexpected or duplicate references invalidate the response. A transport failure and
            // a partial response never mean that a person is absent from the service.
            if(reply==null||reply.state==null||!expected.contains(reply.ref)||accepted.put(reply.ref,reply.state)!=null)
                return unknown(request);
        }
        List<Item> out=new ArrayList<>(request.size());
        for(ContactDiscoveryBatch.Item item:request)
            out.add(new Item(item.ref,accepted.containsKey(item.ref)?accepted.get(item.ref):State.UNKNOWN));
        return Collections.unmodifiableList(out);
    }
    private static List<Item> unknown(List<ContactDiscoveryBatch.Item> request) {
        List<Item> out=new ArrayList<>(request.size());
        for(ContactDiscoveryBatch.Item item:request)out.add(new Item(item.ref,State.UNKNOWN));
        return Collections.unmodifiableList(out);
    }
    private ContactDiscoveryResult(){}
}
