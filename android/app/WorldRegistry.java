package org.microcore.genesis.lab;

import org.json.*;
import java.util.*;

/** Local private property and maintenance notes, with stable IDs and bounded records. */
final class WorldRegistry {
    static final int MAX_OBJECTS=100, MAX_NOTES=200;
    static final class Item {
        final String id,category,title,detail;
        final List<String> notes;
        Item(String id,String category,String title,String detail,List<String> notes){
            this.id=id;this.category=category;this.title=title;this.detail=detail;
            this.notes=Collections.unmodifiableList(new ArrayList<>(notes));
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
    WorldRegistry note(String id,String text){
        Item existing=get(id);if(existing==null||existing.notes.size()>=MAX_NOTES)throw new IllegalArgumentException("Объект не найден или история заполнена");
        List<Item> next=new ArrayList<>(items);List<String> notes=new ArrayList<>(existing.notes);notes.add(clean(text,240,true));
        next.set(next.indexOf(existing),new Item(existing.id,existing.category,existing.title,existing.detail,notes));
        return new WorldRegistry(next);
    }
    String encode() throws JSONException {
        JSONObject root=new JSONObject();root.put("version",1);JSONArray arr=new JSONArray();
        for(Item i:items){JSONObject row=new JSONObject();row.put("id",i.id);row.put("category",i.category);row.put("title",i.title);row.put("detail",i.detail);
            JSONArray notes=new JSONArray();for(String n:i.notes)notes.put(n);row.put("notes",notes);arr.put(row);}
        root.put("items",arr);return root.toString();
    }
    static WorldRegistry decode(String json) throws JSONException {
        if(json==null)return empty();
        JSONObject root=new JSONObject(json);if(root.getInt("version")!=1)throw new JSONException("Unknown registry version");
        JSONArray arr=root.getJSONArray("items");if(arr.length()>MAX_OBJECTS)throw new JSONException("Too many objects");
        List<Item> items=new ArrayList<>();Set<String> ids=new HashSet<>();
        for(int j=0;j<arr.length();j++){JSONObject r=arr.getJSONObject(j);String id=r.getString("id"),category=r.getString("category");
            try{if(!UUID.fromString(id).toString().equals(id)||!ids.add(id)||!validCategory(category))throw new IllegalArgumentException("Invalid ID/category");
                JSONArray raw=r.getJSONArray("notes");if(raw.length()>MAX_NOTES)throw new JSONException("Too many notes");
                List<String> notes=new ArrayList<>();for(int k=0;k<raw.length();k++)notes.add(clean(raw.getString(k),240,true));
                items.add(new Item(id,category,clean(r.getString("title"),80,true),clean(r.getString("detail"),240,false),notes));
            }catch(IllegalArgumentException e){throw new JSONException("Invalid registry object");}
        }return new WorldRegistry(items);
    }
}
