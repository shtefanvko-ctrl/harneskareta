package org.microcore.genesis.lab;
final class WorldViewportStateTest {
    private static void need(boolean ok){if(!ok)throw new AssertionError("viewport context");}
    public static void main(String[] args){
        WorldViewportState s=new WorldViewportState("garage","car-a",432,191);
        need(s.currentFor("garage","car-a")==432);
        need(s.currentFor("garage","car-b")==0);
        need(s.currentFor("garage",null)==0);
        need(s.currentFor("home","car-a")==0);
        need(s.listFor("garage")==191);
        need(s.listFor("home")==0);
        WorldViewportState empty=new WorldViewportState("garage",null,-7,-4);
        need(empty.matches("garage",null)&&empty.current==0&&empty.list==0);
        need(!empty.matches("garage","car-a"));
        WorldViewportState list=new WorldViewportState("devices",null,200,0);
        need(list.currentFor("devices",null)==200);
        need(list.currentFor("devices","removed")==0);
        WorldViewportState.Epoch epoch=new WorldViewportState.Epoch();
        int old=epoch.advance(),now=epoch.advance();
        need(!epoch.current(old)&&epoch.current(now));
        need(!epoch.current(now+1));
        System.out.println("WorldViewportStateTest PASS: context, missing object, negative scroll, stale callback");
    }
}
