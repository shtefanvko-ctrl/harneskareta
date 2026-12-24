package org.microcore.genesis.lab;
import java.util.*;
final class HistoricalFuelQueryTest {
 public static void main(String[] args){
 String[] q=HistoricalFuelQuery.args("Toyota Camry 1997");
 if(!Arrays.equals(q,new String[]{"%toyota%","%camry%","%1997%"})||HistoricalFuelQuery.where(q).split("\\?",-1).length!=4)throw new AssertionError("multi-token bound query");
 if(!Arrays.equals(HistoricalFuelQuery.args("%_"),new String[]{"%\\%\\_%"})||!HistoricalFuelQuery.where(HistoricalFuelQuery.args("")).equals("1=1"))throw new AssertionError("literal search and empty");
 System.out.println("HistoricalFuelQueryTest passed");
 }
}
