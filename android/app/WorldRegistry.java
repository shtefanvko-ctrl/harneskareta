package org.microcore.genesis.lab;

import org.json.*;
import java.util.*;

/** Local private property and maintenance notes, with stable IDs and bounded records. */
final class WorldRegistry {
    static final int MAX_OBJECTS=100, MAX_NOTES=200;
    static final class Note {
        final String text;
        final long recordedAt;
        Note(String text,long recordedAt){this.text=text;this.recordedAt=recordedAt;}
    }
    static final class Reminder {
        final String text,day;
        Reminder(String text,String day){this.text=text;this.day=day;}
        String status(java.time.LocalDate today){int cmp=java.time.LocalDate.parse(day).compareTo(today);return cmp<0?"Просрочено":cmp==0?"Сегодня":"Предстоит";}
    }
    static final class Item {
        final String id,category,title,detail;
        final List<Note> notes;final Reminder reminder;
        Item(String id,String category,String title,String detail,List<Note> notes){
            this(id,category,title,detail,notes,null);
        }
        Item(String id,String category,String title,String detail,List<Note> notes,Reminder reminder){
            this.id=id;this.category=category;this.title=title;this.detail=detail;this.notes=Collections.unmodifiableList(new ArrayList<>(notes));this.reminder=reminder;
        }
    }
    final List<Item> items;
    private WorldRegistry(List<Item> items){this.items=Collections.unmodifiableList(new ArrayList<>(items));}
    static WorldRegistry empty(){return new WorldRegistry(Collections.emptyList());}
    static boolean validCategory(String c){return "garage".equals(c)||"home".equals(c)||"devices".equals(c);}
    private static String clean(String s,int max,boolean required){
        if(s==null)throw new IllegalArgumentException("Пустое поле");
        String v=s.trim();
        if(v.length()>max||(required&&v.isEmpty()))throw new IllegalArgumentException("Проверьте длину текста");
        return v;
    }
    Item get(String id){for(Item o:items)if(o.id.equals(id))return o;return null;}
    WorldRegistry add(String category,String title,String detail){
        if(!validCategory(category)||items.size()>=MAX_OBJECTS)throw new IllegalArgumentException("Достигнут предел объектов");
        List<Item> next=new ArrayList<>(items);next.add(new Item(UUID.randomUUID().toString(),category,clean(title,80,true),clean(detail,240,false),Collections.emptyList()));
        return new WorldRegistry(next);
    }
    WorldRegistry edit(String id,String title,String detail){
        Item existing=get(id);if(existing==null)throw new IllegalArgumentException("Объект не найден");
        List<Item> next=new ArrayList<>(items);
        next.set(next.indexOf(existing),new Item(existing.id,existing.category,clean(title,80,true),clean(detail,240,false),existing.notes,existing.reminder));
        return new WorldRegistry(next);
    }
    WorldRegistry note(String id,String text,long recordedAt){
        if(recordedAt<=0)throw new IllegalArgumentException("Некорректная дата записи");
        Item existing=get(id);if(existing==null||existing.notes.size()>=MAX_NOTES)throw new IllegalArgumentException("Объект не найден или история заполнена");
        List<Item> next=new ArrayList<>(items);List<Note> notes=new ArrayList<>(existing.notes);notes.add(new Note(clean(text,240,true),recordedAt));
        next.set(next.indexOf(existing),new Item(existing.id,existing.category,existing.title,existing.detail,notes,existing.reminder));
        return new WorldRegistry(next);
    }
    private static String cleanDay(String raw){
        try{java.time.LocalDate date=java.time.LocalDate.parse(raw);if(date.getYear()<1970||date.getYear()>2100||!date.toString().equals(raw))throw new IllegalArgumentException("Некорректная дата");return raw;}
        catch(java.time.DateTimeException|NullPointerException e){throw new IllegalArgumentException("Некорректная дата");}
    }
    WorldRegistry reminder(String id,String text,String day){
        Item existing=get(id);if(existing==null)throw new IllegalArgumentException("Объект не найден");
        List<Item> next=new ArrayList<>(items);next.set(next.indexOf(existing),new Item(existing.id,existing.category,existing.title,existing.detail,existing.notes,new Reminder(clean(text,160,true),cleanDay(day))));return new WorldRegistry(next);
    }
    WorldRegistry clearReminder(String id){
        Item existing=get(id);if(existing==null)throw new IllegalArgumentException("Объект не найден");
        List<Item> next=new ArrayList<>(items);next.set(next.indexOf(existing),new Item(existing.id,existing.category,existing.title,existing.detail,existing.notes,null));return new WorldRegistry(next);
    }
    WorldRegistry completeReminder(String id,long time){
        Item existing=get(id);if(existing==null||existing.reminder==null)throw new IllegalArgumentException("Напоминание не найдено");
        return note(id,"Отмечено владельцем: "+existing.reminder.text,time).clearReminder(id);
    }
    String encode() throws JSONException {
        JSONObject root=new JSONObject();root.put("version",3);JSONArray arr=new JSONArray();
        for(Item i:items){JSONObject row=new JSONObject();row.put("id",i.id);row.put("category",i.category);row.put("title",i.title);row.put("detail",i.detail);
            JSONArray notes=new JSONArray();for(Note n:i.notes){JSONObject entry=new JSONObject();entry.put("text",n.text);entry.put("recordedAt",n.recordedAt);notes.put(entry);}row.put("notes",notes);if(i.reminder!=null){JSONObject reminder=new JSONObject();reminder.put("text",i.reminder.text);reminder.put("day",i.reminder.day);row.put("reminder",reminder);}arr.put(row);}
        root.put("items",arr);return root.toString();
    }
    static WorldRegistry decode(String json) throws JSONException {
        if(json==null)return empty();
        JSONObject root=new JSONObject(json);int version=root.getInt("version");if(version!=1&&version!=2&&version!=3)throw new JSONException("Unknown registry version");
        JSONArray arr=root.getJSONArray("items");if(arr.length()>MAX_OBJECTS)throw new JSONException("Too many objects");
        List<Item> items=new ArrayList<>();Set<String> ids=new HashSet<>();
        for(int j=0;j<arr.length();j++){JSONObject r=arr.getJSONObject(j);String id=r.getString("id"),category=r.getString("category");
            try{if(!UUID.fromString(id).toString().equals(id)||!ids.add(id)||!validCategory(category))throw new IllegalArgumentException("Invalid ID/category");
                JSONArray raw=r.getJSONArray("notes");if(raw.length()>MAX_NOTES)throw new JSONException("Too many notes");
                List<Note> notes=new ArrayList<>();for(int k=0;k<raw.length();k++){
                    if(version==1)notes.add(new Note(clean(raw.getString(k),240,true),0));
                    else{JSONObject entry=raw.getJSONObject(k);long recorded=entry.getLong("recordedAt");if(recorded<0)throw new JSONException("Invalid date");notes.add(new Note(clean(entry.getString("text"),240,true),recorded));}
                }
                Reminder reminder=null;if(version==3&&r.has("reminder")){JSONObject rr=r.getJSONObject("reminder");reminder=new Reminder(clean(rr.getString("text"),160,true),cleanDay(rr.getString("day")));}
                items.add(new Item(id,category,clean(r.getString("title"),80,true),clean(r.getString("detail"),240,false),notes,reminder));
            }catch(IllegalArgumentException e){throw new JSONException("Invalid registry object");}
        }return new WorldRegistry(items);
    }
}
