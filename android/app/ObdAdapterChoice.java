package org.microcore.genesis.lab;
import java.util.*;
/** Auto only an explicitly previously successful bonded unit or one recognizable Classic candidate. */
final class ObdAdapterChoice{
 static boolean named(String n){
  if(n==null)return false;String x=n.toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9]","");
  return x.startsWith("ELM327")||x.equals("ELM")||x.equals("OBD")||x.startsWith("OBDII")||x.startsWith("OBD2")||x.startsWith("OBDLINK")||x.startsWith("VLINKER")||x.equals("VLINK");
 }
 static int choose(String previous,List<String> ids,List<String> names,List<Boolean> classic){
  if(ids==null||names==null||classic==null||ids.size()!=names.size()||ids.size()!=classic.size())throw new IllegalArgumentException("adapter list");
  if(previous!=null&&!previous.isEmpty())for(int i=0;i<ids.size();i++)if(Boolean.TRUE.equals(classic.get(i))&&previous.equals(ids.get(i)))return i;
  int found=-1;for(int i=0;i<ids.size();i++)if(Boolean.TRUE.equals(classic.get(i))&&named(names.get(i))){if(found!=-1)return -1;found=i;}
  return found;
 }
}
