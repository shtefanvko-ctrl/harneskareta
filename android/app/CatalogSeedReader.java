package org.microcore.genesis.lab;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Locale;
/** Small independent seed family; original embedded starter is the sole sealed fallback. */
final class CatalogSeedReader {
 static final String ID="kareta-offline-seed";
 static final long ARCHIVE_SIZE=524380;
 static final String ARCHIVE_SHA="31ea322c8a24ad258db2c565878400e377fa42d99f94ca29ea3f156130ec972a";
 static final class Read {final String raw,source,key;Read(String r,String s,String k){raw=r;source=s;key=k;}}
 static String decode(InputStream in,boolean archive)throws Exception{
  CatalogDatasetSpec spec=CatalogDatasetSpec.ALL.get(ID);
  ByteArrayOutputStream bytes=new ByteArrayOutputStream();byte[] buffer=new byte[16384];long n=0;
  for(int part;(part=in.read(buffer))!=-1;){n+=part;if(n>spec.max)throw new IOException("seed size");bytes.write(buffer,0,part);}
  if(n<spec.min)throw new IOException("seed absent");
  byte[] raw=bytes.toByteArray();
  if(archive){if(raw.length!=ARCHIVE_SIZE)throw new IOException("archive size");StringBuilder h=new StringBuilder();for(byte b:MessageDigest.getInstance("SHA-256").digest(raw))h.append(String.format(Locale.ROOT,"%02x",b&255));if(!ARCHIVE_SHA.equals(h.toString()))throw new IOException("archive checksum");}
  String text=StandardCharsets.UTF_8.newDecoder().decode(java.nio.ByteBuffer.wrap(raw)).toString();CatalogCompanionSpec.seed(text);return text;
 }
 static Read read(CatalogReaderBridge bridge)throws Exception{
  CatalogReadSelection.Selected chosen=bridge.select(ID);
  if(!chosen.includes(ID))throw new IOException("seed unavailable");
  String raw;try(InputStream in=bridge.openCompanion(chosen,ID)){raw=decode(in,chosen.source==CatalogReadSelection.Source.BUNDLED_ARCHIVE);}
  bridge.requireStillSelected(chosen,ID);
  return new Read(raw,CatalogReaderSource.label(chosen,"Архив KARETA · не актуальные предложения"),CatalogReaderSource.key(chosen,ARCHIVE_SHA));
 }
}
