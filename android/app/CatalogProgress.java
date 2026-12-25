package org.microcore.genesis.lab;
/** UI-ready immutable facts; verified bytes differ from received bytes and semantic readiness. */
final class CatalogProgress {
 final CatalogDownloadController.State state;
 final long generation,previousGeneration,verifiedBytes,totalBytes,remainingBytes;
 final int percent;final boolean ready,hasPrevious;
 CatalogProgress(CatalogDownloadController.State state,long generation,long previous,long verified,long total){
  if(state==null||generation<0||previous<0||previous>generation||verified<0||total<0||verified>total)
   throw new IllegalArgumentException("invalid progress");
  this.state=state;this.generation=generation;previousGeneration=previous;
  verifiedBytes=verified;totalBytes=total;remainingBytes=total-verified;
  percent=total==0?0:(int)Math.floor(100.0*verified/total);
  ready=state==CatalogDownloadController.State.COMPLETE&&generation>0&&generation==previous&&total>0&&verified==total;
  hasPrevious=previous>0&&previous<generation;
 }
 /** Conservative storage estimate: ignores partial bytes and never assumes old data can be deleted. */
 boolean canFit(long usableBytes,long reserveBytes){
  return reserveBytes>=0&&usableBytes>=reserveBytes&&remainingBytes<=usableBytes-reserveBytes;
 }
}
