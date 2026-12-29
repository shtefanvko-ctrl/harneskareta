package org.microcore.genesis.lab;
import java.io.*;import java.nio.charset.StandardCharsets;
final class ElmWireTest {
 static void check(boolean yes){if(!yes)throw new AssertionError();}
 static void exchange(ElmWire.Cmd c,String answer,String expectedCommand,String expectedReply)throws Exception{
  ByteArrayOutputStream out=new ByteArrayOutputStream();String r=ElmWire.exchange(new ByteArrayInputStream(answer.getBytes(StandardCharsets.US_ASCII)),out,c);
  check(r.equals(expectedReply)&&out.toString("US-ASCII").equals(expectedCommand+"\r"));
 }
 public static void main(String[] args)throws Exception{
  exchange(ElmWire.Cmd.MEMORY_OFF," OK\r>","ATM0","OK");
  exchange(ElmWire.Cmd.AUTO_PROTOCOL," OK\r>","ATTP0","OK");
  exchange(ElmWire.Cmd.PROTOCOL_NUMBER,"A6\r>","ATDPN","A6");
  exchange(ElmWire.Cmd.SUPPORTED,"SEARCHING...\r41 00 BE 3E B8 13\r>","0100","SEARCHING...\r41 00 BE 3E B8 13");
  exchange(ElmWire.Cmd.CURRENT,"43 02 01 33 03 00\r>","03","43 02 01 33 03 00");
  check(ElmWire.classify("NO DATA")==ObdPilot.Kind.NO_DATA);
  check(ElmWire.classify("UNABLE TO CONNECT")==ObdPilot.Kind.CONNECTION);
  check(ElmWire.classify("?")==ObdPilot.Kind.UNSUPPORTED);
  check(ElmWire.classify("STOPPED")==ObdPilot.Kind.CONNECTION);
  try{ElmWire.exchange(new ByteArrayInputStream("41 0D 64".getBytes()),new ByteArrayOutputStream(),ElmWire.Cmd.SPEED);throw new AssertionError();}catch(EOFException expected){}
  byte[] tooLong=new byte[ElmWire.MAX_RESPONSE+1];java.util.Arrays.fill(tooLong,(byte)'A');
  try{ElmWire.exchange(new ByteArrayInputStream(tooLong),new ByteArrayOutputStream(),ElmWire.Cmd.SPEED);throw new AssertionError();}catch(IOException expected){}
  for(ElmWire.Cmd c:ElmWire.Cmd.values())check(!c.name().contains("CLEAR")&&!c.name().contains("WRITE"));
  String[] names={"SAE J1850 PWM","SAE J1850 VPW","ISO 9141-2","ISO 14230-4 (KWP 5BAUD)","ISO 14230-4 (KWP FAST)","ISO 15765-4 (CAN 11/500)","ISO 15765-4 (CAN 29/500)","ISO 15765-4 (CAN 11/250)","ISO 15765-4 (CAN 29/250)"};
  for(int i=0;i<9;i++)for(int j=0;j<9;j++)for(boolean auto:new boolean[]{false,true})for(boolean autoNum:new boolean[]{false,true}){
   String p=(auto?"AUTO, ":"")+names[i],n=(autoNum?"A":"")+(j+1);
   check(ElmWire.confirmedProtocol(p,n)==(i==j&&auto==autoNum?i+1:0));
  }
  for(String bad:new String[]{"NOT CAN","CAN","ISO 15765-4 (CAN 11/500) NOT","AUTO, ISO 15765-4 (CAN 11/500)\nBAD","UNKNOWN","SAE J1939 (CAN 29/250)","USER1 CAN","OK","NO DATA","A6",""})check(ElmWire.confirmedProtocol(bad,"A6")==0);
  for(String bad:new String[]{"A0","0","AA","AB","AC","A66","A6\rA6","OK","?"})check(ElmWire.confirmedProtocol("AUTO, ISO 15765-4 (CAN 11/500)",bad)==0);
  System.out.println("ElmWireTest PASS: 324 cross-product + contradictory descriptions/numbers");
 }
}
