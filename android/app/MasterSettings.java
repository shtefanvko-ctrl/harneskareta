package org.microcore.genesis.lab;
import java.util.*;
import org.json.*;
/** Preview-only master offer settings and day exceptions; never creates a live provider. */
final class MasterSettings {
 static final int MAX_SERVICES=256, MAX_DAYS=366;
 static final class Profession {
  final String id,title,icon; final String[] categories;
  Profession(String id,String title,String icon,String...cats){this.id=id;this.title=title;this.icon=icon;categories=cats;}
  boolean includes(String category){return Arrays.asList(categories).contains(category);}
 }
 static final Profession[] PROFESSIONS={
  new Profession("auto_electric","Автоэлектрик","kit_service_electrics","electrical","lighting","multimedia_security","diagnostics"),
  new Profession("mechanic","Автомеханик","kit_service_repair","maintenance","engine","fuel","cooling_heating","exhaust","transmission","suspension_steering","brakes","diagnostics"),
  new Profession("diagnost","Диагност","owner_diagnostic_scan","diagnostics","electrical","engine"),
  new Profession("motorist","Моторист","owner_parts_engine","engine","fuel","cooling_heating","exhaust","maintenance"),
  new Profession("body","Кузовщик","kit_service_bodywork","body_welding","glass"),
  new Profession("tires","Шиномонтажник","kit_service_tires","tires","alignment"),
  new Profession("climate","Климат и отопление","kit_service_ac","climate","cooling_heating"),
  new Profession("paint","Маляр","kit_service_painting","paint","body_welding"),
  new Profession("detail","Детейлер","kit_service_wash","wash","detailing"),
  new Profession("home_electric","Электрик","owner_parts_electrical"),
  new Profession("plumber","Сантехник","owner_parts_tools"),
  new Profession("device","Мастер бытовой техники","kit_service_repair")
 };
 static Profession profession(String id){for(Profession p:PROFESSIONS)if(p.id.equals(id))return p;return null;}
 static final class Offer {
  final String id,category;final int price,minutes;
  Offer(String id,String category,int price,int minutes){this.id=id;this.category=category;this.price=price;this.minutes=minutes;}
  boolean valid(){return id!=null&&id.matches("[A-Za-z0-9_.:/-]{1,150}")&&category!=null&&category.matches("[a-z0-9_]{1,80}")&&price>0&&price<=100000000&&minutes>=15&&minutes<=720&&minutes%15==0;}
 }
 static final class Day {
  final int offset,start,end,breakStart,breakEnd; final boolean working;
  Day(int offset,boolean working,int start,int end,int bs,int be){this.offset=offset;this.working=working;this.start=start;this.end=end;breakStart=bs;breakEnd=be;}
  boolean valid(){return MasterCalendar.validOffset(offset)&&(working?start>=0&&end<=1440&&start<end&&start%15==0&&end%15==0&&(breakStart==0&&breakEnd==0||breakStart>=start&&breakEnd<=end&&breakStart<breakEnd&&breakStart%15==0&&breakEnd%15==0):start==0&&end==0&&breakStart==0&&breakEnd==0);}
  boolean allows(MasterExchangeDemo.Slot slot){return slot!=null&&slot.day==offset&&working&&slot.start>=start&&slot.end()<=end&&(breakStart==breakEnd||slot.end()<=breakStart||slot.start>=breakEnd);}
 }
 private final String catalogKey; private final SortedSet<String> professions; private final SortedMap<String,Offer> offers;private final SortedMap<Integer,Day> days;
 private MasterSettings(String key,SortedSet<String> p,SortedMap<String,Offer> o,SortedMap<Integer,Day> d){catalogKey=o.isEmpty()?"":key;professions=Collections.unmodifiableSortedSet(new TreeSet<>(p));offers=Collections.unmodifiableSortedMap(new TreeMap<>(o));days=Collections.unmodifiableSortedMap(new TreeMap<>(d));}
 static MasterSettings empty(){return new MasterSettings("",new TreeSet<>(),new TreeMap<>(),new TreeMap<>());}
 boolean emptyState(){return professions.isEmpty()&&offers.isEmpty()&&days.isEmpty();}
 boolean selected(String id){return professions.contains(id);}
 boolean categoryEnabled(String cat){for(String p:professions){Profession f=profession(p);if(f!=null&&f.includes(cat))return true;}return false;}
 Offer offer(String id){return offers.get(id);}
 Day day(int offset){return days.get(offset);}
 boolean allows(MasterExchangeDemo.Slot slot){if(slot==null||!slot.valid())return false;Day d=day(slot.day);return d==null||d.allows(slot);}
 int count(String profession){Profession p=profession(profession);int n=0;if(p!=null)for(Offer o:offers.values())if(p.includes(o.category))n++;return n;}
 MasterSettings select(String id,boolean enabled){
  if(profession(id)==null)return null;TreeSet<String> p=new TreeSet<>(professions);TreeMap<String,Offer> o=new TreeMap<>(offers);
  if(enabled)p.add(id);else{p.remove(id);o.values().removeIf(v->{for(String x:p)if(profession(x).includes(v.category))return false;return true;});}
  return new MasterSettings(catalogKey,p,o,days);
 }
 /** Local offer changes require current verified scope. Removing an old offer never rebinds its ID. */
 MasterSettings setOffer(Offer o,boolean enabled,MasterOfferCatalogScope scope){
  if(o==null||o.id==null)return null;TreeMap<String,Offer> next=new TreeMap<>(offers);
  if(!enabled){if(!next.containsKey(o.id))return this;Offer old=next.get(o.id);if(!old.category.equals(o.category))return null;next.remove(o.id);return new MasterSettings(catalogKey,professions,next,days);}
  if(scope==null||!catalogKey.isEmpty()&&!catalogKey.equals(scope.identity())||scope.exact(scope.identity(),o.category,o.id)==null)return null;
  return restoreOffer(o,scope.identity());
 }
 private MasterSettings restoreOffer(Offer o,String key){
  if(o==null||!o.valid()||!categoryEnabled(o.category)||!offers.containsKey(o.id)&&offers.size()>=MAX_SERVICES)return null;
  TreeMap<String,Offer> next=new TreeMap<>(offers);
  Offer before=next.get(o.id);if(before!=null&&!before.category.equals(o.category))return null;next.put(o.id,o);
  return new MasterSettings(key,professions,next,days);
 }
 MasterSettings clearOffers(){return new MasterSettings("",professions,new TreeMap<>(),days);}
 String identity(){return catalogKey;}
 boolean verifiedCatalog(MasterOfferCatalogScope scope){if(offers.isEmpty())return true;if(scope==null||!catalogKey.equals(scope.identity()))return false;for(Offer o:offers.values())if(scope.exact(catalogKey,o.category,o.id)==null)return false;return true;}
 /** True only for additions/changes, not explicit deletions or profession/schedule changes. */
 boolean needsVerifiedScopeFrom(MasterSettings prior){
  if(prior==null)return true;
  for(Offer o:offers.values()){Offer old=prior.offers.get(o.id);if(old==null||!o.category.equals(old.category)||o.price!=old.price||o.minutes!=old.minutes||!catalogKey.equals(prior.catalogKey))return true;}
  return false;
 }
 boolean canCommitOffersFrom(MasterSettings prior,MasterOfferCatalogScope fresh){
  if(prior==null)return false;
  if(!prior.offers.isEmpty()&&!offers.isEmpty()&&!catalogKey.equals(prior.catalogKey))return false;
  return !needsVerifiedScopeFrom(prior)||verifiedCatalog(fresh);
 }
 private static boolean legacyKey(String key){return key!=null&&key.startsWith("owner-services:")&&CatalogDatasetSpec.digest(key.substring("owner-services:".length()));}
 MasterSettings setDay(Day day){
  if(day==null||!day.valid()||!days.containsKey(day.offset)&&days.size()>=MAX_DAYS)return null;TreeMap<Integer,Day> next=new TreeMap<>(days);next.put(day.offset,day);return new MasterSettings(catalogKey,professions,offers,next);
 }
 boolean consistent(MasterExchangeDemo exchange){
  if(exchange==null)return false;
  for(MasterExchangeDemo.Request r:MasterExchangeDemo.REQUESTS){MasterExchangeDemo.Slot held=exchange.held(r.id),proposal=exchange.proposal(r.id);if(held!=null&&!allows(held)||proposal!=null&&!allows(proposal))return false;}
  return true;
 }
 JSONObject encode(){
  try{JSONArray p=new JSONArray(),o=new JSONArray(),d=new JSONArray();
   for(String id:professions)p.put(id);
   for(Offer v:offers.values())o.put(new JSONArray().put(v.id).put(v.category).put(v.price).put(v.minutes));
   for(Day v:days.values())d.put(new JSONArray().put(v.offset).put(v.working?1:0).put(v.start).put(v.end).put(v.breakStart).put(v.breakEnd));
   return new JSONObject().put("schema",legacyKey(catalogKey)?1:2).put("catalog",catalogKey).put("professions",p).put("offers",o).put("days",d);
  }catch(JSONException e){throw new IllegalStateException(e);}
 }
 static MasterSettings decode(JSONObject x){
  try{if(x.length()!=5||!(x.get("schema") instanceof Integer)||!(x.get("catalog") instanceof String))return null;
   int schema=x.getInt("schema");String key=x.getString("catalog");
   if(schema!=1&&schema!=2||schema==1&&!legacyKey(key)||schema==2&&!key.isEmpty()&&!MasterOfferCatalogScope.validKey(key))return null;
   MasterSettings s=empty();JSONArray p=x.getJSONArray("professions"),o=x.getJSONArray("offers"),d=x.getJSONArray("days");
   if(p.length()>PROFESSIONS.length||o.length()>(schema==1?109:MAX_SERVICES)||d.length()>MAX_DAYS||o.length()>0&&key.isEmpty()||schema==2&&o.length()==0&&!key.isEmpty())return null;
   for(int i=0;i<p.length();i++){Object v=p.get(i);if(!(v instanceof String)||s.selected((String)v))return null;s=s.select((String)v,true);if(s==null)return null;}
   for(int i=0;i<o.length();i++){JSONArray a=o.getJSONArray(i);if(a.length()!=4||!(a.get(0) instanceof String)||!(a.get(1) instanceof String)||!(a.get(2) instanceof Integer)||!(a.get(3) instanceof Integer))return null;Offer offer=new Offer(a.getString(0),a.getString(1),a.getInt(2),a.getInt(3));if(s.offer(offer.id)!=null)return null;s=s.restoreOffer(offer,key);if(s==null)return null;}
   for(int i=0;i<d.length();i++){JSONArray a=d.getJSONArray(i);if(a.length()!=6)return null;for(int j=0;j<6;j++)if(!(a.get(j) instanceof Integer))return null;if(a.getInt(1)!=0&&a.getInt(1)!=1||s.day(a.getInt(0))!=null)return null;s=s.setDay(new Day(a.getInt(0),a.getInt(1)==1,a.getInt(2),a.getInt(3),a.getInt(4),a.getInt(5)));if(s==null)return null;}
   return s;
  }catch(Exception invalid){return null;}
 }
 boolean same(MasterSettings other){return other!=null&&encode().toString().equals(other.encode().toString());}
 static int parseTime(String text){if(text==null||!text.matches("[0-9]{2}:[0-9]{2}"))return -1;int h=Integer.parseInt(text.substring(0,2)),m=Integer.parseInt(text.substring(3));if(h>24||m>59||h==24&&m!=0)return -1;return h*60+m;}
 static List<ArchiveCatalog.Category> categories(MasterOfferCatalogScope scope,Profession p){return scope==null||p==null?Collections.emptyList():scope.categories(new HashSet<>(Arrays.asList(p.categories)));}
}
