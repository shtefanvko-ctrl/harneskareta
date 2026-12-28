package org.microcore.genesis.lab;

import java.util.Objects;

/** Viewport restoration is scoped to the exact category and object; no registry mutation. */
final class WorldViewportState {
    final String category,object;
    final int current,list;
    WorldViewportState(String category,String object,int current,int list){
        this.category=category;this.object=object;this.current=Math.max(0,current);this.list=Math.max(0,list);
    }
    boolean matches(String category,String object){return Objects.equals(this.category,category)&&Objects.equals(this.object,object);}
    int currentFor(String category,String object){return matches(category,object)?current:0;}
    int listFor(String category){return Objects.equals(this.category,category)?list:0;}
    static final class Epoch {
        private int value;
        int advance(){return ++value;}
        boolean current(int ticket){return value==ticket;}
    }
}
