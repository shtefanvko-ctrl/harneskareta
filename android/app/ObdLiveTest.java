package org.microcore.genesis.lab;
import java.util.*;
final class ObdLiveTest{
 static void check(boolean b){if(!b)throw new AssertionError();}
 static void rejectedProtocol(String dp,String dpn,String mask,boolean denyMemory,boolean cancelAfterDp){
  int[] closed={0},started={0},samples={0},measured={0},tp={0},memory={0};
  boolean[] cancel={false};ObdLive live=new ObdLive();
  ObdLive.Outcome o=live.run(()->new ObdScan.Link(){
   public void connect(){}
   public void close(){closed[0]++;}
   public String read(ElmWire.Cmd c){switch(c){
    case RESET_ADAPTER:return "ELM327";
    case MEMORY_OFF:memory[0]++;return denyMemory?"?":"OK";
    case AUTO_PROTOCOL:check(memory[0]>tp[0]);tp[0]++;return "OK";
    case SUPPORTED:return mask;
    case DESCRIBE_PROTOCOL:cancel[0]=cancelAfterDp;return dp;
    case PROTOCOL_NUMBER:check(!cancel[0]);return dpn;
    case SUPPORTED_21_40:case SUPPORTED_41_60:case RPM:case SPEED:case COOLANT:case LOAD:case MODULE_VOLTAGE:measured[0]++;throw new AssertionError("unconfirmed protocol read");
    default:return "OK";
   }}
  },()->cancel[0],()->0,ms->{throw new AssertionError("poll");},new ObdLive.Observer(){
   public void started(String p,Set<ObdTelemetry.Channel>s){started[0]++;}
   public void sample(ObdTelemetry.Channel c,ObdTelemetry t){samples[0]++;}
  });
  check(o.kind==(denyMemory?ObdPilot.Kind.CONNECTION:cancelAfterDp?ObdPilot.Kind.CANCELLED:mask.equals("41 00 00 00 00 00")?ObdPilot.Kind.UNSUPPORTED:ObdPilot.Kind.PARSE));
  check(closed[0]==1&&started[0]==0&&samples[0]==0&&measured[0]==0&&tp[0]==(denyMemory?0:1));
 }
 public static void main(String[] a){
  final long[] now={0};final int[] active={0},round={0};final boolean[] stop={false};final Set<ObdTelemetry.Channel> actual=EnumSet.noneOf(ObdTelemetry.Channel.class);
  ObdLive live=new ObdLive();ObdLive.Outcome o=live.run(()->new ObdScan.Link(){
   public void connect(){check(active[0]++==0);}
   public void close(){active[0]--;}
   public String read(ElmWire.Cmd c){now[0]+=10;switch(c){
    case RESET_ADAPTER:return "ELM327";
    case SUPPORTED:return "41 00 18 18 00 01"; // PID 04,05,12,13 and 20
    case SUPPORTED_21_40:return "41 20 00 00 00 01";
    case SUPPORTED_41_60:return "41 40 40 00 00 00";
    case DESCRIBE_PROTOCOL:return "AUTO, ISO 15765-4 (CAN 11/500)";case PROTOCOL_NUMBER:return "A6";
    case RPM:return "41 0C 1F 40";case SPEED:return round[0]==0?"41 0D 00":"NO DATA";
    case COOLANT:return "41 05 7B";case LOAD:return "41 04 80";case MODULE_VOLTAGE:return "41 42 30 D4";default:return "OK";
   }}
  },()->stop[0],()->now[0],ms->{now[0]+=ms;if(++round[0]>=2)stop[0]=true;},new ObdLive.Observer(){
   public void started(String p,Set<ObdTelemetry.Channel>s){actual.addAll(s);}
   public void sample(ObdTelemetry.Channel c,ObdTelemetry t){}
  });
  check(o.kind==ObdPilot.Kind.CANCELLED&&active[0]==0&&actual.size()==5);
  check(live.telemetry.count(ObdTelemetry.Channel.SPEED)==2);
  check(live.telemetry.snapshot(ObdTelemetry.Channel.SPEED).get(0).value==0d);
  check(live.telemetry.snapshot(ObdTelemetry.Channel.SPEED).get(1).value==null);
  check(live.telemetry.snapshot(ObdTelemetry.Channel.RPM).get(0).value==2000d);
  check(live.telemetry.snapshot(ObdTelemetry.Channel.VOLTAGE).get(0).value==12.5d);
  final long[] emptyNow={0};final int[] closed={0};
  ObdLive empty=new ObdLive();ObdLive.Outcome e=empty.run(()->new ObdScan.Link(){
   public void connect(){}
   public void close(){closed[0]++;}
   public String read(ElmWire.Cmd c){emptyNow[0]+=10;switch(c){
    case RESET_ADAPTER:return "ELM327";case SUPPORTED:return "41 00 00 08 00 00"; // speed only
    case DESCRIBE_PROTOCOL:return "AUTO, ISO 15765-4 (CAN 11/500)";case PROTOCOL_NUMBER:return "A6";
    case SPEED:return "NO DATA";default:return "OK";
   }}
  },()->false,()->emptyNow[0],ms->emptyNow[0]+=ms,new ObdLive.Observer(){
   public void started(String p,Set<ObdTelemetry.Channel>s){check(s.size()==1);}
   public void sample(ObdTelemetry.Channel c,ObdTelemetry t){}
  });
  check(e.kind==ObdPilot.Kind.NO_DATA&&closed[0]==1);
  check(empty.telemetry.count(ObdTelemetry.Channel.SPEED)>0);
  for(ObdTelemetry.Sample s:empty.telemetry.snapshot(ObdTelemetry.Channel.SPEED))check(s.value==null);
  rejectedProtocol("NOT CAN","A6","41 00 18 18 00 01",false,false);
  rejectedProtocol("AUTO, ISO 15765-4 (CAN 11/500)","A7","41 00 18 18 00 01",false,false);
  rejectedProtocol("AUTO, ISO 15765-4 (CAN 11/500)","6","41 00 18 18 00 01",false,false);
  rejectedProtocol("UNKNOWN","A6","41 00 18 18 00 01",false,false);
  rejectedProtocol("AUTO, ISO 15765-4 (CAN 11/500)","A6","41 00 00 00 00 00",false,false);
  rejectedProtocol("AUTO, ISO 15765-4 (CAN 11/500)","A6","41 00 18 18 00 01",true,false);
  rejectedProtocol("AUTO, ISO 15765-4 (CAN 11/500)","A6","41 00 18 18 00 01",false,true);
  System.out.println("ObdLiveTest PASS");
 }
}
