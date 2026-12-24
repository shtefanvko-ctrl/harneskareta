package org.microcore.genesis.lab;
final class ObdDecodeTest{
 static void check(boolean yes){if(!yes)throw new AssertionError();}
 public static void main(String[] args){
  int[] f=ObdDecode.frame("SEARCHING...\r41 00 BE 3E B8 13",0x41,0,6);
  check(ObdDecode.supports(f,12)&&ObdDecode.supports(f,13));
  for(boolean reserve:new boolean[]{false,true}){
   ObdDecode.Decoded d=ObdDecode.dtcs(ElmWire.Cmd.CURRENT,"43 02 01 33 03 00",true,reserve);
   check(d.kind==ObdPilot.Kind.OK&&d.value.equals("P0133, P0300"));
   d=ObdDecode.dtcs(ElmWire.Cmd.CURRENT,"43 01 33 03 00 00 00",false,reserve);
   check(d.kind==ObdPilot.Kind.OK&&d.value.equals("P0133, P0300"));
   d=ObdDecode.dtcs(ElmWire.Cmd.CURRENT,"43 00",true,reserve);check(d.kind==ObdPilot.Kind.OK&&d.value.isEmpty());
   check(ObdDecode.pid(ElmWire.Cmd.SPEED,"41 0D 64",reserve).value.equals("100"));
   check(ObdDecode.pid(ElmWire.Cmd.RPM,"41 0C 1F 40",reserve).value.equals("2000"));
   check(ObdDecode.pid(ElmWire.Cmd.COOLANT,"41 05 7B",reserve).value.equals("83"));
   check(ObdDecode.pid(ElmWire.Cmd.SPEED,"NO DATA",reserve).kind==ObdPilot.Kind.NO_DATA);
   check(ObdDecode.dtcs(ElmWire.Cmd.CURRENT,"43 02 01 33",true,reserve).kind==ObdPilot.Kind.PARSE);
   check(ObdDecode.pid(ElmWire.Cmd.SPEED,"41 0D 64\r41 0D 65",reserve).kind==ObdPilot.Kind.PARSE);
  }
  System.out.println("ObdDecodeTest PASS");
 }
}
