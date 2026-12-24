package org.microcore.genesis.lab;
/**
 * Read-only selected decoding functions adapted from Tomiwa-Ot/obd, Apache-2.0
 * commit 64f62e4950d365f645ca281d9e93ec03b91b8a4d, Encoded/Decoder.java.
 * Modified for validated bytes and corrected DTC decoding.
 * See the separately packaged Tomiwa license and notice.
 */
final class TomiwaReadDecoder {
 static double speed(int a){return a;}
 static double coolant(int a){return a-40;}
 static double rpm(int a,int b){return (256.0*a+b)/4;}
 static String dtc(String data){
  if(data==null||!data.matches("[0-9A-Fa-f]{4}"))throw new IllegalArgumentException("DTC word");
  String word=data.toUpperCase(java.util.Locale.ROOT);
  int first=Character.digit(word.charAt(0),16);
  return ""+"PCBU".charAt(first>>>2)+(first&3)+word.substring(1);
 }
}
