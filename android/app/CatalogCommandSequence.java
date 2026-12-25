package org.microcore.genesis.lab;
import java.io.IOException;
/** One request/one reply per exact binder watch. Client can replace outstanding
 * command with CANCEL; a response to an older STEP cannot satisfy a newer STEP. */
final class CatalogCommandSequence {
 static final class Client{
  private long serial,waiting;private int command;
  long issue(int code)throws IOException{
   if(code<=0||serial==Long.MAX_VALUE)throw new IOException("command sequence exhausted");
   if(waiting!=0&&code!=4)throw new IOException("another request outstanding");
   waiting=++serial;command=code;return waiting;
  }
  boolean accept(int code,long id){
   if(waiting==0||id!=waiting||code!=command)return false;
   waiting=0;command=0;return true;
  }
  boolean pending(){return waiting!=0;}
  void retire(){waiting=0;command=0;}
 }
 static final class Server{
  private long highest;
  boolean accept(long request){if(request<=highest||request<=0)return false;highest=request;return true;}
 }
}
