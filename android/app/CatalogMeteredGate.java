package org.microcore.genesis.lab;
import java.io.IOException;
import java.util.Objects;
/** H3B worker candidate. Grants are in-memory, bound to this single route
 * lease instance AND exact signed receipt. Never accept a raw saved boolean.
 * UI must call grant only after an explicit choice for displayed route/receipt.
 */
final class CatalogMeteredGate {
 static final class Display {
  private final CatalogMeteredGate issuer;
  final CatalogNetworkLease.Route route;final CatalogReceipt receipt;private final long revision;private boolean used;
  private Display(CatalogMeteredGate issuer,CatalogNetworkLease.Route route,CatalogReceipt receipt,long revision){
   this.issuer=issuer;this.route=route;this.receipt=receipt;this.revision=revision;
  }
 }
 private final CatalogNetworkLease.Route pinned;private final String owner;private final boolean explicitAll;
 private boolean invalid,metadata;
 private CatalogReceipt payload,last;private CatalogPayloadScope scope;private long remaining,revision=1;
 CatalogMeteredGate(CatalogNetworkLease.Route pinned,String owner){this(pinned,owner,false);}
 CatalogMeteredGate(CatalogNetworkLease.Route pinned,String owner,boolean explicitAll){
  this.pinned=Objects.requireNonNull(pinned);this.explicitAll=explicitAll;
  if(!CatalogDatasetSpec.digest(owner))throw new IllegalArgumentException("invalid paired owner");
  this.owner=owner;
 }
 synchronized Display display(CatalogNetworkLease.Route current,CatalogReceipt receipt)throws IOException{
  if(!allowedRoute(current)||!sameReceipt(receipt,last)||receipt!=null&&!owner.equals(receipt.owner))throw new IOException("catalog consent route changed");
  advanceRevision();if(invalid)throw new IOException("catalog consent revision exhausted");
  return new Display(this,pinned,receipt,revision);
 }
 private boolean allowedRoute(CatalogNetworkLease.Route current){
  if(!pinned.same(current)){invalid=true;metadata=false;revokePayload();}
  return !invalid;
 }
 private static boolean sameReceipt(CatalogReceipt a,CatalogReceipt b){return a==null?b==null:a.same(b);}
 private boolean validDisplay(Display d){return d!=null&&d.issuer==this&&!d.used&&d.revision==revision;}
 private boolean exact(CatalogReceipt r){return r!=null&&owner.equals(r.owner)&&r.same(payload);}
 synchronized void grantMetadata(Display d,CatalogNetworkLease.Route current)throws IOException{
  if(!validDisplay(d)||!allowedRoute(current)||!pinned.same(d.route))throw new IOException("stale metadata consent");
  d.used=true;revokePayload();metadata=!invalid;
 }
 synchronized void grantPayload(Display d,CatalogNetworkLease.Route current,CatalogReceipt receipt)throws IOException{
  grantPayload(d,current,receipt,CatalogPayloadScope.FULL);
 }
 synchronized void grantPayload(Display d,CatalogNetworkLease.Route current,CatalogReceipt receipt,CatalogPayloadScope requested)throws IOException{
  if(requested==null||requested!=CatalogPayloadScope.FULL&&!explicitAll||!validDisplay(d)||d.receipt==null||receipt==null||!owner.equals(receipt.owner)||
          !allowedRoute(current)||!pinned.same(d.route)||!receipt.same(d.receipt)||!receipt.same(last))throw new IOException("stale payload consent");
  d.used=true;payload=receipt;scope=requested;remaining=requested.bytes(receipt);metadata=false;
 }
 /** One explicit metadata fetch, or a bounded same-receipt reconnect under payload grant. */
 synchronized boolean consumeMetadata(CatalogNetworkLease.Route current,CatalogReceipt receipt){
  if(!allowedRoute(current))return false;
  if(!pinned.metered&&!explicitAll)return true;
  if(exact(receipt))return true;
  if(!metadata)return false;metadata=false;return true;
 }
 synchronized boolean allowsPayload(CatalogNetworkLease.Route current,CatalogReceipt receipt){
  return allowedRoute(current)&&receipt!=null&&owner.equals(receipt.owner)&&receipt.same(last)&&(!pinned.metered&&!explicitAll||exact(receipt));
 }
 synchronized boolean allowsPayload(CatalogNetworkLease.Route current,CatalogReceipt receipt,String id){
  return allowsPayload(current,receipt)&&(!pinned.metered&&!explicitAll||scope!=null&&scope.permits(id));
 }
 synchronized boolean reservePayload(CatalogNetworkLease.Route current,CatalogReceipt receipt,String id,int length){
  if(length<=0||length>CatalogPartWriter.CHUNK||!allowsPayload(current,receipt,id))return false;
  if(!explicitAll)return true;
  if(length>remaining){revokePayload();return false;}
  remaining-=length;return true;
 }
 // Only the most recently issued display is valid, even when the signed
 // receipt itself is unchanged. Revocation also retires outstanding choices.
 private void advanceRevision(){if(revision==Long.MAX_VALUE){invalid=true;metadata=false;payload=null;scope=null;remaining=0;}else revision++;}
 synchronized void revokePayload(){metadata=false;payload=null;scope=null;remaining=0;advanceRevision();}
 /** Call on manifest adoption, even if another generation was rejected.
  * Previous receipt is not silently reauthorized after it reappears. */
 synchronized void adopted(CatalogReceipt current){
  if(!sameReceipt(current,last)){advanceRevision();last=current;}
  if(!exact(current))revokePayload();
  metadata=false;
 }
 synchronized void invalidate(){invalid=true;metadata=false;revokePayload();}
}
