package org.microcore.genesis.lab;
import java.util.Arrays;
final class CityPickerQueryTest{
 public static void main(String[] args){
  if(!Arrays.equals(CityPickerQuery.args("Өскемен%",100),new String[]{"%өскемен\\%%","40"}))throw new AssertionError("bounded escaped search");
  if(!"Усть-Каменогорск".equals(CityPickerQuery.display(1520316,"Öskemen","Өскемен,Усть-Каменогорск","Өскемен")))throw new AssertionError("known canonical city");
  if(!"Ridder".equals(CityPickerQuery.display(1520316,"Ridder","Риддер","test")))throw new AssertionError("known ID without source alias cannot invent name");
  if(!"Семей".equals(CityPickerQuery.display(1,"Semey","Семей,Semey","семей")))throw new AssertionError("exact source alias");
  if(!CityPickerQuery.WHERE.contains("status='reference_only'")||!CityPickerQuery.WHERE.contains("feature_class='P'"))throw new AssertionError("no historical/admin suggestion");
  System.out.println("CityPickerQueryTest passed");
 }
}
