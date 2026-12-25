package org.microcore.genesis.lab;
import static org.microcore.genesis.lab.CatalogRouteReplyGate.State.*;
import static org.microcore.genesis.lab.CatalogRouteReplyGate.Reply.*;
final class CatalogRouteReplyGateTest {
 static void check(boolean ok){if(!ok)throw new AssertionError();}
 public static void main(String[] a){
  CatalogRouteReplyGate g=new CatalogRouteReplyGate();
  g.begin();check(!g.close());check(g.reply(BEGIN,4,true)==ACCEPT);g.review();
  check(g.close());check(g.reply(REVIEW,4,true)==IGNORE);check(g.reply(CLOSING,3,true)==REJECT);
  check(g.reply(CLOSING,4,true)==CLOSED);check(g.epoch()==0);
  check(g.reply(CONFIRM,4,true)==IGNORE);g.begin();check(g.reply(BEGIN,5,true)==ACCEPT);g.review();
  check(g.reply(REVIEW,5,true)==ACCEPT);g.confirm();check(g.reply(CONFIRM,5,true)==ACCEPT);
  check(g.state()==APPROVED);check(g.close());check(g.reply(CLOSING,5,false)==REJECT);g.retire();
  check(g.reply(CLOSING,5,true)==IGNORE);
  System.out.println("PASS exact close acknowledgment, pending review/confirm ignored after cancellation, stale epoch rejected, retired replies ignored");
 }
}
