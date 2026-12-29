package org.microcore.genesis.lab;
final class HermesIntakeTextTest {
 public static void main(String[] a){
  if(!HermesIntakeText.clean("  троит\nна холодную\u0000  ").equals("троит\nна холодную")||!HermesIntakeText.clean(null).isEmpty())throw new AssertionError("filter");
  StringBuilder b=new StringBuilder();for(int i=0;i<1500;i++)b.append("ж");if(HermesIntakeText.clean(b.toString()).length()!=1000)throw new AssertionError("bound");
  b.setLength(999);b.appendCodePoint(0x1f698);if(HermesIntakeText.clean(b.toString()).length()!=999)throw new AssertionError("unicode boundary");
  System.out.println("Hermes intake text: local, control-free, bounded, Unicode PASS");
 }
}
