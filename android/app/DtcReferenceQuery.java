package org.microcore.genesis.lab;
import java.util.Locale;
final class DtcReferenceQuery {
 static final int PAGE=40;
 static String normalize(String s){if(s==null)return "";s=s.trim().toUpperCase(Locale.ROOT);return s.length()>60?s.substring(0,60):s;}
 static boolean exact(String s){return normalize(s).matches("[PBCU][0-3][0-9A-F]{3}");}
 static String escape(String s){return normalize(s).replace("\\","\\\\").replace("%","\\%").replace("_","\\_");}
 static String pattern(String s){return "%"+escape(s)+"%";}
 static int offset(int page){return Math.max(0,Math.min(100000,page))*PAGE;}
 static String category(String s){switch(s==null?"":s){case "powertrain":return "Двигатель и трансмиссия";case "network":return "Сеть";case "chassis":return "Шасси";case "body":return "Кузов";default:return "Справочный код";}}
}
