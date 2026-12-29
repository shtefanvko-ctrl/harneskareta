package org.microcore.genesis.lab;
import android.content.Context;
import android.content.SharedPreferences;
import java.time.LocalDate;
import java.util.Map;
import java.util.Objects;

/** Immutable base date of local demo order offsets. Never derives existing history from today. */
final class DemoCalendarAnchorStore {
 static final String PREFS="preview_calendar_anchor_v1",KEY="anchor";
 private static final Gate process=new Gate();
 static final class Gate {
  private boolean uncertain;
  private String confirmed;
  private String from(Map<String,?> values){
   Object raw=values.get(KEY);
   return raw instanceof String&&DemoSessionArchive.anchorValid((String)raw)?(String)raw:null;
  }
  String read(SharedPreferences p){synchronized(DemoSessionStore.LOCK){
   if(uncertain)return null;
   try{
    String stored=from(p.getAll());
    if(confirmed!=null&&!confirmed.equals(stored)){uncertain=true;return null;}
    if(stored!=null)confirmed=stored;
    return stored;
   }catch(RuntimeException unavailable){return null;}
  }}
  String initialize(SharedPreferences p,SharedPreferences session,LocalDate today,boolean restoredAnchorPresent){synchronized(DemoSessionStore.LOCK){
   if(uncertain)return null;
   try{
    Map<String,?> map=p.getAll();String existing=from(map);
    if(confirmed!=null&&!confirmed.equals(existing)){uncertain=true;return null;}
    if(existing!=null){confirmed=existing;return existing;}
    if(map.containsKey(KEY)||!map.isEmpty()||restoredAnchorPresent||!session.getAll().isEmpty()||today==null||!today.equals(MasterCalendar.clean(today)))return null;
    String next=today.toString();
    try{
     if(p.edit().putString(KEY,next).commit()){confirmed=next;return next;}
    }catch(RuntimeException failure){}
    uncertain=true;return null;
   }catch(RuntimeException unavailable){return null;}
  }}
 }
 private static SharedPreferences prefs(Context c,String name){return c.getApplicationContext().getSharedPreferences(name,Context.MODE_PRIVATE);}
 static String read(Context c){try{return process.read(prefs(c,PREFS));}catch(RuntimeException failure){return null;}}
 static String initialize(Context c,LocalDate today,boolean restoredAnchorPresent){try{return process.initialize(prefs(c,PREFS),prefs(c,DemoSessionStore.PREFS),today,restoredAnchorPresent);}catch(RuntimeException failure){return null;}}
 static boolean bundleMatches(String confirmed,String saved){return DemoSessionArchive.anchorValid(confirmed)&&Objects.equals(confirmed,saved);}
}
