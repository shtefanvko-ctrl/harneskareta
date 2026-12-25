package org.microcore.genesis.lab;
import java.io.IOException;
/** Numeric private IPv4 route only. No hostname resolution or fallback. */
final class CatalogLanRoute {
 final byte[] ip;final int port;final String socket;
 private CatalogLanRoute(byte[] ip,int port,String socket){this.ip=ip;this.port=port;this.socket=socket;}
 static byte[] parseIpv4(String s)throws IOException{
  if(s==null||s.length()>15)throw new IOException("invalid IPv4");
  String[] p=s.split("\\.",-1);if(p.length!=4)throw new IOException("invalid IPv4");
  byte[] a=new byte[4];for(int i=0;i<4;i++){
   if(!p[i].matches("0|[1-9][0-9]{0,2}"))throw new IOException("invalid IPv4");
   int n=Integer.parseInt(p[i]);if(n>255)throw new IOException("invalid IPv4");a[i]=(byte)n;
  }
  if(!privateIpv4(a))throw new IOException("private IPv4 required");return a;
 }
 static boolean privateIpv4(byte[] a){
  if(a==null||a.length!=4)return false;int x=a[0]&255,y=a[1]&255;
  return x==10||x==172&&y>=16&&y<=31||x==192&&y==168;
 }
 static CatalogLanRoute parse(String s)throws IOException{
  if(s==null||s.length()>21)throw new IOException("invalid route");
  int i=s.indexOf(':');if(i<=0||i!=s.lastIndexOf(':'))throw new IOException("invalid route");
  byte[] ip=parseIpv4(s.substring(0,i));String p=s.substring(i+1);
  if(!p.matches("[1-9][0-9]{0,4}"))throw new IOException("invalid port");
  int n=Integer.parseInt(p);if(n>65535)throw new IOException("invalid port");
  return new CatalogLanRoute(ip,n,s);
 }
 private static long bits(byte[] a){long n=0;for(byte b:a)n=(n<<8)|(b&255);return n;}
 static boolean directlyReachable(byte[] local,int prefix,byte[] peer){
  if(!privateIpv4(local)||!privateIpv4(peer)||prefix<1||prefix>30)return false;
  long l=bits(local),p=bits(peer),mask=(0xffffffffL<<(32-prefix))&0xffffffffL;
  long host=p&~mask;
  return l!=p&&(l&mask)==(p&mask)&&host!=0&&host!=(~mask&0xffffffffL);
 }
}
