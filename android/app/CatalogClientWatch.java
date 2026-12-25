package org.microcore.genesis.lab;
import java.io.IOException;
/** Identity belongs to one exact binder watch, not binder equality across rebind. */
final class CatalogClientWatch {
 static final class Session{
  final Object binder;
  final CatalogCommandSequence.Server requests=new CatalogCommandSequence.Server();
  Session(Object b){binder=b;}
 }
 private volatile Session active;
 Session begin(Object binder)throws IOException{
  if(binder==null)throw new IOException("missing client");
  if(active!=null){if(!active.binder.equals(binder))throw new IOException("another client");return active;}
  return active=new Session(binder);
 }
 Session find(Object binder){return active!=null&&active.binder.equals(binder)?active:null;}
 boolean current(Session s){return s!=null&&s==active;}
 boolean clear(Session s){if(!current(s))return false;active=null;return true;}
 Session active(){return active;}
}
