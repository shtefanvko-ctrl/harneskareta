package org.microcore.genesis.lab;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.SharedPreferences;
import android.view.View;
import android.widget.*;
import android.text.InputFilter;
import static org.microcore.genesis.lab.HomeStyle.*;

/** The central content only; the main shell remains attached. */
final class WorldPane {
    final Activity host;
    final String category;
    String selected;
    private final Runnable exit;
    private final SharedPreferences prefs;
    private WorldRegistry registry;
    private LinearLayout content;
    private ScrollView scroll;
    private boolean invalid;
    WorldPane(Activity a,String category,String object,Runnable exit){
        this.host=a;this.category=WorldRegistry.validCategory(category)?category:"garage";this.selected=object;this.exit=exit;
        prefs=a.getSharedPreferences("private_world_v1",Activity.MODE_PRIVATE);
        try{registry=WorldRegistry.decode(prefs.getString("registry",null));}
        catch(Exception error){invalid=true;registry=WorldRegistry.empty();}
    }
    private String title(){return "garage".equals(category)?"Мой гараж":"home".equals(category)?"Мой дом":"Мои устройства";}
    private String icon(){return "garage".equals(category)?"car":"home".equals(category)?"house":"chip";}
    View create(){
        scroll=new ScrollView(host);scroll.setFillViewport(true);scroll.setBackgroundColor(BACK);
        content=new LinearLayout(host);content.setOrientation(LinearLayout.VERTICAL);pad(content,16,8);scroll.addView(content);
        render();return scroll;
    }
    boolean back(){if(selected==null)return false;selected=null;render();return true;}
    private TextView action(String caption,Runnable run){
        TextView t=label(host,caption,15,ACCENT,true);pad(t,14,12);t.setMinHeight(dp(host,48));surface(t,TINT,16,0,true);
        t.setGravity(android.view.Gravity.CENTER);t.setFocusable(true);t.setOnClickListener(v->run.run());return t;
    }
    private void render(){
        content.removeAllViews();WorldRegistry.Item item=registry.get(selected);
        if(item==null||!category.equals(item.category)){selected=null;item=null;}
        add(content,sectionHeader(host,title(),item==null?"Личные объекты":"Объект и обслуживание",()->{if(!back())exit.run();}),0);
        if(invalid){add(content,label(host,"Не удалось прочитать сохранённые данные. Они не изменены.",14,WARNING,true),12);return;}
        if(item==null){
            add(content,action("+ Добавить объект",()->edit(false)),10);
            int n=0;for(WorldRegistry.Item o:registry.items)if(category.equals(o.category)){n++;
                LinearLayout row=new LinearLayout(host);row.setGravity(android.view.Gravity.CENTER_VERTICAL);pad(row,12,10);surface(row,PAPER,16,BORDER,true);
                row.addView(new HomeStyle.Icon(host,icon(),BRAND),new LinearLayout.LayoutParams(dp(host,30),dp(host,30)));
                LinearLayout labels=new LinearLayout(host);labels.setOrientation(LinearLayout.VERTICAL);pad(labels,10,2);
                add(labels,label(host,o.title,16,INK,true),0);if(!o.detail.isEmpty())add(labels,label(host,o.detail,13,MUTED,false),3);
                row.addView(labels,new LinearLayout.LayoutParams(0,-2,1));row.setFocusable(true);row.setOnClickListener(v->{selected=o.id;render();});add(content,row,8);
            }
            if(n==0)add(content,label(host,"Пока нет объектов. Добавьте свой первый объект.",14,MUTED,false),12);
        }else{
            add(content,label(host,item.title,21,INK,true),12);if(!item.detail.isEmpty())add(content,label(host,item.detail,14,MUTED,false),6);
            add(content,label(host,"История обслуживания и ремонта",17,INK,true),16);
            add(content,action("+ Добавить запись",()->edit(true)),8);
            if(item.notes.isEmpty())add(content,label(host,"История ещё пуста.",14,MUTED,false),8);
            for(int i=item.notes.size()-1;i>=0;i--){TextView note=label(host,item.notes.get(i),14,INK,false);pad(note,12,10);surface(note,PAPER,12,BORDER,false);add(content,note,8);}
            add(content,label(host,"Личные записи на устройстве. Не являются подтверждёнными заказами.",12,MUTED,false),12);
        }
        scroll.post(()->scroll.scrollTo(0,0));
    }
    private void edit(boolean note){
        LinearLayout form=new LinearLayout(host);form.setOrientation(LinearLayout.VERTICAL);pad(form,20,6);
        EditText name=new EditText(host);name.setHint(note?"Что сделано, когда":"Название объекта");name.setFilters(new InputFilter[]{new InputFilter.LengthFilter(note?240:80)});form.addView(name);
        EditText detail=new EditText(host);detail.setHint("Модель, адрес или описание (необязательно)");detail.setFilters(new InputFilter[]{new InputFilter.LengthFilter(240)});if(!note)form.addView(detail);
        AlertDialog dialog=new AlertDialog.Builder(host).setTitle(note?"Запись обслуживания":"Добавить объект").setView(form).setPositiveButton("Сохранить",null).setNegativeButton("Отмена",null).create();
        dialog.setOnShowListener(d->dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            try{
                WorldRegistry next=note?registry.note(selected,name.getText().toString()):registry.add(category,name.getText().toString(),detail.getText().toString());
                if(!prefs.edit().putString("registry",next.encode()).commit())throw new IllegalStateException("Не удалось сохранить");
                registry=next;dialog.dismiss();render();
            }catch(Exception error){name.setError("Не удалось сохранить. Проверьте текст и свободное место.");}
        }));dialog.show();
    }
}
