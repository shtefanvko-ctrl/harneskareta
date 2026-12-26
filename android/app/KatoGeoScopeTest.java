package org.microcore.genesis.lab;
import java.io.*;import java.nio.file.*;import java.util.*;
final class KatoGeoScopeTest {
 public static void main(String[] args)throws Exception{
  KatoCityIndex idx=KatoCityIndex.read(Files.newInputStream(Paths.get(args[0])));
  List<GeoCityScope.Match> places=Arrays.asList(
   new GeoCityScope.Match("Орал","Западно-Казахстанская область"),
   new GeoCityScope.Match("Орал","Атырауская область"),
   new GeoCityScope.Match("Усть-Каменогорск","Восточно-Казахстанская область"),
   new GeoCityScope.Match("Алматы","Алматы"),
   new GeoCityScope.Match("Алматы","Алматинская область"));
  GeoCityScope.Match x=KatoGeoScope.resolve(idx,"271010000","Уральск","Западно-Казахстанская область",places);
  if(x==null||!x.name.equals("Орал")||!x.region.equals("Западно-Казахстанская область"))throw new AssertionError("exact Kazakh alias");
  if(KatoGeoScope.resolve(idx,"271010000","Уральск","Атырауская область",places)!=null)throw new AssertionError("wrong saved region");
  if(KatoGeoScope.resolve(idx,"631010000","Уральск","Западно-Казахстанская область",places)!=null)throw new AssertionError("stale city id");
  if(KatoGeoScope.resolve(idx,"1520316","Усть-Каменогорск","Восточно-Казахстанская область",places)!=null)throw new AssertionError("GeoNames not KATO");
  if(KatoGeoScope.resolve(idx,"111810000","Степногорск","Акмолинская область",places)!=null)throw new AssertionError("unknown map must remain unknown");
  if(KatoGeoScope.resolve(idx,"750000000","Алматы","Алматы",places)==null)throw new AssertionError("republic city");
  System.out.println("PASS KATO exact bilingual map scope, stale ID/region and missing map refused");
 }
}
