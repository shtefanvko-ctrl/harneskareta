package org.microcore.genesis.lab;
import java.io.IOException;
final class CatalogLanRouteTest{
 static void need(boolean b){if(!b)throw new AssertionError();}
 static void mainTest(String[] args)throws Exception{
  CatalogLanRoute r=CatalogLanRoute.parse("192.168.1.10:9934");
  need(r.port==9934&&CatalogLanRoute.directlyReachable(CatalogLanRoute.parseIpv4("192.168.1.11"),24,r.ip));
  need(!CatalogLanRoute.directlyReachable(CatalogLanRoute.parseIpv4("192.168.2.11"),24,r.ip));
  need(!CatalogLanRoute.directlyReachable(r.ip,24,r.ip));
  need(!CatalogLanRoute.directlyReachable(CatalogLanRoute.parseIpv4("192.168.1.11"),24,CatalogLanRoute.parseIpv4("192.168.1.255")));
  for(String s:new String[]{"example.com:9934","8.8.8.8:9934","127.0.0.1:9934","192.168.001.1:9934","192.168.1.1:0","192.168.1.1:65536","[::1]:80","0.0.0.0:80"}){
   try{CatalogLanRoute.parse(s);throw new AssertionError(s);}catch(IOException e){}
  }
  System.out.println("PASS numeric literal private route, same subnet, no loopback/DNS/public/broadcast");
 }
 public static void main(String[] args)throws Exception{mainTest(args);}
}
