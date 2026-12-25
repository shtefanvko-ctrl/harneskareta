package org.microcore.genesis.lab;
import java.io.IOException;
import java.util.Objects;
/** Call only on the serial worker after the user's explicit displayed choice.
 * The route gate is authoritative for traffic; this additionally authorizes
 * the controller's own exact receipt. No saved preferences or automatic grant.
 */
final class CatalogWorkerConsent {
 private final CatalogWorkerTransport worker;
 private final CatalogDownloadController controller;
 CatalogWorkerConsent(CatalogWorkerTransport worker,CatalogDownloadController controller){
  this.worker=Objects.requireNonNull(worker);this.controller=Objects.requireNonNull(controller);
 }
 CatalogMeteredGate.Display display()throws IOException{return worker.display();}
 void acceptMetadata(CatalogMeteredGate.Display displayed)throws IOException{
  worker.grantMetadata(displayed);controller.allowMeteredMetadata();
 }
 void acceptPayload(CatalogMeteredGate.Display displayed)throws IOException{
  acceptPayload(displayed,CatalogPayloadScope.FULL);
 }
 void acceptPayload(CatalogMeteredGate.Display displayed,CatalogPayloadScope scope)throws IOException{
  if(scope==null||displayed==null||displayed.receipt==null)throw new IOException("no displayed catalog receipt");
  worker.grantPayload(displayed,displayed.receipt,scope);
  if(!controller.allowMeteredExact(displayed.receipt,scope)){
   worker.invalidate();throw new IOException("controller catalog receipt changed");
  }
 }
}
