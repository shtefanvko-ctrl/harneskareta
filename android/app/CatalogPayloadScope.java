package org.microcore.genesis.lab;
import java.io.IOException;
/** Explicit grant for one exact signed receipt: starter only never implies full. */
enum CatalogPayloadScope {
 SEED,OBD,GEO,FULL;
 static final String SEED_ID="kareta-offline-seed";
 static final String OBD_ID="obdex-mobile";
 static final String GEO_ID="national-geo";
 String familyId(){switch(this){case SEED:return SEED_ID;case OBD:return OBD_ID;case GEO:return GEO_ID;default:throw new IllegalArgumentException("full has no family");}}
 java.util.Collection<String> members(){return this==FULL?CatalogDatasetSpec.ALL.keySet():CatalogDatasetSpec.family(familyId());}
 boolean permits(String id){return id!=null&&members().contains(id);}
 long bytes(CatalogReceipt receipt){
  if(receipt==null)throw new IllegalArgumentException("missing receipt");
  long sum=0;for(String id:members()){CatalogReceipt.Entry e=receipt.entries.get(id);if(e==null||e.size<=0)throw new IllegalArgumentException("missing scoped asset");sum=Math.addExact(sum,e.size);}return sum;
 }
 static CatalogPayloadScope parse(String raw)throws IOException{
  if("SEED".equals(raw))return SEED;if("OBD".equals(raw))return OBD;if("GEO".equals(raw))return GEO;if("FULL".equals(raw))return FULL;throw new IOException("unknown payload scope");
 }
}
