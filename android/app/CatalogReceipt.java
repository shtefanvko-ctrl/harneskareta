package org.microcore.genesis.lab;
import java.util.*;
/** Receipt produced only by the native pinned-signature verifier; parser validates shape, not signatures. */
final class CatalogReceipt {
    static final class Entry {
        final CatalogDatasetSpec spec; final long size; final String digest;
        private Entry(CatalogDatasetSpec s,long size,String digest){this.spec=s;this.size=size;this.digest=digest;}
        String basename(){return "1-"+size+"-"+digest;}
    }
    final long generation;final String owner,digest;final Map<String,Entry> entries;
    private CatalogReceipt(long g,String o,String d,Map<String,Entry> e){
        generation=g;owner=o;digest=d;entries=Collections.unmodifiableMap(e);
    }
    private static native String nativeVerify(byte[] manifest,byte[] signature,String expectedOwner,long priorGeneration,String priorDigest);
    static CatalogReceipt verify(byte[] bytes,byte[] signature,String pinnedOwner,CatalogReceipt prior) {
        if(bytes==null||bytes.length<1||bytes.length>8192||signature==null||signature.length!=64||
                !CatalogDatasetSpec.digest(pinnedOwner)||(prior!=null&&!pinnedOwner.equals(prior.owner)))return null;
        try {
            String checked=nativeVerify(bytes.clone(),signature.clone(),pinnedOwner,prior==null?0:prior.generation,prior==null?"":prior.digest);
            CatalogReceipt r=parseNative(checked);
            if(r==null||!pinnedOwner.equals(r.owner)||!r.canFollow(prior))return null;
            return r;
        } catch(LinkageError|RuntimeException e){return null;}
    }
    /** Only call on a receipt returned by trusted native verification. Package scope for fixture tests. */
    static CatalogReceipt parseNative(String wire){
        if(wire==null||wire.length()>8192)return null;
        try{
            String[] lines=wire.split("\n",-1);
            if(lines.length!=29)return null;
            String[] head=lines[0].split("\\|",-1);
            if(head.length!=3||!CatalogDatasetSpec.digest(head[1])||!CatalogDatasetSpec.digest(head[2]))return null;
            long g=decimal(head[0]);if(g<1)return null;
            LinkedHashMap<String,Entry> entries=new LinkedHashMap<>();
            String prev="";
            for(int i=1;i<lines.length;i++){
                String[] x=lines[i].split("\\|",-1);if(x.length!=4||!x[1].equals("1")||!CatalogDatasetSpec.digest(x[3]))return null;
                CatalogDatasetSpec s=CatalogDatasetSpec.ALL.get(x[0]);long n=decimal(x[2]);
                if(s==null||n<s.min||n>s.max||prev.compareTo(x[0])>=0||entries.put(x[0],new Entry(s,n,x[3]))!=null)return null;
                prev=x[0];
            }
            if(!entries.keySet().equals(CatalogDatasetSpec.ALL.keySet()))return null;
            return new CatalogReceipt(g,head[1],head[2],entries);
        }catch(RuntimeException ex){return null;}
    }
    private static long decimal(String s){
        if(!s.matches("[1-9][0-9]{0,18}"))throw new IllegalArgumentException();return Long.parseLong(s);
    }
    boolean canFollow(CatalogReceipt prior){
        return prior==null||owner.equals(prior.owner)&&(generation>prior.generation||generation==prior.generation&&digest.equals(prior.digest));
    }
    boolean same(CatalogReceipt r){return r!=null&&owner.equals(r.owner)&&generation==r.generation&&digest.equals(r.digest);}
}
