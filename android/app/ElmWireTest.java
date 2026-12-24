package org.microcore.genesis.lab;
import java.io.*;import java.nio.charset.StandardCharsets;
final class ElmWireTest {
 static void check(boolean yes){if(!yes)throw new AssertionError();}
 static void exchange(ElmWire.Cmd c,String answer,String expectedCommand,String expectedReply)throws Exception{
  ByteArrayOutputStream out=new ByteArrayOutputStream();String r=ElmWire.exchange(new ByteArrayInputStream(answer.getBytes(StandardCharsets.US_ASCII)),out,c);
  check(r.equals(expectedReply)&&out.toString("US-ASCII").equals(expectedCommand+"\r"));
 }
 public static void main(String[] args)throws Exception{
  exchange(ElmWire.Cmd.AUTO_PROTOCOL," OK\r>","ATSP0","OK");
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
  System.out.println("ElmWireTest PASS");
 }
}
