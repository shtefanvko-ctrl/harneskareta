package org.microcore.genesis.lab;
import java.io.*;
final class ObdScanTest{
 static int active,opened;static boolean failFirst;
 static ObdScan.Factory factory(){return ()->{
  if(active!=0)throw new AssertionError("overlap");active++;int n=++opened;
  return new ObdScan.Link(){public void connect()throws IOException{if(failFirst&&n==1)throw new IOException("connection");}
   public String read(ElmWire.Cmd c){switch(c){
    case RESET_ADAPTER:return "ELM327 v1.5";case SUPPORTED:return "41 00 BE 3E B8 13";case DESCRIBE_PROTOCOL:return "AUTO, ISO 15765-4 (CAN 11/500)";
    case CURRENT:return "43 02 01 33 03 00";case PENDING:return "NO DATA";case PERMANENT:return "4A 00";case RPM:return "41 0C 1F 40";case SPEED:return "41 0D 64";case COOLANT:return "41 05 7B";default:return "OK";
   }}
   public void close(){active--;}};
 };}
 static void check(boolean b){if(!b)throw new AssertionError();}
 public static void main(String[] a){
  ObdScan.Report r=ObdScan.run(factory(),()->false);check(r.status==ObdPilot.Kind.OK&&r.details.contains("P0133, P0300")&&r.details.contains("нет данных от ЭБУ")&&r.details.contains("2000")&&opened==1&&active==0);
  failFirst=true;opened=0;r=ObdScan.run(factory(),()->false);check(r.status==ObdPilot.Kind.OK&&r.details.contains("резервный декодер")&&opened==2&&active==0);
  opened=0;r=ObdScan.run(factory(),()->true);check(r.status==ObdPilot.Kind.CANCELLED&&opened==0);
  System.out.println("ObdScanTest PASS");
 }
}
