package org.microcore.genesis.lab;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import org.json.*;

/** Private demo-only backup envelope. The checksum detects corruption, not identity or rights. */
final class DemoSessionArchive {
 static final int MAX=440000,RECEIPT_MAX=32768;
 final String anchor,state,receipts;final boolean quarantine;
 private DemoSessionArchive(String anchor,String state,String receipts,boolean quarantine){this.anchor=anchor;this.state=state;this.receipts=receipts;this.quarantine=quarantine;}
 static boolean bounded(String state,String receipts){return (state==null||state.length()<=DemoSessionState.MAX_BYTES)&&(receipts==null||receipts.length()<=RECEIPT_MAX);}
 static boolean anchorValid(String anchor){
  try{java.time.LocalDate v=java.time.LocalDate.parse(anchor);return v.toString().equals(anchor)&&v.equals(MasterCalendar.clean(v));}catch(RuntimeException invalid){return false;}
 }
 private static String digest(String value)throws Exception{
  byte[] hash=MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));StringBuilder b=new StringBuilder(64);for(byte v:hash)b.append(String.format(java.util.Locale.ROOT,"%02x",v&255));return b.toString();
 }
 static String encode(String anchor,String state,String receipts,boolean quarantine){
  if(!anchorValid(anchor)||!bounded(state,receipts)||!quarantine&&DemoSessionState.readPair(state,receipts,anchor)==null)return null;
  try{
   String payload=new JSONObject().put("version",1).put("kind",quarantine?"KARETA_DEMO_QUARANTINE":"KARETA_DEMO_BACKUP").put("anchor",anchor).put("state",state==null?JSONObject.NULL:state).put("receipts",receipts==null?JSONObject.NULL:receipts).toString();
   String out=new JSONObject().put("payload",payload).put("sha256",digest(payload)).toString();
   return out.length()<=MAX?out:null;
  }catch(Exception e){return null;}
 }
 private static String nullable(JSONObject o,String key)throws JSONException{Object x=o.get(key);if(x==JSONObject.NULL)return null;if(x instanceof String)return (String)x;throw new JSONException("type");}
 static DemoSessionArchive read(String raw,String anchor,boolean quarantine){
  if(raw==null||raw.length()>MAX||!anchorValid(anchor))return null;
  try{
   JSONObject outer=new JSONObject(raw);if(outer.length()!=2||!(outer.get("payload") instanceof String)||!(outer.get("sha256") instanceof String))return null;
   String payload=outer.getString("payload");if(!digest(payload).equals(outer.getString("sha256")))return null;
   JSONObject p=new JSONObject(payload);if(p.length()!=5||!(p.get("version") instanceof Integer)||p.getInt("version")!=1||!anchor.equals(p.get("anchor"))||!(quarantine?"KARETA_DEMO_QUARANTINE":"KARETA_DEMO_BACKUP").equals(p.get("kind")))return null;
   String s=nullable(p,"state"),r=nullable(p,"receipts");
   if(!bounded(s,r)||!quarantine&&DemoSessionState.readPair(s,r,anchor)==null)return null;
   return new DemoSessionArchive(anchor,s,r,quarantine);
  }catch(Exception e){return null;}
 }
}
