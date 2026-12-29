package org.microcore.genesis.lab;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
/** Explicit synthetic read-only examples. Never grants a role, capability or order. */
final class MasterDemoSchedule {
 static final int DAYS=3, LIMIT=2;
 static final class Example {
  final String id,work,state;final int start,end,points;
  Example(String id,String work,String state,int start,int end,int points){this.id=id;this.work=work;this.state=state;this.start=start;this.end=end;this.points=points;}
 }
 static int day(int value){return value>=0&&value<DAYS?value:0;}
 static List<Example> entries(int value){
  ArrayList<Example> rows=new ArrayList<>();
  switch(day(value)){
   case 0:
    rows.add(new Example("DEMO-01","Диагностика двигателя","В работе",9*60,11*60,2));
    rows.add(new Example("DEMO-02","Ходовая часть","Подтверждён",9*60+30,12*60,3));
    rows.add(new Example("DEMO-03","Проверка освещения","Ожидает визита",13*60,14*60,1));break;
   case 1:
    rows.add(new Example("DEMO-04","Проверка тормозов","Подтверждён",10*60,12*60,3));
    rows.add(new Example("DEMO-05","Диагностика электрики","Подтверждён",11*60,13*60,3));break;
   case 2:rows.add(new Example("DEMO-06","Плановое ТО","Ожидает визита",9*60,10*60,1));break;
  }
  return Collections.unmodifiableList(rows);
 }
 static List<Example> entriesForOffset(int offset){
  if(offset==-1)return Collections.singletonList(new Example("DEMO-00","Проверка аккумулятора","Завершён",10*60,11*60,1));
  return offset>=0&&offset<DAYS?entries(offset):Collections.emptyList();
 }
 static int peakForOffset(int offset,boolean points){return peakEntries(entriesForOffset(offset),points);}
 static int peak(int day,boolean points){return peakEntries(entries(day),points);}
 private static int peakEntries(List<Example> e,boolean points){
  int max=0;for(Example at:e){int n=0;for(Example r:e)if(r.start<=at.start&&at.start<r.end)n+=points?r.points:1;max=Math.max(max,n);}return max;
 }
 static String time(int minute){return String.format(java.util.Locale.ROOT,"%02d:%02d",minute/60,minute%60);}
 private MasterDemoSchedule(){}
}
