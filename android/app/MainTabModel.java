package org.microcore.genesis.lab;

/** The top-level shell owns exactly these five content destinations. */
final class MainTabModel {
    static final int HOME=0, MASTERS=1, MAP=2, COMMUNITY=3, CONTACTS=4, COUNT=5;
    private static final String[] NAMES={"Главная","Мастера","Маршрут","Сообщества","Контакты"};
    private static final String[] ICONS={"house","tools","route","people","contact"};
    static boolean valid(int tab){return tab>=HOME&&tab<COUNT;}
    static int restore(int tab){return valid(tab)?tab:HOME;}
    static String name(int tab){return NAMES[restore(tab)];}
    static String icon(int tab){return ICONS[restore(tab)];}
    static boolean backToHome(int tab){return valid(tab)&&tab!=HOME;}
    private MainTabModel(){}
}
