package org.microcore.genesis.lab;
final class ShellMetricsTest {
    public static void main(String[] args){
        for(int width:new int[]{240,280,320,360,390,480,720}){
            for(float scale:new float[]{1f,1.3f,1.5f,2f}){
                ShellMetrics s=ShellMetrics.of(width,scale);
                if(s.tabWidth()<48||s.button!=48||s.navGap()<0||s.navGap()>2)throw new AssertionError("touch budget "+width);
                if(width-2*s.outer-2*s.headerPad<ShellMetrics.HEADER_ACTIONS*s.button)throw new AssertionError("header action budget");
                if(!s.stackedHeader&&width-2*s.outer-2*s.headerPad-ShellMetrics.HEADER_ACTIONS*s.button<100)
                    throw new AssertionError("logo budget");
                if(!s.stackedHermes&&width-2*s.outer-2*s.heroPad-2*s.button-2*s.heroGap<108)
                    throw new AssertionError("Hermes budget");
                if(scale>1.2f&&!s.twoLineNav)throw new AssertionError("large text");
            }
        }
        ShellMetrics narrow=ShellMetrics.of(240,2f);
        if(!narrow.stackedHeader||!narrow.stackedHermes||!narrow.twoLineNav)throw new AssertionError("narrow fallback");
        ShellMetrics normal=ShellMetrics.of(390,1f);
        if(normal.stackedHeader||normal.stackedHermes||normal.twoLineNav)throw new AssertionError("normal layout");
        if(narrow.navGap()!=0||normal.navGap()!=2)throw new AssertionError("navigation gap adapts to touch budget");
        System.out.println("ShellMetricsTest passed");
    }
}
