package org.microcore.genesis.lab;

import android.app.Activity;
import android.app.Dialog;
import android.content.SharedPreferences;
import android.view.View;
import android.widget.*;
import android.text.InputFilter;
import java.util.List;
import java.util.ArrayList;
import static org.microcore.genesis.lab.HomeStyle.*;

/** The central content only; the main shell remains attached. */
final class WorldPane {
    final Activity host;
    final String category;
    String selected;
    private final Runnable exit;
    private final java.util.function.Consumer<WorldRegistry.Item> reference;
    private final SharedPreferences prefs;
    private WorldRegistry registry;
    private LinearLayout content;
    private ScrollView scroll;
    private int listScroll,requestedScroll=-1;
    private final WorldViewportState.Epoch viewportEpoch=new WorldViewportState.Epoch();
    private boolean invalid;
    private KaretaModal vehicleChoice;
    private KaretaFormDialog formDialog;
    WorldPane(Activity a,String category,String object,Runnable exit,java.util.function.Consumer<WorldRegistry.Item> reference){
        this.host=a;this.category=WorldRegistry.validCategory(category)?category:"garage";this.selected=object;this.exit=exit;this.reference=reference;
        prefs=a.getSharedPreferences("private_world_v1",Activity.MODE_PRIVATE);
        try{registry=WorldRegistry.decode(prefs.getString("registry",null));}
        catch(Exception error){invalid=true;registry=WorldRegistry.empty();}
    }
    private String title(){return "garage".equals(category)?"Мой гараж":"home".equals(category)?"Мой дом":"Мои устройства";}
    private String objectName(){return "garage".equals(category)?"автомобиль":"home".equals(category)?"объект дома":"устройство";}
    private String objectHint(){return "garage".equals(category)?"Марка, модель":"home".equals(category)?"Дом, квартира или оборудование":"Название и модель";}
    private String detailHint(){return "garage".equals(category)?"Год, пробег, особенности (необязательно)":"home".equals(category)?"Помещение, описание (необязательно)":"Производитель, модель, примечание (необязательно)";}
    private String icon(){return "garage".equals(category)?"car":"home".equals(category)?"house":"chip";}
    View create(){
        scroll=new ScrollView(host);scroll.setFillViewport(true);scroll.setBackgroundColor(ThemeStore.background(scroll.getContext(),BACK));
        content=new LinearLayout(host);content.setOrientation(LinearLayout.VERTICAL);pad(content,16,8);scroll.addView(content);
        renderAt(0);return scroll;
    }
    View view(){return scroll;}
    void dismissVehicleChoice(){if(vehicleChoice!=null)vehicleChoice.dismiss();if(formDialog!=null)formDialog.dismiss();}
    private int viewportY(){return requestedScroll>=0?requestedScroll:scroll==null?0:scroll.getScrollY();}
    WorldViewportState viewportState(){return new WorldViewportState(category,selected,viewportY(),selected==null?viewportY():listScroll);}
    void restoreViewport(WorldViewportState state){
        if(state==null)return;
        listScroll=state.listFor(category);
        scheduleScroll(state.currentFor(category,selected));
    }
    private void scheduleScroll(int y){
        if(scroll==null)return;
        int ticket=viewportEpoch.advance();
        final ScrollView view=scroll;final String expected=selected;
        requestedScroll=Math.max(0,y);
        android.view.ViewTreeObserver.OnGlobalLayoutListener listener=new android.view.ViewTreeObserver.OnGlobalLayoutListener(){
            private boolean finished;
            @Override public void onGlobalLayout(){
                if(finished)return;
                boolean stale=!viewportEpoch.current(ticket)||view!=scroll||!java.util.Objects.equals(expected,selected)||host.isDestroyed();
                if(!stale&&(!view.isShown()||view.getHeight()<=0||view.isLayoutRequested()))return;
                finished=true;
                if(view.getViewTreeObserver().isAlive())view.getViewTreeObserver().removeOnGlobalLayoutListener(this);
                if(!stale){view.scrollTo(0,requestedScroll);requestedScroll=-1;}
            }
        };
        view.getViewTreeObserver().addOnGlobalLayoutListener(listener);
        view.post(listener::onGlobalLayout);
    }
    boolean back(){if(selected==null)return false;selected=null;renderAt(listScroll);return true;}
    private TextView action(String caption,Runnable run){
        TextView t=label(host,caption,15,ACCENT,true);pad(t,14,12);t.setMinHeight(dp(host,48));DashboardSurface.badge(t,16,true);
        t.setGravity(android.view.Gravity.CENTER);t.setFocusable(true);t.setOnClickListener(v->run.run());return t;
    }
    private void render(){renderAt(0);}
    private void renderAt(int target){
        content.removeAllViews();WorldRegistry.Item item=registry.get(selected);
        if(item==null||!category.equals(item.category)){if(selected!=null)target=0;selected=null;item=null;}
        add(content,sectionHeader(host,title(),item==null?"Личные объекты":"Объект и обслуживание",()->{if(!back())exit.run();}),0);
        if(invalid){add(content,label(host,"Не удалось прочитать сохранённые данные. Они не изменены.",14,WARNING,true),12);scheduleScroll(0);return;}
        if(item==null){
            add(content,summaryRow(WorldSummary.of(registry,category,java.time.LocalDate.now())),8);
            add(content,action("+ Добавить "+objectName(),()->edit(false)),10);
            if("garage".equals(category)){
                add(content,action("Диагностика ELM327 · выбрать автомобиль",this::garageDiagnostics),8);
                add(content,action("Стенд катушек ESP32 · Wi-Fi",()->host.startActivity(new android.content.Intent(host,IgnitionPreviewActivity.class))),8);
            }
            int n=0;for(WorldRegistry.Item o:registry.items)if(category.equals(o.category)){n++;
                LinearLayout row=new LinearLayout(host);row.setGravity(android.view.Gravity.CENTER_VERTICAL);pad(row,12,10);DashboardSurface.card(row,16,true);
                row.addView(new HomeStyle.Icon(host,icon(),BRAND),new LinearLayout.LayoutParams(dp(host,30),dp(host,30)));
                LinearLayout labels=new LinearLayout(host);labels.setOrientation(LinearLayout.VERTICAL);pad(labels,10,2);
                add(labels,label(host,o.title,16,INK,true),0);if(!o.detail.isEmpty())add(labels,label(host,o.detail,13,MUTED,false),3);if(o.reminder!=null)add(labels,label(host,o.reminder.status(java.time.LocalDate.now())+" · "+o.reminder.day,12,ACCENT,true),3);
                row.addView(labels,new LinearLayout.LayoutParams(0,-2,1));row.setFocusable(true);row.setOnClickListener(v->{listScroll=viewportY();selected=o.id;renderAt(0);});add(content,row,8);
            }
            if(n==0)add(content,label(host,"Здесь будут ваши личные объекты и их история. Добавьте "+objectName()+".",14,MUTED,false),12);
        }else{
            add(content,label(host,item.title,21,INK,true),12);if(!item.detail.isEmpty())add(content,label(host,item.detail,14,MUTED,false),6);
            add(content,action("Редактировать объект",()->editObject()),8);
            final WorldRegistry.Item current=item;
            if("garage".equals(category)){
                add(content,mileageCard(current),8);
                if(!current.mileage.isEmpty())add(content,action("История пробега · "+current.mileage.size(),()->showMileageHistory(current)),6);
                add(content,action("Диагностика ELM327",()->{android.content.Intent i=new android.content.Intent(host,ObdActivity.class);i.putExtra("car_id",current.id);host.startActivity(i);}),8);
                add(content,action("Справочник автомобиля (офлайн)",()->reference.accept(current)),8);
            }
            else if("devices".equals(category))add(content,action("Опыт ремонтов (офлайн)",()->reference.accept(current)),8);
            add(content,label(host,"Следующее обслуживание",17,INK,true),16);
            if(item.reminder==null)add(content,action("+ Назначить напоминание",()->editReminder(current)),6);
            else{
                add(content,label(host,item.reminder.text+" · "+item.reminder.day+" · "+item.reminder.status(java.time.LocalDate.now()),14,INK,true),6);
                add(content,action("Изменить напоминание",()->editReminder(current)),4);
                add(content,action("Отметить выполненным",()->confirmReminder(current,true)),4);
                add(content,action("Убрать напоминание",()->confirmReminder(current,false)),4);
            }
            add(content,label(host,"Напоминания видны в приложении; фоновая доставка пока не включена.",12,MUTED,false),5);
            add(content,label(host,"История обслуживания и ремонта",17,INK,true),16);
            add(content,action("+ Добавить запись",()->edit(true)),8);
            if(item.notes.isEmpty())add(content,label(host,"История ещё пуста.",14,MUTED,false),8);
            for(int i=item.notes.size()-1;i>=0;i--){WorldRegistry.Note note=item.notes.get(i);
                LinearLayout entry=new LinearLayout(host);entry.setOrientation(LinearLayout.VERTICAL);pad(entry,12,10);DashboardSurface.card(entry,12,false);
                String stamp=note.recordedAt==0?"Дата записи неизвестна":"Записано "+java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.SHORT,java.text.DateFormat.SHORT).format(new java.util.Date(note.recordedAt));
                add(entry,label(host,stamp,12,MUTED,false),0);add(entry,label(host,note.text,14,INK,false),4);add(content,entry,8);}
            add(content,label(host,"Личные записи на устройстве. Не являются подтверждёнными заказами.",12,MUTED,false),12);
        }
        scheduleScroll(target);
    }
    private View summaryRow(WorldSummary s){
        LinearLayout row=new LinearLayout(host);row.setGravity(android.view.Gravity.CENTER);row.setClipChildren(false);
        String objectLabel="garage".equals(category)?"Автомобили":"home".equals(category)?"Объекты":"Устройства";
        String[] names={objectLabel,"garage".equals(category)?"ТО сейчас":"Обслуживание","В работе"};String[] values={Integer.toString(s.objects),Integer.toString(s.due),"—"};String[] icons={icon(),"activity","orders"};
        for(int i=0;i<3;i++){LinearLayout tile=new LinearLayout(host);tile.setOrientation(LinearLayout.VERTICAL);tile.setGravity(android.view.Gravity.CENTER);pad(tile,5,9);DashboardSurface.card(tile,16,false);
            tile.addView(new HomeStyle.Icon(host,icons[i],i==1&&s.due>0?WARNING:BRAND),new LinearLayout.LayoutParams(dp(host,24),dp(host,24)));
            TextView value=label(host,values[i],22,i==1&&s.due>0?WARNING:INK,true);value.setGravity(android.view.Gravity.CENTER);add(tile,value,2);
            TextView caption=label(host,names[i],12,MUTED,false);caption.setGravity(android.view.Gravity.CENTER);add(tile,caption,2);
            tile.setContentDescription(names[i]+": "+(i==2?"нет подтверждённых данных":values[i]));LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1);if(i>0)lp.leftMargin=dp(host,6);row.addView(tile,lp);
        }return row;
    }
    private View mileageCard(WorldRegistry.Item item){
        LinearLayout row=new LinearLayout(host);row.setGravity(android.view.Gravity.CENTER_VERTICAL);pad(row,12,10);DashboardSurface.card(row,16,true);
        row.addView(new HomeStyle.Icon(host,"activity",BRAND),new LinearLayout.LayoutParams(dp(host,32),dp(host,32)));
        LinearLayout labels=new LinearLayout(host);labels.setOrientation(LinearLayout.VERTICAL);pad(labels,10,2);WorldRegistry.Mileage reading=item.latestMileage();
        String title=reading==null?"Пробег не указан":java.text.NumberFormat.getIntegerInstance().format(reading.km)+" км";
        String subtitle=reading==null?"Ввести пробег":java.time.Instant.ofEpochMilli(reading.recordedAt).atZone(java.time.ZoneId.systemDefault()).toLocalDate()+" · Введено владельцем";
        add(labels,label(host,title,18,INK,true),0);add(labels,label(host,subtitle,12,MUTED,false),3);row.addView(labels,new LinearLayout.LayoutParams(0,-2,1));row.addView(new HomeStyle.Icon(host,"chevron",ACCENT),new LinearLayout.LayoutParams(dp(host,25),dp(host,25)));
        row.setContentDescription(title+". "+subtitle+". Изменить показание");row.setFocusable(true);row.setOnClickListener(v->editMileage(item.id));return row;
    }
    private KaretaModal worldModal(){
        if(vehicleChoice==null)vehicleChoice=new KaretaModal(host);
        return vehicleChoice;
    }
    private void showMileageHistory(WorldRegistry.Item item){showMileagePage(item,0);}
    private void showMileagePage(WorldRegistry.Item item,int requestedPage){
        List<WorldRegistry.Mileage> page=WorldRegistry.mileageWindow(item,requestedPage);
        int total=item.mileage.size(),last=Math.max(0,(total-1)/WorldRegistry.MILEAGE_PAGE);
        int index=Math.max(0,Math.min(last,requestedPage));
        List<KaretaModal.Action> rows=new ArrayList<>();
        if(index>0)rows.add(new KaretaModal.Action("chevron","Предыдущая страница","",()->showMileagePage(item,index-1)));
        for(WorldRegistry.Mileage m:page){
            String date=java.time.Instant.ofEpochMilli(m.recordedAt).atZone(java.time.ZoneId.systemDefault()).toLocalDate().toString();
            rows.add(new KaretaModal.Action("activity",java.text.NumberFormat.getIntegerInstance().format(m.km)+" км",date+(m.correction?" · Исправление":" · Владелец"),null));
        }
        if(index<last)rows.add(new KaretaModal.Action("chevron","Следующая страница","",()->showMileagePage(item,index+1)));
        worldModal().show("activity","История пробега","Личные показания · "+total+(last>0?" · Страница "+(index+1)+" из "+(last+1):""),rows.toArray(new KaretaModal.Action[0]));
    }
    private void confirmReminder(WorldRegistry.Item item,boolean done){
        if(item.reminder==null)return;
        worldModal().show(done?"activity":"orders",done?"Отметить обслуживание?":"Убрать напоминание?",
            item.reminder.text+" · "+item.reminder.day,
            new KaretaModal.Action(done?"orders":"activity",done?"Отметить":"Убрать",
                done?"Добавить личную запись, без подтверждения мастера":"Убрать только напоминание",()->saveReminderChange(item,done)));
    }
    private KaretaFormDialog beginForm(String icon,String title,LinearLayout form){
        if(host.isFinishing()||host.isDestroyed()||(formDialog!=null&&formDialog.isShowing()))return null;
        KaretaFormDialog opened=new KaretaFormDialog(host,icon,title,form);formDialog=opened;
        opened.setOnDismissListener(d->{if(formDialog==opened)formDialog=null;});return opened;
    }
    private void editMileage(String id){
        WorldRegistry.Item item=registry.get(id);if(item==null)return;
        LinearLayout form=new LinearLayout(host);form.setOrientation(LinearLayout.VERTICAL);pad(form,20,6);
        EditText value=new EditText(host);value.setHint("Пробег, км");value.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);value.setFilters(new InputFilter[]{new InputFilter.LengthFilter(8)});form.addView(value);
        WorldRegistry.Mileage previous=item.latestMileage();if(previous!=null)add(form,label(host,"Последнее показание: "+previous.km+" км",13,MUTED,false),6);
        KaretaFormDialog dialog=beginForm("activity","Текущий пробег",form);if(dialog==null)return;
        dialog.onSave(()->{try{long km=Long.parseLong(value.getText().toString().trim());if(km<0||km>WorldRegistry.MAX_KM)throw new IllegalArgumentException();long expected=previous==null?0:previous.recordedAt;
            if(previous!=null&&km<previous.km)worldModal().show("activity","Пробег стал меньше","Это исправление или замена одометра? Прежнее показание сохранится.",
                new KaretaModal.Action("orders","Подтвердить","Записать исправление",()->{if(dialog.isShowing())saveMileage(id,km,expected,true,dialog,value);}));
            else saveMileage(id,km,expected,false,dialog,value);
        }catch(Exception error){value.setError("Введите целое число от 0 до "+WorldRegistry.MAX_KM);}});dialog.show();
    }
    private void saveMileage(String id,long km,long expected,boolean correction,Dialog dialog,EditText value){
        try{WorldRegistry latest=WorldRegistry.decode(prefs.getString("registry",null));WorldRegistry.Item item=latest.get(id);if(item==null)throw new IllegalStateException();WorldRegistry.Mileage prior=item.latestMileage();if((prior==null?0:prior.recordedAt)!=expected)throw new IllegalStateException();WorldRegistry next=latest.recordMileage(id,km,System.currentTimeMillis(),correction);
            if(!prefs.edit().putString("registry",next.encode()).commit())throw new IllegalStateException();registry=next;dialog.dismiss();render();
        }catch(Exception error){value.setError("Не сохранено. Проверьте показание и обновите карточку.");}
    }
    void garageDiagnostics(){
        if(invalid){android.widget.Toast.makeText(host,"Гараж недоступен. Данные не изменены.",android.widget.Toast.LENGTH_SHORT).show();return;}
        java.util.ArrayList<WorldRegistry.Item> cars=new java.util.ArrayList<>();
        for(WorldRegistry.Item item:registry.items)if("garage".equals(item.category))cars.add(item);
        if(vehicleChoice==null)vehicleChoice=new KaretaModal(host);
        if(cars.isEmpty()){
            vehicleChoice.show("car","Для диагностики нужен автомобиль","Добавьте машину в гараж, чтобы отчёт хранился в её истории.",
                new KaretaModal.Action("car","Добавить","Новый автомобиль",()->edit(false)));return;
        }
        if(cars.size()==1){openDiagnostics(cars.get(0));return;}
        KaretaModal.Action[] options=new KaretaModal.Action[cars.size()];
        for(int i=0;i<cars.size();i++){WorldRegistry.Item car=cars.get(i);
            options[i]=new KaretaModal.Action("car",car.title,car.detail,()->openDiagnostics(car));}
        vehicleChoice.show("car","Выберите автомобиль","",options);
    }
    private void openDiagnostics(WorldRegistry.Item car){
        android.content.Intent i=new android.content.Intent(host,ObdActivity.class);i.putExtra("car_id",car.id);host.startActivity(i);
    }
    private void editReminder(WorldRegistry.Item item){
        LinearLayout form=new LinearLayout(host);form.setOrientation(LinearLayout.VERTICAL);pad(form,20,6);
        EditText text=new EditText(host);text.setHint("Что необходимо сделать");text.setFilters(new InputFilter[]{new InputFilter.LengthFilter(160)});if(item.reminder!=null)text.setText(item.reminder.text);form.addView(text);
        java.time.LocalDate[] day={item.reminder==null?java.time.LocalDate.now().plusDays(1):java.time.LocalDate.parse(item.reminder.day)};
        TextView choose=action(day[0].toString()+" · выбрать дату",()->{});choose.setOnClickListener(v->new android.app.DatePickerDialog(host,(picker,y,m,d)->{day[0]=java.time.LocalDate.of(y,m+1,d);choose.setText(day[0].toString()+" · выбрать дату");},day[0].getYear(),day[0].getMonthValue()-1,day[0].getDayOfMonth()).show());form.addView(choose);
        KaretaFormDialog dialog=beginForm("orders","Напоминание об обслуживании",form);if(dialog==null)return;
        dialog.onSave(()->{try{WorldRegistry next=registry.reminder(item.id,text.getText().toString(),day[0].toString());if(!prefs.edit().putString("registry",next.encode()).commit())throw new IllegalStateException("save");registry=next;dialog.dismiss();render();}catch(Exception e){text.setError("Не удалось сохранить. Проверьте название и дату.");}});dialog.show();
    }
    private void saveReminderChange(WorldRegistry.Item item,boolean done){
        try{WorldRegistry latest=WorldRegistry.decode(prefs.getString("registry",null));
            WorldRegistry next=latest.resolveReminder(item.id,item.reminder,done,System.currentTimeMillis());if(!prefs.edit().putString("registry",next.encode()).commit())throw new IllegalStateException("save");registry=next;render();}
        catch(Exception e){Toast.makeText(host,"Не удалось сохранить. История не изменена.",Toast.LENGTH_LONG).show();}
    }
    private void editObject(){
        WorldRegistry.Item item=registry.get(selected);if(item==null)return;
        LinearLayout form=new LinearLayout(host);form.setOrientation(LinearLayout.VERTICAL);pad(form,20,6);
        EditText name=new EditText(host);name.setHint(objectHint());name.setFilters(new InputFilter[]{new InputFilter.LengthFilter(80)});name.setText(item.title);form.addView(name);
        EditText detail=new EditText(host);detail.setHint(detailHint());detail.setFilters(new InputFilter[]{new InputFilter.LengthFilter(240)});detail.setText(item.detail);form.addView(detail);
        KaretaFormDialog dialog=beginForm(icon(),"Редактировать объект",form);if(dialog==null)return;
        dialog.onSave(()->{
            try{WorldRegistry next=registry.edit(item.id,name.getText().toString(),detail.getText().toString());
                if(!prefs.edit().putString("registry",next.encode()).commit())throw new IllegalStateException("Не удалось сохранить");
                registry=next;dialog.dismiss();render();
            }catch(Exception error){name.setError("Не удалось сохранить. Проверьте текст и свободное место.");}
        });dialog.show();
    }
    private void edit(boolean note){
        LinearLayout form=new LinearLayout(host);form.setOrientation(LinearLayout.VERTICAL);pad(form,20,6);
        EditText name=new EditText(host);name.setHint(note?"Что сделано, когда":objectHint());name.setFilters(new InputFilter[]{new InputFilter.LengthFilter(note?240:80)});form.addView(name);
        EditText detail=new EditText(host);detail.setHint(detailHint());detail.setFilters(new InputFilter[]{new InputFilter.LengthFilter(240)});if(!note)form.addView(detail);
        KaretaFormDialog dialog=beginForm(note?"orders":icon(),note?"Запись обслуживания":"Добавить "+objectName(),form);if(dialog==null)return;
        dialog.onSave(()->{
            try{
                WorldRegistry next=note?registry.note(selected,name.getText().toString(),System.currentTimeMillis()):registry.add(category,name.getText().toString(),detail.getText().toString());
                if(!prefs.edit().putString("registry",next.encode()).commit())throw new IllegalStateException("Не удалось сохранить");
                registry=next;dialog.dismiss();render();
            }catch(Exception error){name.setError("Не удалось сохранить. Проверьте текст и свободное место.");}
        });dialog.show();
    }
}
