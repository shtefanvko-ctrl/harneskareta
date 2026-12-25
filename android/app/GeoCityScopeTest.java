package org.microcore.genesis.lab;
import java.util.*;
final class GeoCityScopeTest {
 public static void main(String[] args){
  List<GeoCityScope.Match> p=Arrays.asList(new GeoCityScope.Match("Усть-Каменогорск","Восточно-Казахстанская область"),new GeoCityScope.Match("Алматы","Алматы"),new GeoCityScope.Match("Алматы","Алматинская область"),new GeoCityScope.Match("Семей","Абайская область"));
  GeoCityScope.Match x=GeoCityScope.resolve("Öskemen","East Kazakhstan","Öskemen","Өскемен,Усть-Каменогорск",p);
  if(x==null||!x.name.equals("Усть-Каменогорск"))throw new AssertionError("confirmed alias in matched region");
  if(GeoCityScope.resolve("Алматы","","","",p)!=null)throw new AssertionError("ambiguous city must not guess");
  if(GeoCityScope.resolve("Алматы","Almaty","","",p)==null||GeoCityScope.resolve("нет","","","",p)!=null)throw new AssertionError("exact city only");
  if(!NationalRegistryQuery.where(true,8,x).endsWith("city IN (?) AND region=? AND kind=?")||!Arrays.equals(NationalRegistryQuery.args(true,8,"фильтр",x),new String[]{"%фильтр%","Усть-Каменогорск","Восточно-Казахстанская область","store"}))throw new AssertionError("scoped shops");
  if(!NationalRegistryQuery.where(true,9,null).equals("0=1")||NationalRegistryQuery.args(true,9,"",null).length!=0)throw new AssertionError("unresolved gives no results");
  if(!GeoCityScope.sameIdentity("Усть-Каменогорск","Восточно-Казахстанская область","Öskemen","Өскемен,Усть-Каменогорск","East Kazakhstan"))throw new AssertionError("stable alias / translated region");
  if(GeoCityScope.sameIdentity("Усть-Каменогорск","East Kazakhstan","Семей","Семей","Abai Region"))throw new AssertionError("ID reassigned must not change selected city");
  if(GeoCityScope.sameIdentity("Алматы","Almaty","Алматы","","Almaty Region"))throw new AssertionError("same title different region");
  if(GeoCityScope.sameIdentity("Усть-Каменогорск","East Kazakhstan","Ridder","Риддер","East Kazakhstan"))throw new AssertionError("same ID/name replaced");
  if(GeoCityScope.sameIdentity("Алматы","","Алматы","","Almaty"))throw new AssertionError("no saved region cannot prove identity");
  System.out.println("GeoCityScopeTest passed");
 }
}
