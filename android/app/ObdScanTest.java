package org.microcore.genesis.lab;
import java.io.*;
final class ObdScanTest{
 static int active,opened;static boolean failFirst,allModes,failClose;
 static ObdScan.Factory factory(){return ()->{
  if(active!=0)throw new AssertionError("overlap");active++;int n=++opened;
  return new ObdScan.Link(){public void connect()throws IOException{if(failFirst&&n==1)throw new IOException("connection");}
   public String read(ElmWire.Cmd c){switch(c){
    case RESET_ADAPTER:return "ELM327 v1.5";case SUPPORTED:return "41 00 BE 3E B8 13";case DESCRIBE_PROTOCOL:return "AUTO, ISO 15765-4 (CAN 11/500)";
    case CURRENT:return "43 02 01 33 03 00";case PENDING:return allModes?"47 01 03 00":"NO DATA";case PERMANENT:return allModes?"4A 01 03 00":"4A 00";case RPM:return "41 0C 1F 40";case SPEED:return "41 0D 64";case COOLANT:return "41 05 7B";default:return "OK";
   }}
   public void close(){active--;if(failClose)throw new IllegalStateException("close not confirmed");}};
 };}
 // Distinguish actual transport outcomes, and prove fallback never overlaps.
 static ObdScan.Report terminal(String phase){
  int[] opens={0},links={0};
  ObdScan.Report r=ObdScan.run(()->{
   if(links[0]!=0)throw new AssertionError("overlap");
   opens[0]++;links[0]++;
   return new ObdScan.Link(){
    public void connect()throws IOException{
     if(phase.equals("spp-timeout"))throw new java.net.SocketTimeoutException();
     if(phase.equals("spp-io"))throw new IOException();
    }
    public String read(ElmWire.Cmd c)throws IOException{
     if(phase.equals("ecu-timeout"))throw new java.net.SocketTimeoutException();
     if(phase.equals("ecu-io"))throw new IOException();
     return c==ElmWire.Cmd.RESET_ADAPTER?"ELM327 v1.5":c==ElmWire.Cmd.SUPPORTED?"NO DATA":"OK";
    }
    public void close(){links[0]--;}
   };
  },()->false);
  check(links[0]==0&&opens[0]==(phase.equals("no-data")?1:2));
  return r;
 }
 static void check(boolean b){if(!b)throw new AssertionError();}
 public static void main(String[] a){
  ObdScan.Report r=ObdScan.run(factory(),()->false);check(r.status==ObdPilot.Kind.OK&&r.details.contains("P0133, P0300")&&r.details.contains("нет данных от ЭБУ")&&r.details.contains("2000")&&opened==1&&active==0);
  check(r.codes.size()==2&&r.codes.get(0).value.equals("P0133")&&r.codes.get(1).value.equals("P0300")&&r.codes.get(0).mode==ObdScan.DtcMode.CURRENT);
  failFirst=true;opened=0;r=ObdScan.run(factory(),()->false);check(r.status==ObdPilot.Kind.OK&&r.details.contains("резервный декодер")&&opened==2&&active==0);
  failFirst=false;allModes=true;opened=0;r=ObdScan.run(factory(),()->false);
  check(r.status==ObdPilot.Kind.OK&&r.codes.size()==4);
  check(r.codes.get(2).mode==ObdScan.DtcMode.PENDING&&r.codes.get(2).value.equals("P0300"));
  check(r.codes.get(3).mode==ObdScan.DtcMode.PERMANENT&&r.codes.get(3).value.equals("P0300"));
  failClose=true;opened=0;r=ObdScan.run(factory(),()->false);
  check(r.status==ObdPilot.Kind.DENIED&&r.codes.isEmpty()&&opened==1);
  failClose=false;
  opened=0;r=ObdScan.run(factory(),()->true);check(r.status==ObdPilot.Kind.CANCELLED&&opened==0&&r.codes.isEmpty());
  check(terminal("spp-timeout").details.contains("SPP: истекло"));
  check(terminal("spp-io").details.contains("установить Bluetooth"));
  check(terminal("ecu-timeout").details.contains("Bluetooth соединён, но"));
  check(terminal("ecu-io").details.contains("Bluetooth был соединён"));
  check(terminal("no-data").status==ObdPilot.Kind.NO_DATA);
  System.out.println("ObdScanTest PASS: SPP vs ECU, bounded two attempts, NO DATA no fallback");
 }
}
