package org.microcore.genesis.lab;
import java.util.*;
public final class NationalRegistryQueryTest {
 public static void main(String[] args){
  if(!NationalRegistryQuery.like("Ёж%_").equals("%еж\\%\\_%"))throw new AssertionError("LIKE normalize");
  if(!Arrays.equals(NationalRegistryQuery.args(true,1,"СТО"),new String[]{"%сто%","Усть-Каменогорск"}))throw new AssertionError("city filter");
  if(!NationalRegistryQuery.where(true,4).endsWith("city=''"))throw new AssertionError("unknown city");
  if(!Arrays.equals(NationalRegistryQuery.args(false,4,"001"),new String[]{"%001%","SKPP"}))throw new AssertionError("source filter");
  if(NationalRegistryQuery.page(1000,41)!=1||NationalRegistryQuery.page(10,0)!=0)throw new AssertionError("paging");
  if(!Arrays.equals(NationalRegistryQuery.argsExtra(2,"Ремонт"),new String[]{"%ремонт%","KARETA_CANDIDATE"}))throw new AssertionError("archive extra");
  if(!Arrays.equals(NationalRegistryQuery.args(true,5,"Школа"),new String[]{"%школа%","facility"}))throw new AssertionError("facility filter");
  if(!NationalRegistryQuery.territories(true,6)||NationalRegistryQuery.territories(false,6))throw new AssertionError("territories only in geography");
  if(!Arrays.equals(NationalRegistryQuery.args(true,6,"ӨСКЕМЕН"),new String[]{"%өскемен%"}))throw new AssertionError("territory names");
  if(!NationalRegistryQuery.where(true,6).equals(NationalRegistryQuery.where(true,0)))throw new AssertionError("separate territory selection");
  System.out.println("national registry query PASS");
 }
}
