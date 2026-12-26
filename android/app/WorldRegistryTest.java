package org.microcore.genesis.lab;
final class WorldRegistryTest {
    public static void main(String[] args)throws Exception{
        WorldRegistry r=WorldRegistry.empty().add("garage","Автомобиль","Модель").add("home","Дом","").add("devices","Телефон","");
        String id=r.items.get(0).id;
        WorldRegistry next=r.note(id,"Замена масла",123456789L);
        if(!r.get(id).notes.isEmpty()||next.get(id).notes.size()!=1)throw new AssertionError("immutable notes");
        WorldRegistry restored=WorldRegistry.decode(next.encode());
        if(restored.items.size()!=3||!restored.get(id).notes.get(0).text.equals("Замена масла")||!restored.items.get(1).notes.isEmpty())throw new AssertionError("round trip");
        try{WorldRegistry.decode("{\"version\":5,\"items\":[]}");throw new AssertionError("bad version");}catch(org.json.JSONException expected){}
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
        WorldRegistry planned=edited.reminder(id,"Следующая замена масла","2027-01-20");
        if(planned.get(id).reminder==null||edited.get(id).reminder!=null||planned.get(id).notes.size()!=1)throw new AssertionError("local reminder");
        WorldRegistry again=WorldRegistry.decode(planned.encode());
        if(!again.get(id).reminder.day.equals("2027-01-20")||!again.get(id).reminder.status(java.time.LocalDate.parse("2027-01-20")).equals("Сегодня"))throw new AssertionError("reminder persistence");
        if(!again.get(id).reminder.status(java.time.LocalDate.parse("2027-01-21")).equals("Просрочено"))throw new AssertionError("overdue");
        WorldRegistry done=again.completeReminder(id,123456790L);
        if(done.get(id).reminder!=null||done.get(id).notes.size()!=2||again.get(id).reminder==null)throw new AssertionError("explicit completion");
        try{planned.reminder(id,"bad","2027-02-30");throw new AssertionError("invalid date");}catch(IllegalArgumentException expected){}
        if(migrated.get(id).reminder!=null)throw new AssertionError("no invented reminder");
        String v2="{\"version\":2,\"items\":[{\"id\":\""+id+"\",\"category\":\"garage\",\"title\":\"Авто\",\"detail\":\"\",\"notes\":[{\"text\":\"Запись\",\"recordedAt\":12345}]}]}";
        WorldRegistry fromV2=WorldRegistry.decode(v2);if(fromV2.get(id).notes.size()!=1||fromV2.get(id).notes.get(0).recordedAt!=12345||fromV2.get(id).reminder!=null)throw new AssertionError("v2 history intact");
        WorldRegistry cancelled=planned.clearReminder(id);if(cancelled.get(id).reminder!=null||cancelled.get(id).notes.size()!=1)throw new AssertionError("cancel no false completed work");
        if(fromV2.get(id).latestMileage()!=null||migrated.get(id).latestMileage()!=null)throw new AssertionError("legacy mileage must be unknown");
        try{planned.recordMileage(id,100,123456789L,true);throw new AssertionError("first reading cannot be correction");}catch(IllegalArgumentException expected){}
        WorldRegistry withMileage=planned.recordMileage(id,123456L,123456790L,false);
        if(planned.get(id).latestMileage()!=null||withMileage.get(id).latestMileage().km!=123456L)throw new AssertionError("local immutable mileage");
        WorldRegistry corrected=withMileage.recordMileage(id,123000L,123456791L,true);
        if(corrected.get(id).mileage.size()!=2||!corrected.get(id).latestMileage().correction)throw new AssertionError("correction retains history");
        String badFirst=corrected.encode().replaceFirst("\"correction\":false","\"correction\":true");
        try{WorldRegistry.decode(badFirst);throw new AssertionError("invalid first correction");}catch(org.json.JSONException expected){}
        WorldRegistry mileageRestored=WorldRegistry.decode(corrected.encode());
        if(mileageRestored.get(id).latestMileage().km!=123000L||mileageRestored.get(id).notes.size()!=1||mileageRestored.get(id).reminder==null)throw new AssertionError("mileage roundtrip preserves maintenance");
        if(mileageRestored.edit(id,"New","detail").completeReminder(id,123456792L).get(id).mileage.size()!=2)throw new AssertionError("other mutations preserve readings");
        try{withMileage.recordMileage(id,1,123456791L,false);throw new AssertionError("decrease without confirmation");}catch(IllegalArgumentException expected){}
        try{withMileage.recordMileage(id,123457,123456789L,false);throw new AssertionError("stale timestamp");}catch(IllegalArgumentException expected){}
        try{withMileage.recordMileage(r.items.get(1).id,100,123456793L,false);throw new AssertionError("mileage for house");}catch(IllegalArgumentException expected){}
        try{withMileage.recordMileage(id,-1,123456793L,false);throw new AssertionError("negative mileage");}catch(IllegalArgumentException expected){}
        WorldSummary due=WorldSummary.of(mileageRestored,"garage",java.time.LocalDate.parse("2027-01-20"));
        if(due.objects!=1||due.due!=1||due.planned!=0||due.inWork!=null)throw new AssertionError("known counts, unknown live work");
        WorldSummary home=WorldSummary.of(mileageRestored,"home",java.time.LocalDate.parse("2027-01-20"));if(home.objects!=1||home.withoutReminder!=1||home.due!=0)throw new AssertionError("category isolated");
        System.out.println("WorldRegistry, mileage and summary PASS");
        WorldRegistry guarded=again.resolveReminder(id,again.get(id).reminder,true,123456790L);
        if(guarded.get(id).reminder!=null||guarded.get(id).notes.size()!=again.get(id).notes.size()+1)throw new AssertionError("guarded complete");
        try{guarded.resolveReminder(id,again.get(id).reminder,true,123456791L);throw new AssertionError("duplicate completion");}catch(IllegalStateException expected){}
        WorldRegistry changedReminder=again.reminder(id,"Другой срок","2027-01-21");
        try{changedReminder.resolveReminder(id,again.get(id).reminder,false,123456791L);throw new AssertionError("stale reminder");}catch(IllegalStateException expected){}
        if(changedReminder.get(id).reminder==null)throw new AssertionError("stale reminder modified");
        WorldRegistry history=WorldRegistry.empty().add("garage","CI", "");String car=history.items.get(0).id;
        for(int n=0;n<WorldRegistry.MAX_READINGS;n++)history=history.recordMileage(car,n,n+1L,false);
        int k=WorldRegistry.MAX_READINGS-1;
        for(int p=0;p<9;p++)for(WorldRegistry.Mileage m:WorldRegistry.mileageWindow(history.get(car),p))
            if(m.km!=k--)throw new AssertionError("history page sequence");
        if(k!=-1||WorldRegistry.mileageWindow(history.get(car),Integer.MAX_VALUE).size()!=8||
            WorldRegistry.mileageWindow(history.get(car),Integer.MIN_VALUE).get(0).km!=199)throw new AssertionError("history page coverage");
    }
}
