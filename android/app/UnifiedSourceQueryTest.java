package org.microcore.genesis.lab;
import java.util.*;
final class UnifiedSourceQueryTest {
 public static void main(String[] args){
  GeoCityScope.Match city=new GeoCityScope.Match("Усть-Каменогорск","Восточно-Казахстанская область");
  UnifiedSourceQuery.Plan p=UnifiedSourceQuery.geo("масло",city,"service");
  if(!Arrays.equals(p.args,new String[]{"%масло%","Усть-Каменогорск","Восточно-Казахстанская область","service"}))throw new AssertionError("query scoped to city");
  if(!UnifiedSourceQuery.geo("масла",city,"service").args[0].equals("%масла%"))throw new AssertionError("do not widen place names by archive stemming");
  if(!UnifiedSourceQuery.geo("масло",null,"service").where.equals("0=1"))throw new AssertionError("no guessed city");
  p=UnifiedSourceQuery.products("Toyota 123");if(p.args.length!=2||p.where.split("\\?",-1).length!=3)throw new AssertionError("bound terms");
  if(!UnifiedSourceQuery.products("").where.equals("0=1"))throw new AssertionError("no all-data query");
  System.out.println("UnifiedSourceQueryTest passed");
 }
}
