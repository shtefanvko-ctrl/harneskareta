package org.microcore.genesis.lab;

/** The top-level shell owns exactly these five content destinations. */
final class MainTabModel {
    static final int HOME=0, MASTERS=1, SERVICES=2, COMMUNITY=3, ACCOUNT=4, COUNT=5;
    private static final String[] NAMES={"Главная","Мастера","Услуги","Сообщество","Мой аккаунт"};
    private static final String[] ICONS={"house","tools","grid","people","person"};
    static boolean valid(int tab){return tab>=HOME&&tab<COUNT;}
    static int restore(int tab){return valid(tab)?tab:HOME;}
    static String name(int tab){return NAMES[restore(tab)];}
    static String icon(int tab){return ICONS[restore(tab)];}
    static boolean backToHome(int tab){return valid(tab)&&tab!=HOME;}
    static boolean hermesAvailable(int tab,boolean inner){return tab==HOME&&!inner;}
    static boolean tabSwipeAvailable(int tab,boolean inner,boolean safeTouch){return valid(tab)&&!inner&&safeTouch;}
    static int swipe(int tab,float dxDp,float dyDp,boolean allowed){
        if(!valid(tab)||!allowed||Math.abs(dxDp)<72f||Math.abs(dxDp)<Math.abs(dyDp)*1.5f)return restore(tab);
        return Math.max(HOME,Math.min(COUNT-1,tab+(dxDp<0?1:-1)));
    }
    private MainTabModel(){}
}
