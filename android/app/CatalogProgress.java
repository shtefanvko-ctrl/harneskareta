package org.microcore.genesis.lab;
/** UI-ready immutable facts; verified bytes differ from received bytes and semantic readiness. */
final class CatalogProgress {
 final CatalogDownloadController.State state;
 final long generation,previousGeneration,verifiedBytes,totalBytes,remainingBytes;
 final long reusedVerifiedBytes,requestedPayloadBytes,receivedPayloadBytes,grantRemainingBytes;
 final int percent;final boolean ready,hasPrevious;
 final CatalogPayloadScope scope;final long scopeTotalBytes,scopeVerifiedBytes,scopeReusedBytes;final int scopePercent;
 CatalogProgress(CatalogDownloadController.State state,long generation,long previous,long verified,long total){
  this(state,generation,previous,verified,total,0,0,0,0);
 }
 CatalogProgress(CatalogDownloadController.State state,long generation,long previous,long verified,long total,long reused,long requested,long received,long grantRemaining){
  this(state,generation,previous,verified,total,reused,requested,received,grantRemaining,CatalogPayloadScope.FULL,total,verified,reused);
 }
 CatalogProgress(CatalogDownloadController.State state,long generation,long previous,long verified,long total,long reused,long requested,long received,long grantRemaining,CatalogPayloadScope scope,long scopeTotal,long scopeVerified,long scopeReused){
  if(scope==null||scopeTotal<0||scopeTotal>total||scopeVerified<0||scopeVerified>scopeTotal||scopeVerified>verified||scopeReused<0||scopeReused>scopeVerified||scopeReused>reused||grantRemaining>scopeTotal||
     scope==CatalogPayloadScope.FULL&&(scopeTotal!=total||scopeVerified!=verified||scopeReused!=reused))
   throw new IllegalArgumentException("invalid scope progress");
  if(state==null||generation<0||previous<0||previous>generation||verified<0||total<0||verified>total||reused<0||reused>verified||requested<0||received<0||received>requested||grantRemaining<0||grantRemaining>total)
   throw new IllegalArgumentException("invalid progress");
  this.state=state;this.generation=generation;previousGeneration=previous;
  reusedVerifiedBytes=reused;requestedPayloadBytes=requested;receivedPayloadBytes=received;grantRemainingBytes=grantRemaining;
  verifiedBytes=verified;totalBytes=total;remainingBytes=total-verified;
  this.scope=scope;scopeTotalBytes=scopeTotal;scopeVerifiedBytes=scopeVerified;scopeReusedBytes=scopeReused;
  scopePercent=scopeTotal==0?0:(int)Math.floor(100.0*scopeVerified/scopeTotal);
  percent=total==0?0:(int)Math.floor(100.0*verified/total);
  ready=state==CatalogDownloadController.State.COMPLETE&&generation>0&&generation==previous&&total>0&&verified==total;
  hasPrevious=previous>0&&previous<generation;
 }
 /** Conservative storage estimate: ignores partial bytes and never assumes old data can be deleted. */
 boolean canFit(long usableBytes,long reserveBytes){
  return reserveBytes>=0&&usableBytes>=reserveBytes&&remainingBytes<=usableBytes-reserveBytes;
 }
}
