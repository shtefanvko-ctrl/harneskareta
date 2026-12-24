package org.microcore.genesis.lab;
import java.util.*;
public final class DiagnosticLocalizationTest {
 static void check(boolean b){if(!b)throw new AssertionError();}
 public static void main(String[] args){
  List<DiagnosticLocalization.Evidence> a=DiagnosticLocalization.interpret(Arrays.asList("P0011","P0175","P0302","p0302","P1302","no data",null));
  check(a.size()==4);
  check(DiagnosticLocalization.forBank(a,1).size()==1);
  check(DiagnosticLocalization.forBank(a,2).size()==1);
  check(DiagnosticLocalization.forCylinder(a,2).size()==1);
  check(DiagnosticLocalization.forCylinder(a,2).get(0).bank==0); // no guessed VQ35DE mapping
  check(a.get(3).system==DiagnosticLocalization.System.UNKNOWN);
  check(DiagnosticLocalization.interpret(Arrays.asList("P0300","P0312")).get(1).cylinder==12);
  check(DiagnosticLocalization.interpret(Arrays.asList("P0300")).get(0).cylinder==0);
  check(DiagnosticLocalization.geometryNotice().contains("Условная схема"));
  check(DiagnosticLocalization.interpret(null).isEmpty());
  System.out.println("DiagnosticLocalizationTest PASS");
 }
}
