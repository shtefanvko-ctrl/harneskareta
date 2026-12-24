package org.microcore.genesis.lab;
final class WorldRegistryTest {
    public static void main(String[] args)throws Exception{
        WorldRegistry r=WorldRegistry.empty().add("garage","Автомобиль","Модель").add("home","Дом","").add("devices","Телефон","");
        String id=r.items.get(0).id;
        WorldRegistry next=r.note(id,"Замена масла");
        if(!r.get(id).notes.isEmpty()||next.get(id).notes.size()!=1)throw new AssertionError("immutable notes");
        WorldRegistry restored=WorldRegistry.decode(next.encode());
        if(restored.items.size()!=3||!restored.get(id).notes.get(0).equals("Замена масла")||!restored.items.get(1).notes.isEmpty())throw new AssertionError("round trip");
        try{WorldRegistry.decode("{\"version\":2,\"items\":[]}");throw new AssertionError("bad version");}catch(org.json.JSONException expected){}
        try{r.note("unknown","x");throw new AssertionError("unknown object");}catch(IllegalArgumentException expected){}
        try{r.add("devices","  ","");throw new AssertionError("empty title");}catch(IllegalArgumentException expected){}
        System.out.println("WorldRegistry PASS");
    }
}
