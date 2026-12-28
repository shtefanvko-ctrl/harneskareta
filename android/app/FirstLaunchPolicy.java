package org.microcore.genesis.lab;
/** Cosmetic welcome is independent of any access consent. Existing installs do not reopen it. */
final class FirstLaunchPolicy {
    enum Step {INTRO,ACCESS,NONE}
    private FirstLaunchPolicy(){}
    static Step decide(boolean started,boolean explained){
        if(explained)return Step.NONE;
        return started?Step.ACCESS:Step.INTRO;
    }
}
