package org.microcore.genesis.lab;
import java.util.*;
final class ObdAdapterChoiceTest{
 static void check(boolean b){if(!b)throw new AssertionError();}
 public static void main(String[] args){
  List<String> ids=Arrays.asList("a","b","c");
  check(ObdAdapterChoice.choose("",ids,Arrays.asList("Headphones","ELM327","OBDII"),Arrays.asList(true,true,false))==1);
  check(ObdAdapterChoice.choose("",ids,Arrays.asList("Headphones","ELM327","OBDII"),Arrays.asList(true,true,true))==-1);
  check(ObdAdapterChoice.choose("c",ids,Arrays.asList("Headphones","ELM327","Custom"),Arrays.asList(true,true,true))==2);
  check(ObdAdapterChoice.choose("c",ids,Arrays.asList("Headphones","ELM327","Custom"),Arrays.asList(true,true,false))==1);
  check(ObdAdapterChoice.choose("",ids,Arrays.asList("Headphones","Other","Custom"),Arrays.asList(true,true,true))==-1);
  check(ObdAdapterChoice.choose("",ids,Arrays.asList("Headphones","obd","Custom"),Arrays.asList(true,true,true))==1);
  System.out.println("PASS unique recognizable paired Classic, remembered verified device, ambiguous/unknown/BLE not auto-selected");
 }
}
