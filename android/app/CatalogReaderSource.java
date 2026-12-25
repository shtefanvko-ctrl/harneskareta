package org.microcore.genesis.lab;
/** Stable drilldown binding: numeric source IDs never cross catalog snapshots. */
final class CatalogReaderSource {
 static String key(CatalogReadSelection.Selected r,String archivedSha){
  if(r==null)return "";
  if(r.source==CatalogReadSelection.Source.BUNDLED_ARCHIVE)return CatalogDatasetSpec.digest(archivedSha)?"archive:"+archivedSha:"";
  if((r.source==CatalogReadSelection.Source.SIGNED_CURRENT||r.source==CatalogReadSelection.Source.SIGNED_PREVIOUS)&&
      r.generation>0&&CatalogDatasetSpec.digest(r.owner)&&CatalogDatasetSpec.digest(r.manifestDigest))
     return "signed:"+r.owner+":"+r.generation+":"+r.manifestDigest;
  return "";
 }
 static boolean matches(String saved,CatalogReadSelection.Selected current,String archivedSha){
  return saved!=null&&!saved.isEmpty()&&saved.equals(key(current,archivedSha));
 }
 static String label(CatalogReadSelection.Selected r,String name){
  if(r.source==CatalogReadSelection.Source.BUNDLED_ARCHIVE)return "Встроенный архив · "+name;
  if(r.source==CatalogReadSelection.Source.UNAVAILABLE)return "Источник недоступен";
  return (r.source==CatalogReadSelection.Source.SIGNED_PREVIOUS?"Предыдущий проверенный снимок · ":"Подписанный снимок · ")+r.generation+" · "+r.manifestDigest.substring(0,12)+" · "+name;
 }
}
