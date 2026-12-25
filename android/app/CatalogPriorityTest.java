package org.microcore.genesis.lab;
import java.util.*;
final class CatalogPriorityTest{
 public static void main(String[] args){
  List<String> p=CatalogDatasetSpec.priority();
  if(p.size()!=28||!p.get(0).equals("kareta-offline-seed")||!new HashSet<>(p).equals(CatalogDatasetSpec.ALL.keySet()))throw new AssertionError();
  int off=p.indexOf("off-attribution");for(String id:CatalogDatasetSpec.ALL.keySet())if(!id.startsWith("off-")&&p.indexOf(id)>=off)throw new AssertionError();
  System.out.println("PASS seed first, all 28 preserved, large OFF deferred");
 }
}
