package org.microcore.genesis.lab;
final class WorldRegistryTest {
    public static void main(String[] args)throws Exception{
        WorldRegistry r=WorldRegistry.empty().add("garage","Автомобиль","Модель").add("home","Дом","").add("devices","Телефон","");
        String id=r.items.get(0).id;
        WorldRegistry next=r.note(id,"Замена масла",123456789L);
        if(!r.get(id).notes.isEmpty()||next.get(id).notes.size()!=1)throw new AssertionError("immutable notes");
        WorldRegistry restored=WorldRegistry.decode(next.encode());
        if(restored.items.size()!=3||!restored.get(id).notes.get(0).text.equals("Замена масла")||!restored.items.get(1).notes.isEmpty())throw new AssertionError("round trip");
        try{WorldRegistry.decode("{\"version\":3,\"items\":[]}");throw new AssertionError("bad version");}catch(org.json.JSONException expected){}
        try{r.note("unknown","x",123456789L);throw new AssertionError("unknown object");}catch(IllegalArgumentException expected){}
        try{r.add("devices","  ","");throw new AssertionError("empty title");}catch(IllegalArgumentException expected){}
        WorldRegistry edited=restored.edit(id,"Гараж 2","Обновлённое описание");
        if(!edited.get(id).title.equals("Гараж 2")||!edited.get(id).category.equals("garage")||edited.get(id).notes.size()!=1||!restored.get(id).title.equals("Автомобиль"))throw new AssertionError("edit preserves identity and history");
        if(!WorldRegistry.decode(edited.encode()).get(id).detail.equals("Обновлённое описание"))throw new AssertionError("edit persisted");
        if(restored.get(id).notes.get(0).recordedAt!=123456789L)throw new AssertionError("timestamp persisted");
        String legacy="{\"version\":1,\"items\":[{\"id\":\""+id+"\",\"category\":\"garage\",\"title\":\"Авто\",\"detail\":\"\",\"notes\":[\"Старый ремонт\"]}]}";
        WorldRegistry migrated=WorldRegistry.decode(legacy);
        if(migrated.get(id).notes.get(0).recordedAt!=0||!migrated.get(id).notes.get(0).text.equals("Старый ремонт"))throw new AssertionError("legacy history intact");
        if(WorldRegistry.decode(migrated.encode()).get(id).notes.get(0).recordedAt!=0)throw new AssertionError("no fictional legacy date");
        System.out.println("WorldRegistry PASS");
    }
}
