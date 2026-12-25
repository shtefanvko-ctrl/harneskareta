package org.microcore.genesis.lab;
import java.io.IOException;
/** Pure pilot policy. Actual UI owns one request at a time; this model does not
 * schedule network operations, it decides whether a further explicit STEP is safe. */
final class CatalogTransferUiPolicy {
 enum Phase{NONE,METADATA,PAYLOAD,STOPPED,CLOSED}
 enum Next{CONTINUE,SHOW_RECEIPT,READY,STOP,IGNORE}
 private Phase phase=Phase.NONE;
 private long approvedGeneration;
 private String approvedDigest="";
 void startMetadata()throws IOException{if(phase!=Phase.NONE&&phase!=Phase.STOPPED)throw new IOException("another operation active");phase=Phase.METADATA;approvedGeneration=0;approvedDigest="";}
 void startPayload(long generation,String digest,long total,boolean manifestVerified)throws IOException{
  if(phase!=Phase.STOPPED||generation<=0||!CatalogDatasetSpec.digest(digest)||total<=0||!manifestVerified)throw new IOException("fresh exact signed receipt required");
  phase=Phase.PAYLOAD;approvedGeneration=generation;approvedDigest=digest;
 }
 Phase phase(){return phase;}
 void pause(){if(phase!=Phase.CLOSED)phase=Phase.STOPPED;}
 void close(){phase=Phase.CLOSED;approvedGeneration=0;approvedDigest="";}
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
   case COMPLETE:phase=Phase.STOPPED;return p.ready?Next.READY:Next.STOP;
   case WAIT_NETWORK_CONSENT:phase=Phase.STOPPED;return Next.SHOW_RECEIPT;
   default:phase=Phase.STOPPED;return Next.STOP;
  }
 }
 boolean exactDisplayed(long generation,String digest){return generation==approvedGeneration&&approvedDigest.equals(digest);}
}
