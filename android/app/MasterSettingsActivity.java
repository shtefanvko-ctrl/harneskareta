package org.microcore.genesis.lab;

import android.app.AlertDialog;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.*;
import java.time.LocalDate;
import java.util.*;
import java.util.concurrent.*;
import static org.microcore.genesis.lab.HomeStyle.*;

/** Local-only demo drilldown. No role grant, server request, live order or provider mutation. */
public final class MasterSettingsActivity extends ThemedActivity {
    private static final String[] PHASES={"Запланировано","В работе","Пауза","Готово","Завершено"};
    private final ExecutorService io=Executors.newSingleThreadExecutor();
    private final int HOME=0, PROFESSIONS=1, CATEGORIES=2, SERVICES=3, CALENDAR=4;
    private int page=HOME, limit=ArchiveCatalog.PAGE;
    private String profession="", category="", anchor="", info="", query="";
    private LocalDate date;
    private LinearLayout root,body;
    private ScrollView scroll;
    private DemoSessionStore store;
    private DemoSessionStore.Snapshot snapshot;
    private MasterOfferCatalogScope scope;
    private boolean busy,dead;
    private int ticket;
    @Override protected void onCreate(Bundle saved){
        super.onCreate(saved);
        date=MasterCalendar.clean(LocalDate.now());
        if(saved!=null){
            page=Math.max(HOME,Math.min(CALENDAR,saved.getInt("page",HOME)));
            profession=saved.getString("profession","");category=saved.getString("category","");query=CatalogSnapshot.query(saved.getString("query",""));
            try{date=MasterCalendar.clean(LocalDate.parse(saved.getString("date","")));}catch(Exception ignored){}
        }
        store=new DemoSessionStore(getApplicationContext());
        root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);LivePalette.fill(root,BACK);
        root.setOnApplyWindowInsetsListener((v,insets)->{
            ThemeStore.protectNavigation(v,insets);
            v.setPadding(insets.getSystemWindowInsetLeft(),insets.getSystemWindowInsetTop(),
                insets.getSystemWindowInsetRight(),insets.getSystemWindowInsetBottom());
            return insets.consumeSystemWindowInsets();
        });
        setContentView(root);root.requestApplyInsets();
        load(saved!=null);
    }
    @Override protected void onSaveInstanceState(Bundle out){out.putInt("page",page);out.putString("profession",profession);out.putString("category",category);out.putString("query",query);out.putString("date",date.toString());super.onSaveInstanceState(out);}
    @Override protected void onDestroy(){dead=true;ticket++;io.shutdown();super.onDestroy();}
    private MasterOfferCatalogScope readScope()throws Exception{
        return MasterOfferCatalogScope.fromVerifiedRead(CatalogSeedReader.read(new CatalogReaderBridge(getApplicationContext())));
    }
    private void load(boolean restored){
        if(busy||dead)return;busy=true;int id=++ticket;render();
        io.execute(()->{
            String confirmed=DemoCalendarAnchorStore.initialize(getApplicationContext(),LocalDate.now(),restored);
            DemoSessionStore.Snapshot current=confirmed==null?null:store.readSnapshot(confirmed);
            MasterOfferCatalogScope next=null;try{next=readScope();}catch(Exception unavailable){}
            MasterOfferCatalogScope selected=next;
            runOnUiThread(()->{
                if(dead||id!=ticket)return;busy=false;anchor=confirmed;snapshot=current;scope=selected;
                info=current==null?"Локальная сессия недоступна. Заказы и настройки не изменены.":"";
                render();
            });
        });
    }
    private void save(MasterSettings next){
        if(busy||dead||snapshot==null||next==null)return;
        DemoSessionStore.Snapshot before=snapshot;
        if(!next.consistent(before.state.master)){info="Нельзя изменить график: есть подтверждённый заказ или предложение.";render();return;}
        String canonical=DemoSessionState.encode(anchor,before.state.master,before.state.parts,before.state.linked);
        DemoSessionState candidate=DemoSessionState.read(canonical,anchor);
        if(candidate==null){info="Состояние не подтверждено.";render();return;}
        candidate.master.settings=next;
        String raw=DemoSessionState.encode(anchor,candidate.master,candidate.parts,candidate.linked);
        busy=true;int id=++ticket;render();
        io.execute(()->{
            boolean ok=store.saveMasterSettingsFrom(before.raw,raw,anchor,this::readScope);
            DemoSessionStore.Snapshot after=store.readSnapshot(anchor);
            MasterOfferCatalogScope fresh=null;try{fresh=readScope();}catch(Exception unavailable){}
            MasterOfferCatalogScope selected=fresh;
            runOnUiThread(()->{
                if(dead||id!=ticket)return;busy=false;snapshot=after;scope=selected;
                info=ok&&after!=null?"Сохранено на телефоне.":"Не подтверждено. Выбор и заказы не подменены.";
                render();
            });
        });
    }
    private void go(int target){if(busy)return;page=target;info="";query="";limit=ArchiveCatalog.PAGE;render();}
    @Override public void onBackPressed(){back();}
    private void back(){
        if(busy){return;}
        if(page==SERVICES)go(CATEGORIES);else if(page==CATEGORIES)go(PROFESSIONS);else if(page!=HOME)go(HOME);else finish();
    }
    private TextView button(String caption,Runnable action){
        TextView v=label(this,caption,14,INK,true);v.setGravity(Gravity.CENTER);v.setMinHeight(dp(this,48));pad(v,8,6);
        DashboardSurface.card(v,14,true);v.setFocusable(true);v.setOnClickListener(w->action.run());return v;
    }
    private void heading(String title){TextView v=label(this,title,18,INK,true);v.setAccessibilityHeading(true);pad(v,8,0);add(body,v,12);}
    private void note(String text){TextView v=label(this,text,13,MUTED,false);pad(v,8,4);add(body,v,4);}
    private void render(){
        root.removeAllViews();
        String name=page==PROFESSIONS?"Мои услуги":page==CATEGORIES?"Категории":page==SERVICES?"Работы":page==CALENDAR?"Мой график":"Кабинет мастера";
        add(root,sectionHeader(this,name,"KARETA.KZ · локальное демо",this::back),0);
        scroll=new ScrollView(this);scroll.setVerticalScrollBarEnabled(false);body=new LinearLayout(this);body.setOrientation(LinearLayout.VERTICAL);body.setClipChildren(false);pad(body,0,8);
        scroll.addView(body);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        if(!info.isEmpty()){TextView notice=label(this,info,13,ACCENT,true);pad(notice,10,8);notice.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);add(body,notice,2);}
        if(busy){note("Проверяю локальное состояние…");return;}
        if(snapshot==null){note("Настройки не доступны. Никакие живые данные не изменяются.");add(body,button("Повторить",()->load(false)),8);return;}
        if(page==HOME)home();else if(page==PROFESSIONS)professions();else if(page==CATEGORIES)categories();else if(page==SERVICES)services();else calendar();
    }
    private MasterSettings settings(){return snapshot.state.master.settings;}
    private void home(){
        add(body,AccountSurface.pair(this,AccountSurface.tile(this,"tools","Мои услуги","Специальности и работы",()->go(PROFESSIONS)),
            AccountSurface.tile(this,"orders","Мой график","Календарь и выходные",()->go(CALENDAR))),4);
        heading("Сегодня · "+MasterCalendar.title(LocalDate.now()));
        showJobs(MasterCalendar.offset(LocalDate.parse(anchor),LocalDate.now()));
        note("Учебные заказы. Реальная запись, цена и доступ мастера не подтверждаются.");
    }
    private String professionIcon(String id){
        if(id.equals("auto_electric")||id.equals("home_electric")||id.equals("device"))return "chip";
        if(id.equals("diagnost"))return "activity";
        if(id.equals("detail"))return "spark";
        if(id.equals("motorist")||id.equals("mechanic")||id.equals("tires"))return "car";
        return "tools";
    }
    private LinearLayout row(String icon,String title,String subtitle,boolean active,Runnable open){
        LinearLayout r=new LinearLayout(this);r.setGravity(Gravity.CENTER_VERTICAL);r.setMinimumHeight(dp(this,64));pad(r,10,6);DashboardSurface.card(r,14,open!=null);
        HomeStyle.Icon i=new HomeStyle.Icon(this,icon,MUTED);i.setMenuRole(active);r.addView(i,new LinearLayout.LayoutParams(dp(this,36),dp(this,36)));
        LinearLayout t=new LinearLayout(this);t.setOrientation(LinearLayout.VERTICAL);pad(t,8,0);
        t.addView(label(this,title,15,INK,true));t.addView(label(this,subtitle,12,MUTED,false));
        t.setContentDescription(title+". "+subtitle);if(open!=null){t.setFocusable(true);t.setOnClickListener(v->open.run());r.setOnClickListener(v->open.run());}
        r.addView(t,new LinearLayout.LayoutParams(0,-2,1));if(open!=null)i.setOnClickListener(v->open.run());return r;
    }
    private void professions(){
        note("Выберите специальности, затем категории и конкретные услуги.");
        for(MasterSettings.Profession p:MasterSettings.PROFESSIONS){
            boolean selected=settings().selected(p.id);
            LinearLayout r=row(professionIcon(p.id),p.title,selected?"Выбрано · "+settings().count(p.id)+" работ":"Не выбрано",selected,()->{profession=p.id;go(CATEGORIES);});
            TextView check=button(selected?"✓":"+ ",()->{
                if(selected&&settings().count(p.id)>0)new AlertDialog.Builder(this).setTitle("Убрать специальность?").setMessage("Работы, не относящиеся к другой выбранной специальности, будут убраны из локальных настроек. Заказы не меняются.").setNegativeButton("Отмена",null).setPositiveButton("Убрать",(x,y)->save(settings().select(p.id,false))).show();
                else save(settings().select(p.id,!selected));
            });
            check.setContentDescription((selected?"Убрать ":"Выбрать ")+p.title);r.addView(check,new LinearLayout.LayoutParams(dp(this,48),dp(this,48)));add(body,r,5);
        }
    }
    private void categories(){
        MasterSettings.Profession p=MasterSettings.profession(profession);if(p==null){go(PROFESSIONS);return;}
        heading(p.title);
        if(!settings().selected(p.id))add(body,button("Выбрать специальность",()->save(settings().select(p.id,true))),6);
        List<ArchiveCatalog.Category> cats=MasterSettings.categories(scope,p);
        if(cats.isEmpty()){note("Проверенных работ этой специальности в доступном каталоге нет.");return;}
        for(ArchiveCatalog.Category c:cats)add(body,row(ServiceTileDesign.icon(c.id),c.title,c.count+" работ",false,()->{category=c.id;go(SERVICES);}),5);
    }
    private void services(){
        MasterSettings.Profession p=MasterSettings.profession(profession);
        if(p==null||!p.includes(category)){go(PROFESSIONS);return;}
        if(scope==null){note("Проверенный каталог недоступен. Новые услуги нельзя сохранить.");return;}
        boolean current=settings().verifiedCatalog(scope);
        if(!current){note("Снимок каталога изменился. Старые услуги сохранены, но не считаются текущими. Снимите старые услуги перед новым выбором.");
            add(body,button("Проверить старые услуги",()->new AlertDialog.Builder(this).setTitle("Убрать старые услуги?").setMessage("Цены старого снимка будут удалены из настроек. График и заказы не изменятся.").setNegativeButton("Отмена",null).setPositiveButton("Убрать",(d,w)->{save(settings().clearOffers());}).show()),6);
            return;
        }
        LinearLayout searchRow=new LinearLayout(this);searchRow.setGravity(Gravity.CENTER_VERTICAL);
        EditText find=new EditText(this);find.setSingleLine(true);find.setText(query);find.setHint("Найти работу");find.setContentDescription("Поиск работ");find.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);
        searchRow.addView(find,new LinearLayout.LayoutParams(0,dp(this,48),1));
        Runnable apply=()->{query=CatalogSnapshot.query(find.getText().toString());limit=ArchiveCatalog.PAGE;((android.view.inputmethod.InputMethodManager)getSystemService(INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(find.getWindowToken(),0);render();};
        searchRow.addView(button("Найти",apply),new LinearLayout.LayoutParams(dp(this,80),dp(this,48)));
        find.setOnEditorActionListener((v,action,event)->{if(action!=android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH)return false;apply.run();return true;});add(body,searchRow,4);
        List<ArchiveCatalog.Item> items=scope.items(category,query);heading("Работы");
        if(items.isEmpty())note("Нет проверенных работ для этой категории.");
        int n=Math.min(limit,items.size());
        for(int k=0;k<n;k++){ArchiveCatalog.Item item=items.get(k);MasterSettings.Offer o=settings().offer(item.id);
            add(body,row(ServiceTileDesign.icon(category),item.title,o==null?"Не выбрана · цена не задана":o.price+" ₸ · "+o.minutes+" мин",o!=null,()->editOffer(item,o)),5);}
        if(n<items.size())add(body,button("Ещё "+Math.min(ArchiveCatalog.PAGE,items.size()-n),()->{limit+=ArchiveCatalog.PAGE;render();}),8);
    }
    private EditText number(LinearLayout form,String title,String value,int type){
        form.addView(label(this,title,13,INK,true));EditText e=new EditText(this);e.setSingleLine(true);e.setInputType(type);e.setText(value);e.setContentDescription(title);form.addView(e);return e;
    }
    private void editOffer(ArchiveCatalog.Item item,MasterSettings.Offer old){
        if(!settings().selected(profession)){info="Сначала выберите специальность.";render();return;}
        LinearLayout form=new LinearLayout(this);form.setOrientation(LinearLayout.VERTICAL);pad(form,18,8);
        EditText price=number(form,"Моя цена, ₸",old==null?"":String.valueOf(old.price),InputType.TYPE_CLASS_NUMBER);
        EditText time=number(form,"Минуты, кратно 15",old==null?"60":String.valueOf(old.minutes),InputType.TYPE_CLASS_NUMBER);
        AlertDialog.Builder b=new AlertDialog.Builder(this).setTitle(item.title).setView(form).setNegativeButton("Отмена",null).setPositiveButton("Сохранить",null);
        if(old!=null)b.setNeutralButton("Убрать",(d,w)->save(settings().setOffer(old,false,null)));
        AlertDialog dialog=b.create();dialog.setOnShowListener(x->dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            try{MasterSettings next=settings().setOffer(new MasterSettings.Offer(item.id,item.categoryId,Integer.parseInt(price.getText().toString()),Integer.parseInt(time.getText().toString())),true,scope);
                if(next==null)throw new IllegalArgumentException();dialog.dismiss();save(next);
            }catch(Exception invalid){price.setError("Проверьте цену и длительность 15–720 минут");}
        }));dialog.show();
    }
    private void showJobs(int offset){
        List<MasterExchangeDemo.Job> jobs=snapshot.state.master.jobs(offset,0);
        if(jobs.isEmpty())note("Учебных заказов на этот день нет.");
        for(MasterExchangeDemo.Job job:jobs)add(body,row("orders",job.car,job.client+" · "+job.slot.interval()+" · "+job.work+" · "+PHASES[job.phase],false,null),5);
    }
    private void calendar(){
        LocalDate base=LocalDate.parse(anchor);int offset=MasterCalendar.offset(base,date);
        LinearLayout month=new LinearLayout(this);month.setGravity(Gravity.CENTER_VERTICAL);
        month.addView(button("‹",()->{date=MasterCalendar.moveMonth(date,-1);render();}),new LinearLayout.LayoutParams(dp(this,48),dp(this,48)));
        TextView title=label(this,MasterCalendar.month(date),17,INK,true);title.setGravity(Gravity.CENTER);month.addView(title,new LinearLayout.LayoutParams(0,-2,1));
        month.addView(button("›",()->{date=MasterCalendar.moveMonth(date,1);render();}),new LinearLayout.LayoutParams(dp(this,48),dp(this,48)));add(body,month,6);
        LinearLayout week=new LinearLayout(this);for(String day:new String[]{"Пн","Вт","Ср","Чт","Пт","Сб","Вс"}){TextView v=label(this,day,12,MUTED,true);v.setGravity(Gravity.CENTER);week.addView(v,new LinearLayout.LayoutParams(0,dp(this,24),1));}add(body,week,4);
        LocalDate[] grid=MasterCalendar.grid(date);
        for(int i=0;i<6;i++){LinearLayout line=new LinearLayout(this);for(int j=0;j<7;j++){LocalDate day=grid[i*7+j];
            TextView cell=label(this,day==null?"":String.valueOf(day.getDayOfMonth()),14,day!=null&&day.equals(date)?ACCENT:day!=null&&day.getMonth()!=date.getMonth()?MUTED:INK,true);cell.setGravity(Gravity.CENTER);cell.setMinHeight(dp(this,48));
            if(day!=null){DashboardSurface.card(cell,10,true);cell.setContentDescription(MasterCalendar.title(day));cell.setFocusable(true);cell.setOnClickListener(v->{date=day;render();});}line.addView(cell,new LinearLayout.LayoutParams(0,dp(this,48),1));}
            add(body,line,2);}
        heading(MasterCalendar.title(date));add(body,button("Сегодня",()->{date=MasterCalendar.clean(LocalDate.now());render();}),6);
        int points=snapshot.state.master.peak(offset,true);LinearLayout dots=new LinearLayout(this);dots.setGravity(Gravity.CENTER);dots.setContentDescription("Пиковая загрузка "+points+" из шести");
        for(int i=0;i<MasterExchangeDemo.LIMIT_POINTS;i++){TextView v=label(this,i<points?"●":"○",24,i<points?ACCENT:MUTED,true);v.setGravity(Gravity.CENTER);v.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);dots.addView(v,new LinearLayout.LayoutParams(dp(this,32),dp(this,40)));}add(body,dots,4);
        note("Пиковая загрузка: "+points+" / 6 точек · "+snapshot.state.master.peak(offset,false)+" / 2 заказа");
        MasterSettings.Day day=settings().day(offset);note(day==null?"График дня не задан":day.working?"Рабочий день "+MasterDemoSchedule.time(day.start)+"–"+MasterDemoSchedule.time(day.end):"Выходной");
        if(!date.isBefore(LocalDate.now()))add(body,AccountSurface.pair(this,AccountSurface.tile(this,"orders","Рабочий день","Часы и перерыв",()->editDay(offset,day)),
            AccountSurface.tile(this,"activity","Выходной","Не отменяет запись",()->saveDay(offset,settings().setDay(new MasterSettings.Day(offset,false,0,0,0,0))))),6);
        else note("Прошедшие дни доступны только для просмотра.");
        showJobs(offset);
    }
    private void saveDay(int offset,MasterSettings next){
        if(MasterCalendar.date(LocalDate.parse(anchor),offset).isBefore(LocalDate.now())){info="Прошедший день доступен только для просмотра.";render();return;}
        save(next);
    }
    private void editDay(int offset,MasterSettings.Day old){
        LinearLayout form=new LinearLayout(this);form.setOrientation(LinearLayout.VERTICAL);pad(form,18,8);
        EditText start=number(form,"Начало (09:00)",old!=null&&old.working?MasterDemoSchedule.time(old.start):"09:00",InputType.TYPE_CLASS_TEXT);
        EditText finish=number(form,"Конец (18:00)",old!=null&&old.working?MasterDemoSchedule.time(old.end):"18:00",InputType.TYPE_CLASS_TEXT);
        EditText bs=number(form,"Перерыв с (или 00:00)",old!=null&&old.working?MasterDemoSchedule.time(old.breakStart):"00:00",InputType.TYPE_CLASS_TEXT);
        EditText be=number(form,"Перерыв до (или 00:00)",old!=null&&old.working?MasterDemoSchedule.time(old.breakEnd):"00:00",InputType.TYPE_CLASS_TEXT);
        AlertDialog d=new AlertDialog.Builder(this).setTitle("Рабочий день").setView(form).setNegativeButton("Отмена",null).setPositiveButton("Сохранить",null).create();
        d.setOnShowListener(v->d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(w->{MasterSettings next=settings().setDay(new MasterSettings.Day(offset,true,MasterSettings.parseTime(start.getText().toString()),MasterSettings.parseTime(finish.getText().toString()),MasterSettings.parseTime(bs.getText().toString()),MasterSettings.parseTime(be.getText().toString())));if(next==null){start.setError("Проверьте интервалы (кратно 15 минутам)");return;}d.dismiss();saveDay(offset,next);}));d.show();
    }
}
