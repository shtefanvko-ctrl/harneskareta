package org.microcore.genesis.lab;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

/** Restricted ELM commands: adapter setup and standard read-only OBD-II. */
final class ElmWire {
 enum Cmd {
  RESET_ADAPTER("ATZ"), NO_ECHO("ATE0"), NO_LINEFEEDS("ATL0"), SPACES("ATS1"), NO_HEADERS("ATH0"),
  MEMORY_OFF("ATM0"), AUTO_PROTOCOL("ATTP0"), DESCRIBE_PROTOCOL("ATDP"), PROTOCOL_NUMBER("ATDPN"), SUPPORTED("0100"), SUPPORTED_21_40("0120"), SUPPORTED_41_60("0140"),
  CURRENT("03"), PENDING("07"), PERMANENT("0A"), RPM("010C"), SPEED("010D"), COOLANT("0105"), LOAD("0104"), MODULE_VOLTAGE("0142");
  private final String text;
  Cmd(String text){this.text=text;}
 }
 static final int MAX_RESPONSE=16384;
 static String exchange(InputStream in,OutputStream out,Cmd cmd)throws IOException{
  out.write((cmd.text+"\r").getBytes(StandardCharsets.US_ASCII));out.flush();
  ByteArrayOutputStream response=new ByteArrayOutputStream();
  for(int i=0;i<MAX_RESPONSE;i++){
   int b=in.read();
   if(b==-1)throw new EOFException("Adapter closed");
   if(b=='>')return new String(response.toByteArray(),StandardCharsets.US_ASCII).trim();
   if(b!='\r'&&b!='\n'&&(b<0x20||b>0x7e))throw new IOException("Non-ASCII ELM response");
   response.write(b);
  }
  throw new IOException("ELM response too long");
 }
 static ObdPilot.Kind classify(String reply){
  if(reply==null||reply.trim().isEmpty())return ObdPilot.Kind.PARSE;
  String n=reply.trim().toUpperCase(Locale.ROOT);
  // A protocol error or ECU silence is not a vehicle fault or a valid zero.
  if(n.contains("NO DATA"))return ObdPilot.Kind.NO_DATA;
  if(n.equals("?"))return ObdPilot.Kind.UNSUPPORTED;
  if(n.contains("UNABLE TO CONNECT")||n.contains("BUS INIT ERROR")||n.contains("BUS ERROR")||n.contains("CAN ERROR")||n.contains("STOPPED"))return ObdPilot.Kind.CONNECTION;
  if(n.contains("BUFFER FULL")||n.contains("DATA ERROR"))return ObdPilot.Kind.PARSE;
  return ObdPilot.Kind.OK;
 }
 // DP is human-readable and DPN is numeric. Require both to agree exactly.
 // Only the nine standard OBD-II protocol families are supported by these decoders.
 static int confirmedProtocol(String description,String number){
  if(description==null||number==null||description.length()>100||number.length()>8)return 0;
  String dp=description.trim().toUpperCase(Locale.ROOT),dpn=number.trim().toUpperCase(Locale.ROOT);
  if(!dpn.matches("A?[1-9]"))return 0;
  boolean automatic=dp.startsWith("AUTO, ");
  if(automatic)dp=dp.substring(6);
  if(automatic!=(dpn.length()==2))return 0;
  int n=dpn.charAt(dpn.length()-1)-'0';
  String[] names={"","SAE J1850 PWM","SAE J1850 VPW","ISO 9141-2","ISO 14230-4 (KWP 5BAUD)","ISO 14230-4 (KWP FAST)","ISO 15765-4 (CAN 11/500)","ISO 15765-4 (CAN 29/500)","ISO 15765-4 (CAN 11/250)","ISO 15765-4 (CAN 29/250)"};
  return dp.equals(names[n])?n:0;
 }
 static boolean setupOk(Cmd cmd,String reply){
  if(reply==null)return false;
  String value=reply.trim();
  if(value.equalsIgnoreCase("OK"))return true;
  String[] lines=value.split("[\\r\\n]+");
  return lines.length==2&&lines[0].trim().replace(" ","").equalsIgnoreCase(cmd.text)&&lines[1].trim().equalsIgnoreCase("OK");
 }
}
