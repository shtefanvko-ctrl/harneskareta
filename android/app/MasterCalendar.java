package org.microcore.genesis.lab;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
/** Real dates for the visual workspace, not a booking or grant. */
final class MasterCalendar {
 static final LocalDate MIN=LocalDate.of(2000,1,1),MAX=LocalDate.of(2100,12,31);
 static final int MAX_OFFSET=(int)ChronoUnit.DAYS.between(MIN,MAX);
 private static final Locale RU=new Locale("ru","RU");
 private static final DateTimeFormatter DATE=DateTimeFormatter.ofPattern("d MMMM yyyy",RU),MONTH=DateTimeFormatter.ofPattern("LLLL yyyy",RU);
 static LocalDate clean(LocalDate value){return value==null?MIN:value.isBefore(MIN)?MIN:value.isAfter(MAX)?MAX:value;}
 static LocalDate anchor(String stored,LocalDate today){
  try{LocalDate parsed=LocalDate.parse(stored);if(parsed.equals(clean(parsed)))return parsed;}catch(RuntimeException invalid){}
  return clean(today);
 }
 static boolean validOffset(int offset){return offset>=-MAX_OFFSET&&offset<=MAX_OFFSET;}
 static int offset(LocalDate anchor,LocalDate day){return (int)ChronoUnit.DAYS.between(clean(anchor),clean(day));}
 static LocalDate date(LocalDate anchor,int offset){return clean(clean(anchor).plusDays(validOffset(offset)?offset:0));}
 static LocalDate moveMonth(LocalDate selected,int delta){return clean(clean(selected).plusMonths(Math.max(-1,Math.min(1,delta))));}
 static LocalDate[] grid(LocalDate selected){
  LocalDate first=YearMonth.from(clean(selected)).atDay(1);
  LocalDate start=first.minusDays(first.getDayOfWeek().getValue()-1);
  LocalDate[] slots=new LocalDate[42];for(int i=0;i<slots.length;i++){LocalDate date=start.plusDays(i);if(date.equals(clean(date)))slots[i]=date;}
  return slots;
 }
 static String title(LocalDate date){return DATE.format(clean(date));}
 static String month(LocalDate date){return MONTH.format(clean(date));}
 private MasterCalendar(){}
}
