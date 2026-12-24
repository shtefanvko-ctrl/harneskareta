package org.microcore.genesis.lab;
import java.util.*;

/** Evidence-aware suggestions, not a calibrated probability model or replacement instruction.
 * Source: OBDex CC0 English descriptions shipped with DTC reference, P0011/P0175/P0302.
 */
final class DiagnosticHypotheses {
 enum Level { POSSIBLE, INSUFFICIENT }
 static final class Idea {
  final String scope,title,basis,needed,sourceCode;final Level level;
  Idea(String scope,String title,String basis,String needed,String sourceCode,Level level){
   this.scope=scope;this.title=title;this.basis=basis;this.needed=needed;this.sourceCode=sourceCode;this.level=level;
  }
 }
 static List<Idea> assess(List<DiagnosticLocalization.Evidence> items){
  if(items==null||items.isEmpty())return Collections.emptyList();
  ArrayList<Idea> out=new ArrayList<>();
  for(DiagnosticLocalization.Evidence e:items){
   if("P0011".equals(e.code)){
    out.add(new Idea("Bank 1","Управление фазами распредвала","Код указывает на несоответствие фактической и заданной фазы.","Нужны измерения заданного/фактического положения и проверка состояния управляющего узла специалистом.",e.code,Level.POSSIBLE));
   }else if("P0175".equals(e.code)){
    out.add(new Idea("Bank 2","Подача топлива / коррекция смеси","Система зарегистрировала богатую смесь второй группы цилиндров. Утечка форсунки — одна из возможных причин.","Нужны стоп-кадр, коррекции по обоим банкам и результаты профессиональной проверки топливной системы.",e.code,Level.POSSIBLE));
   }else if("P0302".equals(e.code)){
    String scope="Цилиндр 2";
    out.add(new Idea(scope,"Система зажигания","Код локализует пропуски, но не конкретную деталь.","Нужна проверка фактической работы зажигания специалистом.",e.code,Level.POSSIBLE));
    out.add(new Idea(scope,"Подача топлива","Недостаточная или неправильная подача может вызвать пропуски.","Нужны подтверждающие измерения топливной системы.",e.code,Level.POSSIBLE));
    out.add(new Idea(scope,"Механическое состояние цилиндра","Пропуски возможны и при недостаточной компрессии.","Нужен результат проверки компрессии специалистом.",e.code,Level.POSSIBLE));
   }
  }
  boolean b2=false,c2=false;for(DiagnosticLocalization.Evidence e:items){b2|="P0175".equals(e.code);c2|="P0302".equals(e.code);}
  if(b2&&c2)out.add(new Idea("Связь двух ошибок","Общая причина не установлена","Нельзя из номера цилиндра вывести принадлежность к Bank 2 без подтверждённой конфигурации.","Подтвердить схему двигателя, сопоставить условия возникновения и данные диагностики.","P0175, P0302",Level.INSUFFICIENT));
  return Collections.unmodifiableList(out);
 }
 static String notice(){return "Это направления проверки, не вероятности и не диагноз. Данных только по кодам недостаточно, чтобы рекомендовать замену деталей.";}
}
