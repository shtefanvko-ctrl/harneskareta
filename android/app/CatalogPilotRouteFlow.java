package org.microcore.genesis.lab;
import java.io.IOException;
import java.util.Arrays;

/** Single-process explicit route ceremony; no socket/worker construction here. */
final class CatalogPilotRouteFlow {
 interface Authority {
  byte[] challenge()throws IOException;
  String accept(byte[] signed)throws IOException;
  void requireApproved(String route)throws IOException;
  void revoke();
 }
 /** Future transport owner must cancel and prove closure, not just signal cancel. */
 interface Retire {void checkedRetire()throws IOException;}
 static final class Challenge {
  private final byte[] bytes;
  private Challenge(byte[] b){bytes=b.clone();}
  byte[] bytes(){return bytes.clone();}
 }
 static final class Display {
  private final byte[] signed;
  final String route;final int seconds;
  private Display(byte[] b,String route,int seconds){signed=b.clone();this.route=route;this.seconds=seconds;}
 }
 private final Authority auth;private final Retire retire;
 private Challenge pending;private Display displayed;private String approved;
 private boolean poisoned;
 CatalogPilotRouteFlow(Authority a,Retire r){if(a==null||r==null)throw new IllegalArgumentException();auth=a;retire=r;}
 private void clear()throws IOException {
  pending=null;displayed=null;approved=null;
  if(poisoned){try{auth.revoke();}catch(RuntimeException ignored){}throw new IOException("catalog route process poisoned");}
  // Revoke even if retirement fails; never allow another grant in poisoned process.
  try{retire.checkedRetire();}catch(IOException|RuntimeException e){poisoned=true;throw new IOException("previous worker shutdown unconfirmed",e);}
  finally{try{auth.revoke();}catch(RuntimeException e){poisoned=true;throw new IOException("route revoke unconfirmed",e);}}
 }
 synchronized Challenge begin()throws IOException {
  if(poisoned)throw new IOException("catalog process unavailable");
  clear();
  try{byte[] b=auth.challenge();if(b==null||b.length!=104)throw new IOException("invalid challenge");
   pending=new Challenge(b);return pending;
  }catch(IOException|RuntimeException e){clear();throw new IOException("challenge refused",e);}
 }
 /** Parse only bounded public fields for the user's confirmation, NOT trust. */
 synchronized Display review(Challenge request,byte[] signed)throws IOException {
  if(poisoned||pending==null||pending!=request||displayed!=null||signed==null||signed.length!=176){clear();throw new IOException("invalid route response");}
  try{
   byte[] b=signed.clone(),c=pending.bytes;
   byte[] magic={77,67,82,71,82,49,0,0};
   if(!Arrays.equals(Arrays.copyOf(b,8),magic)||!Arrays.equals(Arrays.copyOfRange(b,8,104),Arrays.copyOfRange(c,8,104)))throw new IOException("response not for this challenge");
   int port=(b[108]&255)*256+(b[109]&255),seconds=(b[110]&255)*256+(b[111]&255);
   String route=(b[104]&255)+"."+(b[105]&255)+"."+(b[106]&255)+"."+(b[107]&255)+":"+port;
   CatalogLanRoute.parse(route);if(seconds<1||seconds>600)throw new IOException("invalid duration");
   displayed=new Display(b,route,seconds);return displayed;
  }catch(IOException|RuntimeException e){clear();throw new IOException("invalid route response",e);}
 }
 /** Only the exact displayed instance may be accepted, once, after explicit user action. */
 synchronized String confirm(Display choice)throws IOException {
  if(poisoned||pending==null||displayed==null||choice!=displayed){clear();throw new IOException("stale confirmation");}
  pending=null;displayed=null;
  try{String actual=auth.accept(choice.signed.clone());if(!choice.route.equals(actual))throw new IOException("route mismatch");
   auth.requireApproved(actual);approved=actual;return approved;
  }catch(IOException|RuntimeException e){clear();throw new IOException("route approval refused",e);}
 }
 synchronized String approvedRoute()throws IOException {
  if(poisoned||approved==null)throw new IOException("no approved route");
  try{auth.requireApproved(approved);return approved;}
  catch(IOException|RuntimeException e){clear();throw new IOException("route lost",e);}
 }
 synchronized void cancel()throws IOException {clear();}
}
