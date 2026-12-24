package org.microcore.genesis.lab;
import java.io.*;import java.nio.charset.StandardCharsets;import java.util.zip.*;
final class PackedBarcodeTest {
 static byte[] zip(byte[] raw)throws Exception{ByteArrayOutputStream b=new ByteArrayOutputStream();try(DeflaterOutputStream out=new DeflaterOutputStream(b)){out.write(raw);}return b.toByteArray();}
 public static void main(String[] args)throws Exception{
 byte[] raw="[[\"00123456\",\"Product A\",\"1 kg\",\"A\",\"a\",\"1\",\"\"],[\"00123458\",\"Product B\",\"\",\"B\",\"\",\"\",\"\"]]".getBytes(StandardCharsets.UTF_8);byte[] z=zip(raw);
 if(!PackedBarcode.find("00123456","00123456","00123458",2,raw.length,z)[1].equals("Product A"))throw new AssertionError("leading zeros");
 if(PackedBarcode.find("00123457","00123456","00123458",2,raw.length,z)!=null)throw new AssertionError("missing code");
 try{PackedBarcode.find("00123456","00123456","00123458",2,raw.length-1,z);throw new AssertionError("bad size");}catch(IOException expected){}
 try{PackedBarcode.find("00123456","00123456","00123458",1,raw.length,z);throw new AssertionError("bad record count");}catch(IOException expected){}
 if(!PackedBarcode.displayName("[{'lang': main, 'text': Nutella}, {'lang': ru, 'text': Нутелла}]").equals("Нутелла")||!PackedBarcode.displayName("[]").equals("Название не указано"))throw new AssertionError("source names");
 System.out.println("PackedBarcodeTest passed");
 }
}
