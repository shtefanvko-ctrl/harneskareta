package org.microcore.genesis.lab;
/** Cosmetic welcome is independent of any access consent. Existing installs do not reopen it. */
final class FirstLaunchPolicy {
    enum Step {INTRO,SETUP,ACCESS,NONE}
    private FirstLaunchPolicy(){}
    static Step decide(boolean started,boolean explained,int localRole){
        if(explained)return Step.NONE;
        if(localRole>=0&&localRole<4)return Step.ACCESS;
        return started?Step.SETUP:Step.INTRO;
    }
}
