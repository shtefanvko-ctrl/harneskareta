package org.microcore.genesis.lab;
import java.io.IOException;
final class CatalogRouteTokenTest{
 static String token(char c){return new String(new char[64]).replace('\0',c);}
 public static void main(String[] args)throws Exception{
  String[] current={token('a')};CatalogRouteToken old=new CatalogRouteToken(()->current[0]);
  if(!old.exact().equals(token('a')))throw new AssertionError();
  current[0]=token('b');
  try{old.exact();throw new AssertionError("new grant accepted");}catch(IOException expected){}
  current[0]=token('a');try{old.exact();throw new AssertionError("stale grant revived");}catch(IOException expected){}
  current[0]=token('b');CatalogRouteToken next=new CatalogRouteToken(()->current[0]);if(!next.exact().equals(token('b')))throw new AssertionError();
  current[0]=null;try{next.exact();throw new AssertionError("revocation ignored");}catch(IOException expected){}
  System.out.println("PASS exact signed route grant pinned across same-route reconnect and revoke");
 }
}
