package org.microcore.genesis.lab;
public final class FirstLaunchPolicyTest {
    public static void main(String[] args){
        if(FirstLaunchPolicy.decide(false,false)!=FirstLaunchPolicy.Step.INTRO)throw new AssertionError("fresh/restart before Start");
        if(FirstLaunchPolicy.decide(true,false)!=FirstLaunchPolicy.Step.ACCESS)throw new AssertionError("Start persisted; consent remains separate");
        if(FirstLaunchPolicy.decide(false,true)!=FirstLaunchPolicy.Step.NONE||FirstLaunchPolicy.decide(true,true)!=FirstLaunchPolicy.Step.NONE)throw new AssertionError("existing/finished");
        System.out.println("PASS first launch policy all four persistent states");
    }
}
