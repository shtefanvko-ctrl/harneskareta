package org.microcore.genesis.lab;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Internal request preparation only, not a server API or network transport.
 * Callers must supply a fresh authenticated session and confirmed matching adapter.
 * Never persist, log, or send a batch when the gate is closed.
 */
final class ContactDiscoveryBatch {
    static final int MAX_CONTACTS = 100;
    static final int MAX_IDENTIFIERS = 100;
    static final int MAX_NAME_LENGTH = 120;
    enum Kind { PHONE, EMAIL }

    static final class Input {
        final String name;
        final List<String> phones, emails;
        Input(String name, List<String> phones, List<String> emails) {
            this.name=name; this.phones=phones; this.emails=emails;
        }
    }
    static final class Item {
        // Per-batch correlation, never Android contact IDs or a durable user identifier.
        final int ref;
        final Kind kind;
        final String value, displayName;
        Item(int ref,Kind kind,String value,String displayName) {
            this.ref=ref; this.kind=kind; this.value=value; this.displayName=displayName;
        }
    }
    private static final class Candidate {
        final Kind kind; final String value;
        String name;
        boolean conflictingName;
        Candidate(Kind kind,String value,String name){this.kind=kind;this.value=value;this.name=name;}
    }

    static List<Item> prepare(int policyVersion,int mask,boolean permission,
                              boolean sessionVerified,boolean adapterVerified,List<Input> contacts) {
        if (!ContactDiscoveryConsent.maySend(policyVersion,mask,permission,sessionVerified,adapterVerified))
            return Collections.emptyList();
        if(contacts==null || contacts.size()>MAX_CONTACTS) throw new IllegalArgumentException("batch size");
        Map<String,Candidate> unique=new LinkedHashMap<>();
        for(Input c:contacts) {
            if(c==null) continue;
            String name=(mask&ContactDiscoveryConsent.NAME)!=0?boundedName(c.name):null;
            if((mask&ContactDiscoveryConsent.PHONE)!=0 && c.phones!=null) {
                if(c.phones.size()>MAX_IDENTIFIERS) throw new IllegalArgumentException("phone field count");
                for(String raw:c.phones) add(unique,Kind.PHONE,canonicalPhone(raw),name);
            }
            if((mask&ContactDiscoveryConsent.EMAIL)!=0 && c.emails!=null) {
                if(c.emails.size()>MAX_IDENTIFIERS) throw new IllegalArgumentException("email field count");
                for(String raw:c.emails) add(unique,Kind.EMAIL,canonicalEmail(raw),name);
            }
        }
        List<Item> output=new ArrayList<>(unique.size());
        for(Candidate c:unique.values()) output.add(new Item(output.size()+1,c.kind,c.value,c.conflictingName?null:c.name));
        return Collections.unmodifiableList(output);
    }

    private static void add(Map<String,Candidate> unique,Kind kind,String value,String name){
        if(value==null)return;
        String key=kind.name()+":"+value;
        Candidate prior=unique.get(key);
        if(prior!=null) {
            if(!java.util.Objects.equals(prior.name,name)) prior.conflictingName=true;
            return;
        }
        if(unique.size()>=MAX_IDENTIFIERS) throw new IllegalArgumentException("identifier limit");
        unique.put(key,new Candidate(kind,value,name));
    }

    // Country-specific local numbers are deliberately not guessed in the absence of a verified
    // country context. A caller may use Android's confirmed E.164 normalized number.
    static String canonicalPhone(String raw){
        if(raw==null || raw.length()>64)return null;
        String value=raw.trim();
        if(!value.startsWith("+"))return null;
        StringBuilder digits=new StringBuilder("+");
        for(int i=1;i<value.length();i++){
            char c=value.charAt(i);
            if(c>='0'&&c<='9')digits.append(c);
            else if(c!=' '&&c!='-'&&c!='('&&c!=')')return null;
        }
        String canonical=digits.toString();
        return canonical.matches("\\+[1-9][0-9]{6,14}")?canonical:null;
    }

    // Preserve the local part's case: domain names are case-insensitive, mailbox rules
    // depend on the verified server. No plus-tag or dot stripping, no guessed aliases.
    static String canonicalEmail(String raw){
        if(raw==null || raw.length()>320)return null;
        String value=raw.trim();
        int at=value.indexOf('@');
        if(at<=0 || at!=value.lastIndexOf('@') || at>=value.length()-1 || at>64)return null;
        String mailbox=value.substring(0,at), domain=value.substring(at+1).toLowerCase(Locale.ROOT);
        if(!mailbox.matches("[A-Za-z0-9!#$%&'*+/=?^_\u0060{|}~.-]+") || mailbox.startsWith(".") || mailbox.endsWith(".") || mailbox.contains(".."))return null;
        if(!domain.matches("[a-z0-9](?:[a-z0-9-]*[a-z0-9])?(?:\\.[a-z0-9](?:[a-z0-9-]*[a-z0-9])?)+"))return null;
        for(String label:domain.split("\\."))if(label.length()>63)return null;
        String output=mailbox+"@"+domain;
        return output.length()<=254?output:null;
    }

    private static String boundedName(String value){
        if(value==null||value.length()>MAX_NAME_LENGTH)return null;
        String name=value.trim();
        if(name.isEmpty())return null;
        for(int i=0;i<name.length();i++)if(Character.isISOControl(name.charAt(i)))return null;
        return name;
    }

    private ContactDiscoveryBatch(){}
}
