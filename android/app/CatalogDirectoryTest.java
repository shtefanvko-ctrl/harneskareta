package org.microcore.genesis.lab;
import java.util.*;
final class CatalogDirectoryTest {
 public static void main(String[] args){
  if(CatalogDirectory.COUNT!=14||CatalogDirectory.DETAILS.length!=14||CatalogDirectory.ICONS.length!=14||new HashSet<>(Arrays.asList(CatalogDirectory.TITLES)).size()!=14)throw new AssertionError("all 14 user-visible sources");
  if(!ArchiveCatalog.SERVICES.equals(CatalogDirectory.basic(0))||!ArchiveCatalog.STORES.equals(CatalogDirectory.basic(3))||!ArchiveCatalog.WORKSHOPS.equals(CatalogDirectory.basic(4))||CatalogDirectory.basic(6)!=null||CatalogDirectory.valid(-1)||CatalogDirectory.valid(14))throw new AssertionError("route scope");
  System.out.println("CatalogDirectoryTest passed");
 }
}
