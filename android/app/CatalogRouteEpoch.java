package org.microcore.genesis.lab;
import java.util.Objects;
/** Latch invalidation of the selected route; a later return to original
 * properties cannot renew a previous consent or make an old socket usable.
 * Listener must only signal worker cancellation, never block on JNI. */
final class CatalogRouteEpoch {
 private final String ip;private final boolean metered;private final Runnable signal;
 private volatile boolean invalid;
 CatalogRouteEpoch(String ip,boolean metered,Runnable signal){
  if(ip==null||ip.isEmpty())throw new IllegalArgumentException();
  this.ip=ip;this.metered=metered;this.signal=Objects.requireNonNull(signal);
 }
 boolean defaultNetwork(boolean exactSelected){if(!exactSelected)invalidate();return valid();}
 boolean valid(){return !invalid;}
 long epoch(){return invalid?2:1;}
 boolean route(String candidate){if(!ip.equals(candidate))invalidate();return valid();}
 boolean capability(boolean acceptable,boolean nowMetered){
  if(!acceptable||nowMetered!=metered)invalidate();return valid();
 }
 void invalidate(){
  boolean first; synchronized(this){first=!invalid;invalid=true;}
  if(first)try{signal.run();}catch(RuntimeException ignored){/* latched even if worker signal fails */}
 }
}
