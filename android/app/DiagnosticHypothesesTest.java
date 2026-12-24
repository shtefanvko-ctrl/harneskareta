package org.microcore.genesis.lab;
import java.util.*;
public final class DiagnosticHypothesesTest{
 static void check(boolean b){if(!b)throw new AssertionError();}
 public static void main(String[] args){
  List<DiagnosticHypotheses.Idea> h=DiagnosticHypotheses.assess(DiagnosticLocalization.interpret(Arrays.asList("P0011","P0175","P0302")));
  check(h.size()==6);
  check(h.get(5).level==DiagnosticHypotheses.Level.INSUFFICIENT);
  check(h.get(5).basis.contains("без подтверждённой конфигурации"));
  check(DiagnosticHypotheses.assess(DiagnosticLocalization.interpret(Arrays.asList("P1302"))).isEmpty());
  for(DiagnosticHypotheses.Idea i:h)check(i.sourceCode!=null&&!i.sourceCode.isEmpty()&&!i.needed.isEmpty());
  check(DiagnosticHypotheses.notice().contains("не диагноз"));
  System.out.println("DiagnosticHypothesesTest PASS");
 }
}
