package org.microcore.genesis.lab;
/** Pure UI protocol guard. A close replaces pending UI requests, not the service's
 * serialized operations. No stale confirmation can be mistaken for checked close. */
final class CatalogRouteReplyGate {
 enum State{IDLE,BEGIN,REVIEW,CONFIRM,APPROVED,CLOSING,RETIRED}
 enum Reply{IGNORE,REJECT,ACCEPT,CLOSED}
 private State state=State.IDLE;
 private long epoch;
 long epoch(){return epoch;}
 State state(){return state;}
 void begin(){if(state!=State.IDLE&&state!=State.RETIRED)throw new IllegalStateException();state=State.BEGIN;epoch=0;}
 void review(){if(state!=State.IDLE||epoch==0)throw new IllegalStateException();state=State.REVIEW;}
 void confirm(){if(state!=State.IDLE||epoch==0)throw new IllegalStateException();state=State.CONFIRM;}
 boolean close(){if(epoch<=0||state==State.RETIRED||state==State.CLOSING)return false;state=State.CLOSING;return true;}
 Reply reply(State command,long ticket,boolean ok){
  if(state!=command||state==State.IDLE||state==State.APPROVED||state==State.RETIRED)return Reply.IGNORE;
  if(!ok||ticket<=0||(state!=State.BEGIN&&ticket!=epoch))return Reply.REJECT;
  if(state==State.CLOSING){state=State.RETIRED;epoch=0;return Reply.CLOSED;}
  if(state==State.BEGIN)epoch=ticket;
  state=state==State.CONFIRM?State.APPROVED:State.IDLE;
  return Reply.ACCEPT;
 }
 void retire(){state=State.RETIRED;epoch=0;}
}
