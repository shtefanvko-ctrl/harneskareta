package org.microcore.genesis.lab;
import com.github.pires.obd.commands.ObdCommand;
import com.github.pires.obd.commands.SpeedCommand;
import com.github.pires.obd.commands.engine.RPMCommand;
import com.github.pires.obd.commands.engine.LoadCommand;
import com.github.pires.obd.commands.control.ModuleVoltageCommand;
import com.github.pires.obd.commands.temperature.EngineCoolantTemperatureCommand;
import com.github.pires.obd.commands.control.TroubleCodesCommand;
import com.github.pires.obd.commands.control.PendingTroubleCodesCommand;
import com.github.pires.obd.commands.control.PermanentTroubleCodesCommand;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
/** Strict framing before either parser. One ECU response only in first read-only pilot. */
final class ObdDecode {
 static final class Decoded {
  final ObdPilot.Kind kind;final String value,parser;
  Decoded(ObdPilot.Kind k,String v,String p){kind=k;value=v;parser=p;}
 }
 static int[] frame(String raw,int mode,int pid,int bytes){
  if(raw==null||raw.length()>ElmWire.MAX_RESPONSE)throw new IllegalArgumentException("frame size");
  String found=null;
  for(String line:raw.split("[\r\n]+")){
   String s=line.trim().toUpperCase(Locale.ROOT);
   if(s.isEmpty()||s.equals("SEARCHING...")||s.equals("BUS INIT: OK"))continue;
   if(!s.matches("[0-9A-F ]+"))throw new IllegalArgumentException("unrecognized data");
   if(found!=null)throw new IllegalArgumentException("multiple ECU or segmented responses");
   found=s.replace(" ","");
  }
  if(found==null||found.length()%2!=0||found.length()<2||found.length()>64)throw new IllegalArgumentException("missing/invalid frame");
  int[] result=new int[found.length()/2];for(int i=0;i<result.length;i++)result[i]=Integer.parseInt(found.substring(i*2,i*2+2),16);
  if(result[0]!=mode||pid>=0&&(result.length<2||result[1]!=pid)||bytes>=0&&result.length!=bytes)throw new IllegalArgumentException("unexpected mode/PID/length");
  return result;
 }
 static boolean supports(int[] f,int pid){if(f.length!=6||f[0]!=0x41||f[1]%32!=0||pid<=f[1]||pid>f[1]+32)throw new IllegalArgumentException("PID mask");int offset=pid-f[1]-1;return (f[2+offset/8]&(1<<(7-offset%8)))!=0;}
 static List<String> words(int[] f,boolean can){
  int start=1;int end=f.length;
  if(can){if(f.length<2)throw new IllegalArgumentException("CAN count");int n=f[1];start=2;end=start+2*n;if(end>f.length)throw new IllegalArgumentException("truncated DTC");for(int i=end;i<f.length;i++)if(f[i]!=0)throw new IllegalArgumentException("unexpected trailing data");}
  if((end-start)%2!=0)throw new IllegalArgumentException("partial DTC");
  List<String> out=new ArrayList<>();for(int i=start;i<end;i+=2){int code=f[i]*256+f[i+1];if(code!=0)out.add(String.format(Locale.ROOT,"%04X",code));}
  return out;
 }
 static String spaced(int[] f){StringBuilder s=new StringBuilder();for(int b:f){if(s.length()>0)s.append(' ');s.append(String.format(Locale.ROOT,"%02X",b));}return s.toString();}
 private static String pires(ObdCommand c,int[] f)throws Exception{
  c.run(new ByteArrayInputStream((spaced(f)+"\r>").getBytes(StandardCharsets.US_ASCII)),new ByteArrayOutputStream());
  return c.getCalculatedResult().trim();
 }
 static Decoded pid(ElmWire.Cmd cmd,String raw,boolean forceReserve){
  ObdPilot.Kind k=ElmWire.classify(raw);if(k!=ObdPilot.Kind.OK)return new Decoded(k,"","");
  try{
   int code=cmd==ElmWire.Cmd.RPM?12:cmd==ElmWire.Cmd.SPEED?13:cmd==ElmWire.Cmd.COOLANT?5:cmd==ElmWire.Cmd.LOAD?4:cmd==ElmWire.Cmd.MODULE_VOLTAGE?0x42:-1;if(code<0)throw new IllegalArgumentException("PID");
   int[] f=frame(raw,0x41,code,code==12||code==0x42?4:3);
   double reference=code==12?TomiwaReadDecoder.rpm(f[2],f[3]):code==13?TomiwaReadDecoder.speed(f[2]):code==5?TomiwaReadDecoder.coolant(f[2]):code==4?100.0*f[2]/255.0:(256.0*f[2]+f[3])/1000.0;
   if(!forceReserve)try{ObdCommand c=code==12?new RPMCommand():code==13?new SpeedCommand():code==5?new EngineCoolantTemperatureCommand():code==4?new LoadCommand():new ModuleVoltageCommand();double got=Double.parseDouble(pires(c,f));if(Math.abs(got-reference)<=(code==12?0.26:code==4||code==0x42?0.051:0.001))return new Decoded(ObdPilot.Kind.OK,format(reference),"pires");}catch(Exception ignored){}
   return new Decoded(ObdPilot.Kind.OK,format(reference),code==4||code==0x42?"SAE PID formula":"Tomiwa (adapted)");
  }catch(Exception e){return new Decoded(ObdPilot.Kind.PARSE,"","");}
 }
 static Decoded dtcs(ElmWire.Cmd cmd,String raw,boolean can,boolean forceReserve){
  ObdPilot.Kind k=ElmWire.classify(raw);if(k!=ObdPilot.Kind.OK)return new Decoded(k,"","");
  try{
   int mode=cmd==ElmWire.Cmd.CURRENT?0x43:cmd==ElmWire.Cmd.PENDING?0x47:cmd==ElmWire.Cmd.PERMANENT?0x4A:-1;if(mode<0)throw new IllegalArgumentException("mode");
   int[] f=frame(raw,mode,-1,-1);
   List<String> expect=new ArrayList<>();for(String w:words(f,can))expect.add(TomiwaReadDecoder.dtc(w));
   String value=String.join(", ",expect);
   if(!forceReserve)try{
    ObdCommand c=mode==0x43?new TroubleCodesCommand():mode==0x47?new PendingTroubleCodesCommand():new PermanentTroubleCodesCommand();
    String got=pires(c,f).replaceAll("\\s+",", ");
    if(got.equals(value))return new Decoded(ObdPilot.Kind.OK,value,"pires");
   }catch(Exception ignored){}
   return new Decoded(ObdPilot.Kind.OK,value,"Tomiwa (adapted)");
  }catch(Exception e){return new Decoded(ObdPilot.Kind.PARSE,"","");}
 }
 static String format(double d){return d==Math.rint(d)?Long.toString((long)d):String.format(Locale.ROOT,"%.2f",d);}
}
