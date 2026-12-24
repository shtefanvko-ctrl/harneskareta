package org.microcore.genesis.lab;
import java.util.*;
/** Group direct literal matches from the saved local archive; never infer providers or stock. */
final class UnifiedCatalogSearch {
 static final int PREVIEW=3;
 static final String[] KINDS={ArchiveCatalog.SERVICES,ArchiveCatalog.WORKSHOPS,ArchiveCatalog.PRODUCTS,ArchiveCatalog.STORES,ArchiveCatalog.OEM,ArchiveCatalog.VEHICLES};
 static final String[] TITLES={"Услуги","Мастерские Усть-Каменогорска","Товары и запчасти","Магазины Усть-Каменогорска","Номера OE","Автомобили"};
 static final class Group{final String kind,title;final int total;final List<ArchiveCatalog.Item> preview;Group(String kind,String title,List<ArchiveCatalog.Item> items){this.kind=kind;this.title=title;this.total=items.size();this.preview=new ArrayList<>(items.subList(0,Math.min(PREVIEW,items.size())));}}
 static List<Group> find(ArchiveCatalog catalog,String query){
  List<Group> groups=new ArrayList<>();if(CatalogSnapshot.query(query).isEmpty())return groups;
  for(int i=0;i<KINDS.length;i++){List<ArchiveCatalog.Item> items=catalog.filtered(KINDS[i],query);if(!items.isEmpty())groups.add(new Group(KINDS[i],TITLES[i],items));}
  return groups;
 }
}
