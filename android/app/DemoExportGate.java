package org.microcore.genesis.lab;

/** Local-only SAF export: one confirmed archive, one picker, one write claim.
 *  Neither the archive nor the document URI is serialized. */
final class DemoExportGate {
 static final int FIRST=0x5000,END=0x7fff;
 enum Kind {
  CURRENT("журнал",false),BACKUP("копия",false),QUARANTINE("повреждение",true);
  final String filename;final boolean quarantine;
  Kind(String filename,boolean quarantine){this.filename=filename;this.quarantine=quarantine;}
 }
 static final class Ticket{
  final int code;final Kind kind;final String anchor,raw;
  Ticket(int code,Kind kind,String anchor,String raw){this.code=code;this.kind=kind;this.anchor=anchor;this.raw=raw;}
 }
 static final class Selection{
  final Ticket ticket;final String uri;
  Selection(Ticket ticket,String uri){this.ticket=ticket;this.uri=uri;}
 }
 private int next=FIRST;private boolean closed;private Ticket pending;
 private Selection selected;private boolean dispatched,claimed;
 static boolean owns(int code){return code>=FIRST&&code<=END;}
 synchronized void restoreNext(int value){
  if(!closed&&pending==null&&selected==null)next=value>=FIRST&&value<=END+1?Math.max(next,value):END+1;
 }
 synchronized int next(){return next;}
 synchronized boolean busy(){return pending!=null||selected!=null;}
 synchronized Ticket begin(Kind kind,String anchor,String raw,boolean foreground){
  if(closed||busy()||!foreground||next>END||kind==null||DemoSessionArchive.read(raw,anchor,kind.quarantine)==null)return null;
  return pending=new Ticket(next++,kind,anchor,raw);
 }
 synchronized boolean result(int code,boolean ok,boolean grant,boolean document,String uri){
  if(closed||pending==null||pending.code!=code)return false;
  Ticket t=pending;pending=null;
  if(!ok||!grant||!document||!validUri(uri))return true;
  selected=new Selection(t,uri);dispatched=false;claimed=false;return true;
 }
 static boolean validUri(String uri){
  if(uri==null||uri.length()>8192)return false;
  try{java.net.URI u=new java.net.URI(uri);return "content".equals(u.getScheme())&&u.getRawAuthority()!=null&&!u.getRawAuthority().isEmpty()&&u.getRawPath()!=null&&!u.getRawPath().isEmpty()&&u.getRawFragment()==null;}
  catch(java.net.URISyntaxException e){return false;}
 }
 synchronized Selection dispatch(boolean foreground){
  if(closed||!foreground||selected==null||dispatched)return null;
  dispatched=true;return selected;
 }
 synchronized boolean claim(Selection request){
  if(closed||request==null||request!=selected||!dispatched||claimed)return false;
  claimed=true;return true;
 }
 synchronized boolean finish(Selection request){
  if(request==null||request!=selected)return false;
  selected=null;dispatched=false;claimed=false;return true;
 }
 synchronized void cancel(int code){if(pending!=null&&pending.code==code)pending=null;}
 synchronized void close(){closed=true;pending=null;selected=null;dispatched=false;claimed=false;}
}
