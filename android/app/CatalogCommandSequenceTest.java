package org.microcore.genesis.lab;
final class CatalogCommandSequenceTest{
 static void yes(boolean b){if(!b)throw new AssertionError();}
 public static void main(String[] args)throws Exception{
  CatalogCommandSequence.Client c=new CatalogCommandSequence.Client();CatalogCommandSequence.Server s=new CatalogCommandSequence.Server();
  long a=c.issue(8);yes(s.accept(a));yes(c.accept(8,a));yes(!s.accept(a)&&!c.accept(8,a));
  long b=c.issue(8);yes(s.accept(b));yes(!c.accept(8,a));
  try{c.issue(8);throw new AssertionError("overlapping STEP accepted");}catch(java.io.IOException expected){}
  long close=c.issue(4);yes(s.accept(close));yes(!c.accept(8,b)&&!c.accept(4,b));yes(c.accept(4,close));
  c.retire();yes(!c.accept(4,close)&&!s.accept(0)&&!s.accept(-1));
  CatalogClientWatch watch=new CatalogClientWatch();Object same=new Object();CatalogClientWatch.Session old=watch.begin(same);
  yes(old.requests.accept(1));yes(!old.requests.accept(1));yes(watch.clear(old));CatalogClientWatch.Session fresh=watch.begin(same);
  yes(old!=fresh&&fresh.requests.accept(1)&&!watch.current(old));
  System.out.println("PASS exact request/reply sequence: duplicate STEP refused, old STEP cannot satisfy CANCEL or later STEP, watch epoch isolated");
 }
}
