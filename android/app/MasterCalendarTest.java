package org.microcore.genesis.lab;
import java.time.*;
final class MasterCalendarTest {
 static void check(boolean b){if(!b)throw new AssertionError();}
 public static void main(String[] args){
  LocalDate anchor=LocalDate.of(2026,12,29);
  int checks=0;
  for(LocalDate d=MasterCalendar.MIN;!d.isAfter(MasterCalendar.MAX);d=d.plusDays(1)){
   int off=MasterCalendar.offset(anchor,d);check(MasterCalendar.validOffset(off)&&MasterCalendar.date(anchor,off).equals(d));checks++;
   if(d.getDayOfMonth()==1){
    LocalDate[] slots=MasterCalendar.grid(d);check(slots.length==42);boolean found=false;
    for(int i=0;i<42;i++)if(slots[i]!=null){check(slots[i].getDayOfWeek().getValue()==i%7+1);if(slots[i].equals(d))found=true;}
    check(found);checks++;
   }
  }
  check(MasterCalendar.moveMonth(LocalDate.of(2028,1,31),1).equals(LocalDate.of(2028,2,29)));
  check(MasterCalendar.moveMonth(LocalDate.of(2027,1,31),1).equals(LocalDate.of(2027,2,28)));
  check(MasterCalendar.moveMonth(MasterCalendar.MIN,-1).equals(MasterCalendar.MIN));check(MasterCalendar.moveMonth(MasterCalendar.MAX,1).equals(MasterCalendar.MAX));
  check(MasterCalendar.anchor("bad",anchor).equals(anchor)&&MasterCalendar.anchor("2026-12-20",anchor).equals(LocalDate.of(2026,12,20)));
  check(MasterDemoSchedule.entriesForOffset(-2).isEmpty()&&MasterDemoSchedule.entriesForOffset(3).isEmpty()&&MasterDemoSchedule.entriesForOffset(900).isEmpty());
  check(MasterDemoSchedule.entriesForOffset(-1).get(0).state.equals("Завершён"));
  for(int n=-10;n<=10;n++){check(MasterDemoSchedule.peakForOffset(n,true)<=6&&MasterDemoSchedule.peakForOffset(n,false)<=2);checks++;}
  System.out.println("MasterCalendarTest PASS "+checks+" dates/months and demo scoping");
 }
}
