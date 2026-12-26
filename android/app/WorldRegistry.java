package org.microcore.genesis.lab;

import org.json.*;
import java.util.*;

/** Local private property and maintenance notes, with stable IDs and bounded records. */
final class WorldRegistry {
    static final int MAX_OBJECTS=100, MAX_NOTES=200, MAX_READINGS=200;
    static final long MAX_KM=10_000_000L;
    static final class Mileage {
        final long km,recordedAt;final boolean correction;
        Mileage(long km,long recordedAt,boolean correction){this.km=km;this.recordedAt=recordedAt;this.correction=correction;}
    }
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
        final List<Note> notes;final Reminder reminder;final List<Mileage> mileage;
        Item(String id,String category,String title,String detail,List<Note> notes){
            this(id,category,title,detail,notes,null);
        }
        Item(String id,String category,String title,String detail,List<Note> notes,Reminder reminder){
            this(id,category,title,detail,notes,reminder,Collections.emptyList());
        }
        Item(String id,String category,String title,String detail,List<Note> notes,Reminder reminder,List<Mileage> mileage){
            this.id=id;this.category=category;this.title=title;this.detail=detail;this.notes=Collections.unmodifiableList(new ArrayList<>(notes));this.reminder=reminder;this.mileage=Collections.unmodifiableList(new ArrayList<>(mileage));
        }
        Mileage latestMileage(){return mileage.isEmpty()?null:mileage.get(mileage.size()-1);}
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
        next.set(next.indexOf(existing),new Item(existing.id,existing.category,clean(title,80,true),clean(detail,240,false),existing.notes,existing.reminder,existing.mileage));
        return new WorldRegistry(next);
    }
    WorldRegistry note(String id,String text,long recordedAt){
        if(recordedAt<=0)throw new IllegalArgumentException("Некорректная дата записи");
        Item existing=get(id);if(existing==null||existing.notes.size()>=MAX_NOTES)throw new IllegalArgumentException("Объект не найден или история заполнена");
        List<Item> next=new ArrayList<>(items);List<Note> notes=new ArrayList<>(existing.notes);notes.add(new Note(clean(text,240,true),recordedAt));
        next.set(next.indexOf(existing),new Item(existing.id,existing.category,existing.title,existing.detail,notes,existing.reminder,existing.mileage));
        return new WorldRegistry(next);
    }
    private static String cleanDay(String raw){
        try{java.time.LocalDate date=java.time.LocalDate.parse(raw);if(date.getYear()<1970||date.getYear()>2100||!date.toString().equals(raw))throw new IllegalArgumentException("Некорректная дата");return raw;}
        catch(java.time.DateTimeException|NullPointerException e){throw new IllegalArgumentException("Некорректная дата");}
    }
    WorldRegistry reminder(String id,String text,String day){
        Item existing=get(id);if(existing==null)throw new IllegalArgumentException("Объект не найден");
        List<Item> next=new ArrayList<>(items);next.set(next.indexOf(existing),new Item(existing.id,existing.category,existing.title,existing.detail,existing.notes,new Reminder(clean(text,160,true),cleanDay(day)),existing.mileage));return new WorldRegistry(next);
    }
    WorldRegistry clearReminder(String id){
        Item existing=get(id);if(existing==null)throw new IllegalArgumentException("Объект не найден");
        List<Item> next=new ArrayList<>(items);next.set(next.indexOf(existing),new Item(existing.id,existing.category,existing.title,existing.detail,existing.notes,null,existing.mileage));return new WorldRegistry(next);
    }
    WorldRegistry completeReminder(String id,long time){
        Item existing=get(id);if(existing==null||existing.reminder==null)throw new IllegalArgumentException("Напоминание не найдено");
        return note(id,"Отмечено владельцем: "+existing.reminder.text,time).clearReminder(id);
    }
    /** Apply only to the reminder displayed at confirmation, not a changed one. */
    WorldRegistry resolveReminder(String id,Reminder expected,boolean complete,long time){
        Item item=get(id);
        if(item==null||item.reminder==null||expected==null
                ||!item.reminder.text.equals(expected.text)||!item.reminder.day.equals(expected.day))
            throw new IllegalStateException("Reminder changed");
        return complete?completeReminder(id,time):clearReminder(id);
    }
    static final int MILEAGE_PAGE=24;
    /** Newest-first read-only slice; no records are changed or silently omitted. */
    static List<Mileage> mileageWindow(Item item,int requestedPage){
        int n=item.mileage.size(),last=Math.max(0,(n-1)/MILEAGE_PAGE);
        int start=Math.max(0,Math.min(last,requestedPage))*MILEAGE_PAGE;
        List<Mileage> out=new ArrayList<>();
        for(int i=start;i<Math.min(n,start+MILEAGE_PAGE);i++)out.add(item.mileage.get(n-1-i));
        return Collections.unmodifiableList(out);
    }
    WorldRegistry recordMileage(String id,long km,long recordedAt,boolean correction){
        Item existing=get(id);if(existing==null||!"garage".equals(existing.category))throw new IllegalArgumentException("Автомобиль не найден");
        if(existing.mileage.size()>=MAX_READINGS||km<0||km>MAX_KM||recordedAt<=0)throw new IllegalArgumentException("Проверьте пробег и дату");
        Mileage previous=existing.latestMileage();if((previous==null&&correction)||(previous!=null&&(recordedAt<=previous.recordedAt||(km<previous.km&&!correction))))throw new IllegalArgumentException("Проверьте предыдущий пробег и дату");
        List<Mileage> readings=new ArrayList<>(existing.mileage);readings.add(new Mileage(km,recordedAt,correction));List<Item> next=new ArrayList<>(items);
        next.set(next.indexOf(existing),new Item(existing.id,existing.category,existing.title,existing.detail,existing.notes,existing.reminder,readings));return new WorldRegistry(next);
    }
    private static long exactLong(JSONObject row,String key)throws JSONException{
        Object raw=row.get(key);if(!(raw instanceof Integer)&&!(raw instanceof Long))throw new JSONException("Invalid mileage integer");return ((Number)raw).longValue();
    }
    String encode() throws JSONException {
        JSONObject root=new JSONObject();root.put("version",4);JSONArray arr=new JSONArray();
        for(Item i:items){JSONObject row=new JSONObject();row.put("id",i.id);row.put("category",i.category);row.put("title",i.title);row.put("detail",i.detail);
            JSONArray notes=new JSONArray();for(Note n:i.notes){JSONObject entry=new JSONObject();entry.put("text",n.text);entry.put("recordedAt",n.recordedAt);notes.put(entry);}row.put("notes",notes);if(i.reminder!=null){JSONObject reminder=new JSONObject();reminder.put("text",i.reminder.text);reminder.put("day",i.reminder.day);row.put("reminder",reminder);}if(!i.mileage.isEmpty()){JSONArray readings=new JSONArray();for(Mileage m:i.mileage){JSONObject entry=new JSONObject();entry.put("km",m.km);entry.put("recordedAt",m.recordedAt);entry.put("correction",m.correction);readings.put(entry);}row.put("mileage",readings);}arr.put(row);}
        root.put("items",arr);return root.toString();
    }
    static WorldRegistry decode(String json) throws JSONException {
        if(json==null)return empty();
        JSONObject root=new JSONObject(json);int version=root.getInt("version");if(version!=1&&version!=2&&version!=3&&version!=4)throw new JSONException("Unknown registry version");
        JSONArray arr=root.getJSONArray("items");if(arr.length()>MAX_OBJECTS)throw new JSONException("Too many objects");
        List<Item> items=new ArrayList<>();Set<String> ids=new HashSet<>();
        for(int j=0;j<arr.length();j++){JSONObject r=arr.getJSONObject(j);String id=r.getString("id"),category=r.getString("category");
            try{if(!UUID.fromString(id).toString().equals(id)||!ids.add(id)||!validCategory(category))throw new IllegalArgumentException("Invalid ID/category");
                JSONArray raw=r.getJSONArray("notes");if(raw.length()>MAX_NOTES)throw new JSONException("Too many notes");
                List<Note> notes=new ArrayList<>();for(int k=0;k<raw.length();k++){
                    if(version==1)notes.add(new Note(clean(raw.getString(k),240,true),0));
                    else{JSONObject entry=raw.getJSONObject(k);long recorded=entry.getLong("recordedAt");if(recorded<0)throw new JSONException("Invalid date");notes.add(new Note(clean(entry.getString("text"),240,true),recorded));}
                }
                Reminder reminder=null;if(version>=3&&r.has("reminder")){JSONObject rr=r.getJSONObject("reminder");reminder=new Reminder(clean(rr.getString("text"),160,true),cleanDay(rr.getString("day")));}
                List<Mileage> mileage=new ArrayList<>();
                if(version==4&&r.has("mileage")){JSONArray readings=r.getJSONArray("mileage");if(!"garage".equals(category)||readings.length()>MAX_READINGS)throw new JSONException("Invalid mileage list");
                    Mileage prior=null;for(int k=0;k<readings.length();k++){JSONObject m=readings.getJSONObject(k);long km=exactLong(m,"km"),at=exactLong(m,"recordedAt");Object flag=m.get("correction");if(!(flag instanceof Boolean))throw new JSONException("Invalid correction flag");boolean correction=(Boolean)flag;
                        if(km<0||km>MAX_KM||at<=0||(prior==null&&correction)||(prior!=null&&(at<=prior.recordedAt||(km<prior.km&&!correction))))throw new JSONException("Invalid mileage history");prior=new Mileage(km,at,correction);mileage.add(prior);}}
                items.add(new Item(id,category,clean(r.getString("title"),80,true),clean(r.getString("detail"),240,false),notes,reminder,mileage));
            }catch(IllegalArgumentException e){throw new JSONException("Invalid registry object");}
        }return new WorldRegistry(items);
    }
}
