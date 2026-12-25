package org.microcore.genesis.lab;
import java.security.MessageDigest;
import java.util.Locale;
/** Only this exact PNG is known to use CityProjection's fixed Mercator bounds. */
final class CatalogMapProjectionGuard{
 static final String SHA="fe9345165fd7388530f7809da507f41cd323f64a62aed9c6670a28a7a2291f83";
 static boolean known(byte[] raw)throws Exception{
  if(raw==null||raw.length!=74110)return false;
  StringBuilder h=new StringBuilder();for(byte b:MessageDigest.getInstance("SHA-256").digest(raw))h.append(String.format(Locale.ROOT,"%02x",b&255));
  return SHA.equals(h.toString());
 }
}
