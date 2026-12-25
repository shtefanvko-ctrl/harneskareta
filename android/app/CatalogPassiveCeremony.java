package org.microcore.genesis.lab;
/** Only the explicitly copied, unapproved challenge may wait off-screen.
 * Never preserve a network approval, request, preview, or running worker.
 * This lease is local memory, not a persistent background task. */
final class CatalogPassiveCeremony {
 static final long MAX_WAIT_MS=300_000L;
 private long issued=-1,deadline=-1;private boolean copied;
 void begin(long elapsed){issued=elapsed;deadline=elapsed<0||elapsed>Long.MAX_VALUE-MAX_WAIT_MS?-1:elapsed+MAX_WAIT_MS;copied=false;}
 boolean copy(long now,boolean idle,boolean pending,boolean reviewed,boolean approved){
  if(!live(now)||!idle||pending||reviewed||approved)return false;
  copied=true;return true;
 }
 boolean canWait(long now,boolean idle,boolean pending,boolean reviewed,boolean approved,boolean finishing){
  return copied&&live(now)&&idle&&!pending&&!reviewed&&!approved&&!finishing;
 }
 boolean expired(long now){return deadline>=0&&!live(now);}
 boolean copied(){return copied;}
 long remaining(long now){return live(now)?deadline-now:0;}
 private boolean live(long now){return issued>=0&&now>=issued&&deadline>=0&&now<deadline;}
 void retire(){issued=-1;deadline=-1;copied=false;}
}
