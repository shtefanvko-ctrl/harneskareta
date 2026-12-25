package org.microcore.genesis.lab;
import java.io.IOException;
/** Pure pilot policy. Actual UI owns one request at a time; this model does not
 * schedule network operations, it decides whether a further explicit STEP is safe. */
final class CatalogTransferUiPolicy {
 enum Phase{NONE,METADATA,PAYLOAD,STOPPED,CLOSED}
 enum Next{CONTINUE,SHOW_RECEIPT,READY,SEED_READY,OBD_READY,GEO_READY,STOP,IGNORE}
 private Phase phase=Phase.NONE;
 private long approvedGeneration;private CatalogPayloadScope scope;
 private String approvedDigest="";
 void startMetadata()throws IOException{if(phase!=Phase.NONE&&phase!=Phase.STOPPED)throw new IOException("another operation active");phase=Phase.METADATA;scope=null;approvedGeneration=0;approvedDigest="";}
 void startPayload(long generation,String digest,long total,boolean manifestVerified)throws IOException{
  startPayload(generation,digest,total,manifestVerified,CatalogPayloadScope.FULL);
 }
 void startPayload(long generation,String digest,long total,boolean manifestVerified,CatalogPayloadScope chosen)throws IOException{
  if(chosen==null||phase!=Phase.STOPPED||generation<=0||!CatalogDatasetSpec.digest(digest)||total<=0||!manifestVerified)throw new IOException("fresh exact signed receipt required");
  scope=chosen;phase=Phase.PAYLOAD;approvedGeneration=generation;approvedDigest=digest;
 }
 Phase phase(){return phase;}
 void pause(){if(phase!=Phase.CLOSED)phase=Phase.STOPPED;}
 void close(){phase=Phase.CLOSED;scope=null;approvedGeneration=0;approvedDigest="";}
 /** Called only for exact outstanding STEP reply; metadata never auto-continues past MANIFEST. */
 Next progress(CatalogProgress p){
  if(p==null||phase==Phase.NONE||phase==Phase.STOPPED||phase==Phase.CLOSED)return Next.IGNORE;
  if(phase==Phase.METADATA){
   switch(p.state){
    case MANIFEST:phase=Phase.STOPPED;return p.generation>0&&p.totalBytes>0?Next.SHOW_RECEIPT:Next.STOP;
    case VERIFYING:return Next.CONTINUE;
    default:phase=Phase.STOPPED;return Next.STOP;
   }
  }
  if(p.generation!=approvedGeneration){phase=Phase.STOPPED;return Next.SHOW_RECEIPT;}
  switch(p.state){
   case MANIFEST: // exact same-generation authenticated session rotation
   case DOWNLOADING:case VERIFYING:return Next.CONTINUE;
   case COMPLETE:phase=Phase.STOPPED;return scope==CatalogPayloadScope.FULL&&p.ready?Next.READY:Next.STOP;
   case SEED_COMPLETE:phase=Phase.STOPPED;return scope==CatalogPayloadScope.SEED&&!p.ready?Next.SEED_READY:Next.STOP;
   case OBD_COMPLETE:phase=Phase.STOPPED;return scope==CatalogPayloadScope.OBD&&!p.ready?Next.OBD_READY:Next.STOP;
   case GEO_COMPLETE:phase=Phase.STOPPED;return scope==CatalogPayloadScope.GEO&&!p.ready?Next.GEO_READY:Next.STOP;
   case WAIT_NETWORK_CONSENT:phase=Phase.STOPPED;return Next.SHOW_RECEIPT;
   default:phase=Phase.STOPPED;return Next.STOP;
  }
 }
 boolean exactDisplayed(long generation,String digest){return generation==approvedGeneration&&approvedDigest.equals(digest);}
}
