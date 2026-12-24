package org.microcore.genesis.lab;
final class DtcReferenceQueryTest{
 static void c(boolean x){if(!x)throw new AssertionError();}
 public static void main(String[]a){c(DtcReferenceQuery.exact(" p0133 "));c(!DtcReferenceQuery.exact("P4133"));c(!DtcReferenceQuery.exact("P123"));c(DtcReferenceQuery.pattern(" a_% ").equals("%A\\_\\%%"));c(DtcReferenceQuery.offset(2)==80);c(DtcReferenceQuery.offset(-1)==0);System.out.println("DtcReferenceQueryTest PASS");}
}
