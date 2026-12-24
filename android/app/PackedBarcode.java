package org.microcore.genesis.lab;
import java.io.*;import java.nio.charset.StandardCharsets;import java.util.zip.InflaterInputStream;import org.json.*;
/** Decodes one losslessly packed official Open Food Facts block, never the entire registry. */
final class PackedBarcode {
 static final int MAX_RAW=1024*1024,MAX_ROWS=256,MAX_CODE=80;
 static boolean validCode(String code){return code!=null&&code.length()>=1&&code.length()<=MAX_CODE&&code.matches("[0-9]+");}
 static String prefix(String code){if(!validCode(code))throw new IllegalArgumentException("code");return code.substring(0,Math.min(5,code.length()));}
 static String displayName(String raw){
  if(raw==null||raw.trim().isEmpty()||raw.trim().equals("[]"))return "Название не указано";
  java.util.regex.Pattern pattern=java.util.regex.Pattern.compile("\\{'lang':\\s*([a-zA-Z_-]{1,12}),\\s*'text':\\s*(.*?)\\}(?=,\\s*\\{'lang':|\\]$)",java.util.regex.Pattern.DOTALL);
  java.util.regex.Matcher m=pattern.matcher(raw);String best="";int score=-1;
  while(m.find()){String lang=m.group(1);String name=m.group(2).trim();if(name.isEmpty())continue;int rank=lang.equals("ru")?4:lang.equals("kk")?3:lang.equals("main")?2:lang.equals("en")?1:0;if(rank>score){score=rank;best=name;}}
  if(best.isEmpty()){if(raw.startsWith("["))return "Название не разобрано";best=raw.trim();}
  return best.replace("&amp;","&").replace("&quot;","\"").replace("&#39;","'").replace("&lt;","<").replace("&gt;",">");
 }
 static String[] find(String code,String first,String last,int expectedRows,int expectedRaw,byte[] packed)throws Exception{
  if(!validCode(code)||!validCode(first)||!validCode(last)||first.compareTo(last)>0||expectedRows<1||expectedRows>MAX_ROWS||expectedRaw<2||expectedRaw>MAX_RAW||packed==null||packed.length>MAX_RAW)throw new IOException("Invalid barcode block");
  if(code.compareTo(first)<0||code.compareTo(last)>0)return null;
  ByteArrayOutputStream bytes=new ByteArrayOutputStream(expectedRaw);
  try(InputStream in=new InflaterInputStream(new ByteArrayInputStream(packed))){byte[] b=new byte[8192];int n;while((n=in.read(b))!=-1){if(bytes.size()+n>expectedRaw)throw new IOException("Decompressed size");bytes.write(b,0,n);}}
  if(bytes.size()!=expectedRaw)throw new IOException("Decompressed length");
  JSONArray rows=new JSONArray(new String(bytes.toByteArray(),StandardCharsets.UTF_8));if(rows.length()!=expectedRows)throw new IOException("Row count");
  String prev=null;String[] found=null;
  for(int i=0;i<rows.length();i++){JSONArray row=rows.getJSONArray(i);if(row.length()!=7)throw new IOException("Field count");
   String[] x=new String[7];for(int j=0;j<7;j++)x[j]=row.getString(j);
   if(!validCode(x[0])||!prefix(x[0]).equals(prefix(code))||prev!=null&&prev.compareTo(x[0])>=0||i==0&&!x[0].equals(first)||i==rows.length()-1&&!x[0].equals(last))throw new IOException("Block ordering");
   if(x[0].equals(code))found=x;prev=x[0];
  }
  return found;
 }
}
