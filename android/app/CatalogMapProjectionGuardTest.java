package org.microcore.genesis.lab;
final class CatalogMapProjectionGuardTest{
 public static void main(String[] a)throws Exception{
  if(CatalogMapProjectionGuard.known(null)||CatalogMapProjectionGuard.known(new byte[0])||CatalogMapProjectionGuard.known(new byte[74110]))throw new AssertionError("unknown image accepted");
  System.out.println("PASS missing, truncated or same-size unknown map projection refused");
 }
}
