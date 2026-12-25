package org.microcore.genesis.lab;
import java.util.*;
/** Query constructor for independent, read-only reference datasets. */
final class UnifiedSourceQuery {
 static final int PREVIEW=3;
 static final class Plan {final String where;final String[] args;Plan(String where,String[] args){this.where=where;this.args=args;}}
 private static Plan terms(String raw,boolean morphology){
  String q=CatalogSnapshot.query(raw);if(q.isEmpty())return new Plan("0=1",new String[0]);
  List<String> a=new ArrayList<>();for(String w:q.split("\\s+",12)){String token=w.toLowerCase(Locale.ROOT).replace('ё','е');a.add(NationalRegistryQuery.like(morphology?ArchiveCatalog.searchTerm(token):token));}
  return new Plan(String.join(" AND ",Collections.nCopies(a.size(),"search_text LIKE ? ESCAPE '\\'")),a.toArray(new String[0]));
 }
 static Plan products(String raw){return terms(raw,true);}
 static Plan geo(String raw,GeoCityScope.Match city,String kind){
  if(city==null||!("store".equals(kind)||"service".equals(kind)))return new Plan("0=1",new String[0]);
  // Short stems in OSM place names are not service synonyms (масл → Масленица café).
  Plan q=terms(raw,false);if(q.args.length==0)return q;
  List<String> a=new ArrayList<>(Arrays.asList(q.args));a.addAll(city.spellings);a.add(city.region);a.add(kind);
  return new Plan(q.where+" AND city IN ("+String.join(",",Collections.nCopies(city.spellings.size(),"?"))+") AND region=? AND kind=?",a.toArray(new String[0]));
 }
}
