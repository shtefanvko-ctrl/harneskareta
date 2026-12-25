package org.microcore.genesis.lab;
import java.io.IOException;
import java.util.Objects;
/** Pin one signed route grant across every session of this worker.
 * A new grant even for the same owner/address is not the old authorization.
 */
final class CatalogRouteToken{
 interface Read{String current()throws IOException;}
 private final String token;
 private final Read read;private boolean invalid;
 CatalogRouteToken(Read read)throws IOException{
  this.read=Objects.requireNonNull(read);token=read.current();
  if(!CatalogDatasetSpec.digest(token))throw new IOException("catalog route grant missing");
 }
 synchronized String exact()throws IOException{
  if(invalid)throw new IOException("catalog route grant changed");
  try{if(!token.equals(read.current()))throw new IOException("catalog route grant changed");}
  catch(IOException|RuntimeException e){invalid=true;throw new IOException("catalog route grant changed",e);}
  return token;
 }
}
