package org.microcore.genesis.lab;
public final class FirstLaunchPolicyTest {
 public static void main(String[] args){
  int checked=0;for(boolean started:new boolean[]{false,true})for(boolean explained:new boolean[]{false,true})for(int role=-3;role<7;role++){
   FirstLaunchPolicy.Step expected=explained?FirstLaunchPolicy.Step.NONE:role>=0&&role<4?FirstLaunchPolicy.Step.ACCESS:started?FirstLaunchPolicy.Step.SETUP:FirstLaunchPolicy.Step.INTRO;
   if(FirstLaunchPolicy.decide(started,explained,role)!=expected)throw new AssertionError("state "+started+"/"+explained+"/"+role);checked++;
  }
  System.out.println("PASS "+checked+" first launch states, existing consent not reopened");
 }
}
