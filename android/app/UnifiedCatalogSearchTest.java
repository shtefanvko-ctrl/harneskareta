package org.microcore.genesis.lab;
import java.util.*;
final class UnifiedCatalogSearchTest{
 public static void main(String[] args)throws Exception{
 String data="{\"schema\":1,\"service_snapshot_date\":\"2026-08-06\",\"product_snapshot_date\":\"2026-06-04\",\"service_categories\":[{\"id\":\"s\",\"title\":\"Обслуживание\"}],\"product_categories\":[{\"id\":\"p\",\"title\":\"Масло\"}],\"services\":[{\"id\":\"a\",\"category\":\"s\",\"title\":\"Замена масла\"}],\"products\":[{\"id\":\"a\",\"category\":\"p\",\"title\":\"Масло моторное\"},{\"id\":\"b\",\"category\":\"p\",\"title\":\"Масло 2\"},{\"id\":\"c\",\"category\":\"p\",\"title\":\"Масло 3\"},{\"id\":\"d\",\"category\":\"p\",\"title\":\"Масло 4\"}]}";
 ArchiveCatalog c=ArchiveCatalog.parse(data,null);
 List<UnifiedCatalogSearch.Group> g=UnifiedCatalogSearch.find(c,"масл");if(g.size()!=2||!g.get(0).kind.equals(ArchiveCatalog.SERVICES)||g.get(0).total!=1||g.get(1).total!=4||g.get(1).preview.size()!=3)throw new AssertionError("result groups and preview");
 if(!UnifiedCatalogSearch.find(c,"missing").isEmpty()||!UnifiedCatalogSearch.find(c,"").isEmpty())throw new AssertionError("no inventing matches");
 System.out.println("UnifiedCatalogSearchTest passed");
 }
}
