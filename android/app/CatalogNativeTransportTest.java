package org.microcore.genesis.lab;
import java.io.IOException;
final class CatalogNativeTransportTest{
 public static void main(String[] args){
  boolean denied=false;try{CatalogNativeTransport.open("/test",CatalogReceiptTest.hex('a'),"127.0.0.1:9000",null);}
  catch(IOException e){denied=true;}
  if(!denied)throw new AssertionError("absent native transport must fail closed");
  System.out.println("Native transport unavailable fails closed PASS");
 }
}
