package org.microcore.genesis.lab;

/** Width budget for one shared shell. Values are dp except the font scale. */
final class ShellMetrics {
    static final int HEADER_ACTIONS=4;
    final int width,outer,headerPad,button,heroPad,heroGap,navMargin,navPad;
    final boolean stackedHeader,stackedHermes,twoLineNav;
    private ShellMetrics(int width,float fontScale){
        this.width=Math.max(240,width>0?width:360);
        float scale=Float.isNaN(fontScale)||fontScale<=0?1f:Math.min(fontScale,3f);
        outer=this.width<280?6:this.width<360?10:16;
        headerPad=this.width<360?6:10;
        button=48;
        heroPad=this.width<360?6:8;
        heroGap=this.width<360?4:8;
        navMargin=this.width<280?0:this.width<360?6:12;
        navPad=this.width<280?0:4;
        int logoBudget=this.width-2*outer-2*headerPad-HEADER_ACTIONS*button;
        stackedHeader=logoBudget<100;
        int promptBudget=this.width-2*outer-2*heroPad-2*button-2*heroGap;
        stackedHermes=promptBudget<108||(scale>=1.5f&&promptBudget<220);
        twoLineNav=this.width<360||scale>1.2f;
    }
    static ShellMetrics of(int width,float fontScale){return new ShellMetrics(width,fontScale);}
    int navGap(){
        int available=width-2*navMargin-2*navPad;
        return Math.min(2,Math.max(0,(available-MainTabModel.COUNT*48)/(MainTabModel.COUNT-1)));
    }
    int tabWidth(){return (width-2*navMargin-2*navPad-(MainTabModel.COUNT-1)*navGap())/MainTabModel.COUNT;}
}
