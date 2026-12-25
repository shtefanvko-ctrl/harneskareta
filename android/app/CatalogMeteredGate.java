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
 private CatalogReceipt payload,last;private long revision=1;
 CatalogMeteredGate(CatalogNetworkLease.Route pinned,String owner){this(pinned,owner,false);}
 CatalogMeteredGate(CatalogNetworkLease.Route pinned,String owner,boolean explicitAll){
  this.pinned=Objects.requireNonNull(pinned);this.explicitAll=explicitAll;
  if(!CatalogDatasetSpec.digest(owner))throw new IllegalArgumentException("invalid paired owner");
  this.owner=owner;
 }
 synchronized Display display(CatalogNetworkLease.Route current,CatalogReceipt receipt)throws IOException{
  if(!allowedRoute(current)||!sameReceipt(receipt,last)||receipt!=null&&!owner.equals(receipt.owner))throw new IOException("catalog consent route changed");
  return new Display(this,pinned,receipt,revision);
 }
 private boolean allowedRoute(CatalogNetworkLease.Route current){
  if(!pinned.same(current)){invalid=true;metadata=false;payload=null;}
  return !invalid;
 }
 private static boolean sameReceipt(CatalogReceipt a,CatalogReceipt b){return a==null?b==null:a.same(b);}
 private boolean validDisplay(Display d){return d!=null&&d.issuer==this&&!d.used&&d.revision==revision;}
 private boolean exact(CatalogReceipt r){return r!=null&&owner.equals(r.owner)&&r.same(payload);}
 synchronized void grantMetadata(Display d,CatalogNetworkLease.Route current)throws IOException{
  if(!validDisplay(d)||!allowedRoute(current)||!pinned.same(d.route))throw new IOException("stale metadata consent");
  d.used=true;payload=null;metadata=true;
 }
 synchronized void grantPayload(Display d,CatalogNetworkLease.Route current,CatalogReceipt receipt)throws IOException{
  if(!validDisplay(d)||d.receipt==null||receipt==null||!owner.equals(receipt.owner)||
          !allowedRoute(current)||!pinned.same(d.route)||!receipt.same(d.receipt)||!receipt.same(last))throw new IOException("stale payload consent");
  d.used=true;payload=receipt;metadata=false;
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
 /** Call on manifest adoption, even if another generation was rejected.
  * Previous receipt is not silently reauthorized after it reappears. */
 synchronized void adopted(CatalogReceipt current){
  if(!sameReceipt(current,last)){revision++;last=current;}
  if(!exact(current))payload=null;
  metadata=false;
 }
 synchronized void invalidate(){invalid=true;metadata=false;payload=null;}
}
