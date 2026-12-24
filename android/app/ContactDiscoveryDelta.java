package org.microcore.genesis.lab;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Local change detection against a confirmed receipt. Fingerprints are keyed locally,
 * never sent to a server, and this reference implementation does not persist them.
 */
final class ContactDiscoveryDelta {
    static final class Receipt {
        final int consentVersion, fields;
        final Set<String> confirmed;
        Receipt(int version,int mask,Set<String> hashes) {
            consentVersion=version;fields=mask;
            if(hashes==null||hashes.size()>ContactDiscoveryBatch.MAX_IDENTIFIERS)
                throw new IllegalArgumentException("receipt limit");
            for(String hash:hashes)if(hash==null||!hash.matches("[0-9a-f]{64}"))
                throw new IllegalArgumentException("invalid receipt fingerprint");
            confirmed=Collections.unmodifiableSet(new HashSet<>(hashes));
        }
    }

    static List<ContactDiscoveryBatch.Item> changed(int version,int fields,boolean permission,
            boolean authenticated,boolean verifiedAdapter,byte[] privateKey,
            List<ContactDiscoveryBatch.Item> current,Receipt acknowledged) {
        if(!ContactDiscoveryConsent.maySend(version,fields,permission,authenticated,verifiedAdapter))
            return Collections.emptyList();
        if(current==null||current.size()>ContactDiscoveryBatch.MAX_IDENTIFIERS||privateKey==null||privateKey.length!=32)
            throw new IllegalArgumentException("invalid batch");
        Set<String> old=acknowledged!=null&&acknowledged.consentVersion==version&&acknowledged.fields==fields
            ?acknowledged.confirmed:Collections.emptySet();
        List<ContactDiscoveryBatch.Item> result=new ArrayList<>();
        Set<String> seen=new HashSet<>();
        for(ContactDiscoveryBatch.Item item:current){
            if(!permitted(item,fields))throw new IllegalArgumentException("unapproved field");
            String hash=fingerprint(privateKey,item);
            if(seen.add(hash)&&!old.contains(hash))result.add(item);
        }
        return Collections.unmodifiableList(result);
    }

    // Receipt is constructed only from identifiers explicitly acknowledged by a trusted adapter.
    // A timeout or partial/untrusted reply cannot become the baseline.
    static Receipt confirmed(int version,int fields,boolean permission,boolean authenticated,
            boolean verifiedAdapter,byte[] privateKey,List<ContactDiscoveryBatch.Item> accepted){
        if(!ContactDiscoveryConsent.maySend(version,fields,permission,authenticated,verifiedAdapter))
            throw new IllegalArgumentException("unverified receipt");
        if(privateKey==null||privateKey.length!=32||accepted==null||accepted.size()>ContactDiscoveryBatch.MAX_IDENTIFIERS)
            throw new IllegalArgumentException("receipt limit");
        Set<String> hashes=new HashSet<>();
        for(ContactDiscoveryBatch.Item item:accepted){
            if(!permitted(item,fields))throw new IllegalArgumentException("unapproved field");
            hashes.add(fingerprint(privateKey,item));
        }
        return new Receipt(version,fields,hashes);
    }

    private static boolean permitted(ContactDiscoveryBatch.Item item,int fields){
        if(item==null||item.kind==null||item.value==null)return false;
        if(item.displayName!=null){
            if((fields&ContactDiscoveryConsent.NAME)==0||item.displayName.length()>ContactDiscoveryBatch.MAX_NAME_LENGTH||item.displayName.trim().isEmpty())return false;
            for(int i=0;i<item.displayName.length();i++)if(Character.isISOControl(item.displayName.charAt(i)))return false;
        }
        return item.kind==ContactDiscoveryBatch.Kind.PHONE?(fields&ContactDiscoveryConsent.PHONE)!=0
            &&item.value.equals(ContactDiscoveryBatch.canonicalPhone(item.value))
            :(fields&ContactDiscoveryConsent.EMAIL)!=0&&item.value.equals(ContactDiscoveryBatch.canonicalEmail(item.value));
    }

    private static String fingerprint(byte[] key,ContactDiscoveryBatch.Item item){
        try{
            Mac mac=Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(key,"HmacSHA256"));
            mac.update(item.kind.name().getBytes(StandardCharsets.UTF_8));
            mac.update((byte)0);mac.update(item.value.getBytes(StandardCharsets.UTF_8));mac.update((byte)0);
            mac.update((byte)(item.displayName!=null?1:0));
            if(item.displayName!=null)mac.update(item.displayName.getBytes(StandardCharsets.UTF_8));
            StringBuilder out=new StringBuilder(64);
            for(byte b:mac.doFinal())out.append(Character.forDigit((b>>>4)&15,16)).append(Character.forDigit(b&15,16));
            return out.toString();
        }catch(GeneralSecurityException e){throw new IllegalStateException("local fingerprint unavailable",e);}
    }
    private ContactDiscoveryDelta(){}
}
