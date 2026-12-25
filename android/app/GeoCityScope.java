package org.microcore.genesis.lab;
import java.util.*;
/** Exact map name and region; no fuzzy/nearest-city inference. */
final class GeoCityScope {
 static final class Match {
  final String name,region;final List<String> spellings;
  Match(String name,String region){this(name,region,Collections.singletonList(name));}
  Match(String name,String region,List<String> spellings){this.name=name;this.region=region;this.spellings=Collections.unmodifiableList(new ArrayList<>(spellings));}
 }
 private static final String[][] REGIONS={
  {"Almaty Region","Алматинская область"},{"Almaty","Алматы"},{"Aqmola","Акмолинская область"},{"Aktobe","Актюбинская область"},{"Astana","Астана"},{"Atyrau Oblisi","Атырауская область"},{"West Kazakhstan","Западно-Казахстанская область"},{"Mangystau","Мангистауская область"},{"Turkistan","Туркестанская область"},{"Pavlodar Region","Павлодарская область"},{"Karaganda","Карагандинская область"},{"Abai Region","Абайская область"},{"Zhetysu Region","Жетысуская область"},{"Ulytau Region","Улутауская область"},{"Kostanay","Костанайская область"},{"Kyzylorda","Кызылординская область"},{"East Kazakhstan","Восточно-Казахстанская область"},{"Shymkent","Шымкент"},{"North Kazakhstan","Северо-Казахстанская область"},{"Zhambyl","Жамбылская область"}
 };
 static String norm(String s){return CatalogSnapshot.query(s).toLowerCase(Locale.ROOT).replace('ё','е');}
 static String mapRegion(String s){for(String[] r:REGIONS)if(norm(r[0]).equals(norm(s)))return r[1];return s==null?"":s;}
 /** A stored GeoNames ID is not permission to silently change the selected city.
  * Require the current active record to still describe the saved name and region. */
 static boolean sameIdentity(String selected,String selectedRegion,String primary,String aliases,String currentRegion){
  String name=norm(selected),region=norm(mapRegion(selectedRegion)),current=norm(mapRegion(currentRegion));
  if(name.isEmpty()||region.isEmpty()||current.isEmpty()||!region.equals(current)||norm(primary).isEmpty())return false;
  if(name.equals(norm(primary)))return true;
  if(aliases!=null)for(String alias:aliases.split(","))if(name.equals(norm(alias)))return true;
  return false;
 }
 static Match resolve(String selected,String region,String primary,String aliases,List<Match> places){
  if(norm(selected).isEmpty())return null;
  String scope=norm(mapRegion(region));Set<String> names=new HashSet<>();
  names.add(norm(selected));if(primary!=null&&!norm(primary).isEmpty())names.add(norm(primary));
  if(aliases!=null)for(String alias:aliases.split(","))if(!norm(alias).isEmpty())names.add(norm(alias));
  boolean official=scope.length()>0&&primary!=null&&!norm(primary).isEmpty();
  Map<String,List<Match>> byRegion=new LinkedHashMap<>();
  for(Match p:places){
   if(norm(p.name).isEmpty()||!scope.isEmpty()&&!scope.equals(norm(p.region)))continue;
   if(norm(p.name).equals(norm(selected))||official&&names.contains(norm(p.name)))byRegion.computeIfAbsent(p.region,k->new ArrayList<>()).add(p);
  }
  if(byRegion.size()!=1)return null;
  List<Match> matches=byRegion.values().iterator().next();
  TreeSet<String> variants=new TreeSet<>();for(Match m:matches)variants.add(m.name);
  if(variants.size()>100)return null;
  String display=variants.contains(selected)?selected:matches.get(0).name;
  return new Match(display,matches.get(0).region,new ArrayList<>(variants));
 }
}
