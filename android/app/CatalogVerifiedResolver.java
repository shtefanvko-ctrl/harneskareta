package org.microcore.genesis.lab;
import java.io.IOException;
import java.nio.file.Path;
import java.util.*;
/** Never resolve a partial or mix a family across signed generations. */
final class CatalogVerifiedResolver {
    enum State{CURRENT,PREVIOUS,UNAVAILABLE}
    static final class Result{
        final State state;final long generation;final String owner,manifestDigest;final Map<String,Path> files;
        Result(State s,long g,String owner,String digest,Map<String,Path> paths){state=s;generation=g;this.owner=owner;manifestDigest=digest;files=Collections.unmodifiableMap(paths);}
    }
    interface Readable {Path file(CatalogReceipt.Entry e)throws IOException;}
    interface FamilyCheck {boolean valid(Result result)throws Exception;}
    private final Readable reader;
    CatalogVerifiedResolver(Readable reader){this.reader=Objects.requireNonNull(reader);}
    Result resolve(String id,CatalogTrustStore.View view){return resolveValidated(id,view,r->true);}
    Result resolveValidated(String id,CatalogTrustStore.View view,FamilyCheck check){
        List<String> family=CatalogDatasetSpec.family(id);
        Result current=resolveGroup(family,view.highest,State.CURRENT);
        if(valid(current,check))return current;
        CatalogReceipt partial=view.retained(id),full=view.readable;
        // Prefer the newest complete authenticated family, then the older full
        // checkpoint if the retained bytes are no longer readable. No cross-generation mix.
        CatalogReceipt first=partial,second=full;
        if(first==null||second!=null&&second.generation>first.generation){first=full;second=partial;}
        CatalogReceipt[] candidates={first,second};
        for(int i=0;i<candidates.length;i++){
            CatalogReceipt prior=candidates[i];
            if(view.highest==null||prior==null||!view.highest.canFollow(prior)||view.highest.same(prior))continue;
            if(i==1&&first!=null&&first.same(second))continue;
            Result previous=resolveGroup(family,prior,State.PREVIOUS);if(valid(previous,check))return previous;
        }
        return unavailable();
    }
    private boolean valid(Result r,FamilyCheck check){
        if(r.state==State.UNAVAILABLE)return false;
        try{return check.valid(r);}catch(Exception e){return false;}
    }
    Result exactFamily(String id,CatalogReceipt only){return resolveGroup(CatalogDatasetSpec.family(id),only,State.CURRENT);}
    private Result resolveGroup(List<String> ids,CatalogReceipt r,State s){
        if(r==null)return unavailable();
        LinkedHashMap<String,Path> result=new LinkedHashMap<>();
        for(String id:ids){
            try{
                CatalogReceipt.Entry e=r.entries.get(id);if(e==null)return unavailable();
                Path p=reader.file(e);if(p==null)return unavailable();result.put(id,p);
            }catch(IOException|RuntimeException ex){return unavailable();}
        }
        return new Result(s,r.generation,r.owner,r.digest,result);
    }
    Result exactAll(CatalogReceipt r){return resolveGroup(new ArrayList<>(CatalogDatasetSpec.ALL.keySet()),r,State.CURRENT);}
    boolean allReadable(CatalogReceipt r){return exactAll(r).state==State.CURRENT;}
    private Result unavailable(){return new Result(State.UNAVAILABLE,0,"","",Collections.emptyMap());}
}
