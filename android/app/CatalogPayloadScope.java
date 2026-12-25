package org.microcore.genesis.lab;
import java.io.IOException;
/** Explicit grant for one exact signed receipt: starter only never implies full. */
enum CatalogPayloadScope {
 SEED,FULL;
 static final String SEED_ID="kareta-offline-seed";
 boolean permits(String id){return id!=null&&(this==FULL?CatalogDatasetSpec.ALL.containsKey(id):SEED_ID.equals(id));}
 long bytes(CatalogReceipt receipt){
  if(receipt==null)throw new IllegalArgumentException("missing receipt");
  if(this==SEED){CatalogReceipt.Entry e=receipt.entries.get(SEED_ID);if(e==null||e.size<=0)throw new IllegalArgumentException("missing seed");return e.size;}
  long sum=0;for(CatalogReceipt.Entry e:receipt.entries.values())sum=Math.addExact(sum,e.size);return sum;
 }
 static CatalogPayloadScope parse(String raw)throws IOException{
  if("SEED".equals(raw))return SEED;if("FULL".equals(raw))return FULL;throw new IOException("unknown payload scope");
 }
}
