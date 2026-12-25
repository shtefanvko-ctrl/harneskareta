package org.microcore.genesis.lab;
import org.json.JSONObject;import java.io.IOException;import java.nio.charset.StandardCharsets;
/** Exact, bounded, read-only legacy preview contract. Never authorizes high-voltage output. */
final class IgnitionPreviewStatus {
 static final String HOST="192.168.4.1",PATH="/api/status",DEVICE="KARETA-ESP32";static final int MAX=1024;
 static boolean local(String ip,int prefix){
  if(ip==null||prefix!=24||!ip.matches("192\\.168\\.4\\.[0-9]{1,3}"))return false;
  int last=Integer.parseInt(ip.substring(ip.lastIndexOf('.')+1));return last>=2&&last<=254;
 }
 static void validate(byte[] raw)throws IOException{
  if(raw==null||raw.length==0||raw.length>MAX)throw new IOException("status length");
  try{JSONObject j=new JSONObject(new String(raw,StandardCharsets.UTF_8));
   Object api=j.get("api"),outputs=j.get("outputsEnabled"),device=j.get("device");
   if(j.length()!=3||!DEVICE.equals(device)||!(api instanceof Integer)||((Integer)api)!=1||!Boolean.FALSE.equals(outputs))throw new IOException("unknown or live output status");
  }catch(org.json.JSONException ex){throw new IOException("invalid preview response",ex);}
 }
}
