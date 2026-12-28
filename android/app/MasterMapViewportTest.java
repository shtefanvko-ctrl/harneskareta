package org.microcore.genesis.lab;
final class MasterMapViewportTest {
    private static void check(boolean value){if(!value)throw new AssertionError();}
    public static void main(String[] args){
        int n=0;
        for(int v=0;v<=2200;v+=10)for(int a=0;a<=180;a+=10){
            int h=MasterMapViewport.height(v,a,120,320);
            check(h>=120&&h<=320);
            if(v-a>=120&&v-a<=320)check(h==v-a);
            if(v-a<120)check(h==120);
            n++;
        }
        check(MasterMapViewport.height(400,48,120,320)==320);
        check(MasterMapViewport.height(200,48,120,320)==152);
        check(MasterMapViewport.height(40,48,120,320)==120);
        System.out.println("PASS "+n+" bounded scrollable map viewport scenarios");
    }
}
