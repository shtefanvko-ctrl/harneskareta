package org.microcore.genesis.lab;
import java.io.IOException;
/** Explicit grant for one exact signed receipt: starter only never implies full. */
enum CatalogPayloadScope {
 SEED,OBD,FULL;
 static final String SEED_ID="kareta-offline-seed";
 static final String OBD_ID="obdex-mobile";
 java.util.Collection<String> members(){return this==FULL?CatalogDatasetSpec.ALL.keySet():CatalogDatasetSpec.family(this==SEED?SEED_ID:OBD_ID);}
 boolean permits(String id){return id!=null&&members().contains(id);}
 long bytes(CatalogReceipt receipt){
  if(receipt==null)throw new IllegalArgumentException("missing receipt");
  long sum=0;for(String id:members()){CatalogReceipt.Entry e=receipt.entries.get(id);if(e==null||e.size<=0)throw new IllegalArgumentException("missing scoped asset");sum=Math.addExact(sum,e.size);}return sum;
 }
 static CatalogPayloadScope parse(String raw)throws IOException{
  if("SEED".equals(raw))return SEED;if("OBD".equals(raw))return OBD;if("FULL".equals(raw))return FULL;throw new IOException("unknown payload scope");
 }
}
