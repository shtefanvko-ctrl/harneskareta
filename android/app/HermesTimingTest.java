package org.microcore.genesis.lab;
final class HermesTimingTest {
 public static void main(String[] args){
  int checks=0;
  for(HermesTiming t:HermesTiming.values()){
   if(HermesTiming.parse(t.code)!=t)throw new AssertionError();checks++;
   for(HermesTiming n:HermesTiming.values()){
    if(HermesTiming.choose(t,n)!=(t==n?HermesTiming.NOTHING:n))throw new AssertionError();checks++;
   }
   if(HermesTiming.choose(t,null)!=HermesTiming.NOTHING)throw new AssertionError();checks++;
  }
  for(String invalid:new String[]{null,"HOT","cold ","0","unknown","hot\\ncold"}){
   if(HermesTiming.parse(invalid)!=HermesTiming.NOTHING)throw new AssertionError();checks++;
  }
  System.out.println("HermesTimingTest PASS "+checks+" stable selection/restore/invalid checks");
 }
}
