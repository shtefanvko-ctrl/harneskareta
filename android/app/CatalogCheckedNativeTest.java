package org.microcore.genesis.lab;
import java.io.IOException;
final class CatalogCheckedNativeTest{
 public static void main(String[] args)throws Exception{
  boolean blocked=false;
  try{new CatalogCheckedNative("/private/fixture",new String(new char[64]).replace('\0','a'),null,new String(new char[64]).replace('\0','b'));}
  catch(IOException e){blocked=e.getMessage().contains("readback unavailable");}
  if(!blocked)throw new AssertionError("missing JNI must refuse before any network bind");
  System.out.println("PASS missing native process-network readback blocks before binding");
 }
}
