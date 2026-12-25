package org.microcore.genesis.lab;
final class CatalogPassiveCeremonyTest{
 static void yes(boolean b){if(!b)throw new AssertionError();}
 public static void main(String[] args){
  CatalogPassiveCeremony c=new CatalogPassiveCeremony();
  c.begin(100);
  yes(!c.canWait(101,true,false,false,false,false));
  yes(!c.copy(101,true,true,false,false));
  yes(!c.copy(101,true,false,true,false));
  yes(!c.copy(101,true,false,false,true));
  yes(c.copy(101,true,false,false,false));
  yes(c.canWait(1000,true,false,false,false,false)&&c.remaining(1000)==299100);
  yes(!c.canWait(1000,false,false,false,false,false));
  yes(!c.canWait(1000,true,true,false,false,false));
  yes(!c.canWait(1000,true,false,true,false,false));
  yes(!c.canWait(1000,true,false,false,true,false));
  yes(!c.canWait(1000,true,false,false,false,true));
  yes(c.canWait(300099,true,false,false,false,false)&&!c.canWait(300100,true,false,false,false,false)&&c.expired(300100));
  c.retire();yes(!c.copied()&&!c.canWait(300101,true,false,false,false,false));
  c.begin(Long.MAX_VALUE-1);yes(!c.copy(Long.MAX_VALUE-1,true,false,false,false));
  c.begin(1000);yes(!c.copy(999,true,false,false,false));
  System.out.println("PASS explicit copied pending challenge only, background unapproved/no in-flight, elapsed expiry, finishing and overflow refusal");
 }
}
