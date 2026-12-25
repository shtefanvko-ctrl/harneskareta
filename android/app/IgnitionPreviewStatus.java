package org.microcore.genesis.lab;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.regex.Matcher;
/** Exact, bounded, read-only legacy preview contract. Never authorizes high-voltage output. */
final class IgnitionPreviewStatus {
 static final String HOST="192.168.4.1",PATH="/api/status",DEVICE="KARETA-ESP32";static final int MAX=1024;
 private static final String WS="[ \\t\\r\\n]*";
 // This intentionally accepts exactly three known primitive JSON members, in any order.
 // Avoid JSONObject's platform-dependent tolerance for duplicate keys and trailing text.
 private static final Pattern FIELD=Pattern.compile(WS+"\"(device|api|outputsEnabled)\""+WS+":"+WS+"(\"KARETA-ESP32\"|1|false)"+WS);
 static boolean local(String ip,int prefix){
  if(ip==null||prefix!=24||!ip.matches("192\\.168\\.4\\.[0-9]{1,3}"))return false;
  int last=Integer.parseInt(ip.substring(ip.lastIndexOf('.')+1));return last>=2&&last<=254;
 }
 static boolean jsonMediaType(String contentType){
  return contentType!=null&&"application/json".equalsIgnoreCase(contentType.split(";",2)[0].trim());
 }
 static void validate(byte[] raw)throws IOException{
  if(raw==null||raw.length==0||raw.length>MAX)throw new IOException("status length");
  String text=new String(raw,StandardCharsets.UTF_8);
  // Only the four whitespace characters allowed by JSON.
  text=text.replaceFirst("^"+WS,"").replaceFirst(WS+"$","");
  if(text.length()<2||text.charAt(0)!='{'||text.charAt(text.length()-1)!='}')throw new IOException("status envelope");
  String[] fields=text.substring(1,text.length()-1).split(",",-1);
  if(fields.length!=3)throw new IOException("status fields");
  Set<String> seen=new HashSet<>();
  for(String part:fields){
   Matcher m=FIELD.matcher(part);if(!m.matches())throw new IOException("invalid status field");
   String key=m.group(1),value=m.group(2);
   if(!seen.add(key)||!(key.equals("device")?value.equals("\""+DEVICE+"\""):key.equals("api")?value.equals("1"):value.equals("false")))throw new IOException("unknown or live output status");
  }
 }
}
