package org.microcore.genesis.lab;
import android.app.Activity;
import android.content.Intent;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;
import java.text.DateFormat;
import java.util.ArrayList;
import java.util.Date;
import static org.microcore.genesis.lab.HomeStyle.*;

/** Native master catalogue within the shared five-tab shell. */
final class MasterPane {
    private final Activity host;
    private final CatalogStore store;
    private final boolean organizations;
    private final Runnable directory,assistance,returnToProfessions;
    private Runnable mapEntry;
    MasterPane withMap(Runnable entry){mapEntry=entry;return this;}
    private String section(){return organizations?CatalogSnapshot.STATIONS:CatalogSnapshot.MASTERS;}
    private final ArrayList<CatalogSnapshot.Card> shown=new ArrayList<>();
    private CatalogSnapshot snapshot;
    private CatalogRefreshState outcome=CatalogRefreshState.CACHE_ONLY;
    private boolean reading=true,refreshing,closed;
    private LinearLayout root;
    private android.widget.FrameLayout frame;
    private boolean detailVisible;
    private String detailId;
    private ListView list;
    private android.os.Bundle restore;
    private TextView status,refresh;
    private EditText query;
    private BaseAdapter adapter;
    MasterPane(Activity host, android.os.Bundle state){this(host,state,false,null);}
    MasterPane(Activity host, android.os.Bundle state,boolean organizations){this(host,state,organizations,null);}
    MasterPane(Activity host, android.os.Bundle state,boolean organizations,Runnable directory){this(host,state,organizations,directory,null);}
    MasterPane(Activity host, android.os.Bundle state,boolean organizations,Runnable directory,Runnable assistance){this(host,state,organizations,directory,assistance,null);}
    MasterPane(Activity host, android.os.Bundle state,boolean organizations,Runnable directory,Runnable assistance,Runnable returnToProfessions){this.host=host;store=CatalogStore.get(host);restore=state;this.organizations=organizations;this.directory=directory;this.assistance=assistance;this.returnToProfessions=returnToProfessions;}
    View create(){
        frame=new android.widget.FrameLayout(host);
        root=new LinearLayout(host);root.setOrientation(LinearLayout.VERTICAL);pad(root,16,6);
        frame.addView(root,new android.widget.FrameLayout.LayoutParams(-1,-1));
        LinearLayout top=new LinearLayout(host);top.setGravity(Gravity.CENTER_VERTICAL);
        TextView title=label(host,organizations?"СТО и организации":"Мастера",19,INK,true);title.setAccessibilityHeading(true);
        top.addView(title,new LinearLayout.LayoutParams(0,-2,1));
        refresh=label(host,"Обновить",13,ACCENT,true);refresh.setGravity(Gravity.CENTER);
        refresh.setMinHeight(dp(host,48));pad(refresh,10,4);DashboardSurface.card(refresh,16,true);
        refresh.setFocusable(true);refresh.setOnClickListener(v->refresh(true));top.addView(refresh);
        if(returnToProfessions!=null){
            top.removeView(refresh);
            LinearLayout header=sectionHeader(host,"Мастера","Поиск по карточкам",returnToProfessions);
            header.addView(refresh);add(root,header,0);
        }else add(root,top,0);
        query=new EditText(host);query.setSingleLine(true);query.setTextSize(14);query.setHint(organizations?"Название, город":"Мастер, профессия, город");
        query.setContentDescription(organizations?"Поиск организации":"Поиск мастера");query.setTextColor(ThemeStore.foreground(query.getContext(),INK));query.setHintTextColor(ThemeStore.foreground(query.getContext(),MUTED));
        query.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        query.setImeOptions(android.view.inputmethod.EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING);
        query.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(120)});
        query.setMinHeight(dp(host,48));pad(query,6,8);query.setBackgroundColor(android.graphics.Color.TRANSPARENT);
        if(restore!=null)query.setText(restore.getString("query",""));
        LinearLayout search=new LinearLayout(host);search.setGravity(Gravity.CENTER_VERTICAL);
        pad(search,10,0);DashboardSurface.card(search,20,false);
        search.addView(new HomeStyle.Icon(host,"search",MUTED),new LinearLayout.LayoutParams(dp(host,24),dp(host,24)));
        search.addView(query,new LinearLayout.LayoutParams(0,-2,1));add(root,search,5);
        status=label(host,"Читаю сохранённые карточки…",13,MUTED,false);
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        LinearLayout stateRow=new LinearLayout(host);stateRow.setGravity(Gravity.CENTER_VERTICAL);pad(stateRow,10,6);
        DashboardSurface.card(stateRow,16,false);
        LinearLayout iconBadge=new LinearLayout(host);iconBadge.setGravity(Gravity.CENTER);
        DashboardSurface.badge(iconBadge,12,false);
        iconBadge.addView(new HomeStyle.Icon(host,"grid",BRAND),new LinearLayout.LayoutParams(dp(host,22),dp(host,22)));
        stateRow.addView(iconBadge,new LinearLayout.LayoutParams(dp(host,32),dp(host,32)));
        LinearLayout.LayoutParams desc=new LinearLayout.LayoutParams(0,-2,1);desc.leftMargin=dp(host,9);
        stateRow.addView(status,desc);add(root,stateRow,5);
        if(directory!=null){
            LinearLayout link=new LinearLayout(host);link.setGravity(Gravity.CENTER_VERTICAL);
            pad(link,12,4);link.setMinimumHeight(dp(host,48));DashboardSurface.badge(link,16,true);
            link.addView(new HomeStyle.Icon(host,"pin",BRAND),new LinearLayout.LayoutParams(dp(host,24),dp(host,24)));
            TextView caption=label(host,"Мастерские на карте",14,ACCENT,true);caption.setGravity(Gravity.CENTER);
            link.addView(caption,new LinearLayout.LayoutParams(0,-2,1));
            link.addView(new HomeStyle.Icon(host,"chevron",MUTED),new LinearLayout.LayoutParams(dp(host,20),dp(host,20)));
            link.setContentDescription("Мастерские на карте");link.setFocusable(true);link.setOnClickListener(v->directory.run());add(root,link,5);
        }
        if(!organizations&&assistance!=null){
            LinearLayout help=new LinearLayout(host);help.setGravity(Gravity.CENTER_VERTICAL);pad(help,12,5);
            help.setMinimumHeight(dp(host,48));DashboardSurface.card(help,14,true);
            help.addView(new HomeStyle.Icon(host,"chat",BRAND),new LinearLayout.LayoutParams(dp(host,24),dp(host,24)));
            TextView caption=label(host,"Нужна помощь",14,ACCENT,true);pad(caption,8,0);
            help.addView(caption,new LinearLayout.LayoutParams(0,-2,1));
            help.addView(new HomeStyle.Icon(host,"chevron",MUTED),new LinearLayout.LayoutParams(dp(host,20),dp(host,20)));
            help.setContentDescription("Нужна помощь. Чат с Гермесом");help.setFocusable(true);
            help.setOnClickListener(v->assistance.run());add(root,help,5);
        }
        list=new ListView(host);list.setDivider(null);list.setDividerHeight(dp(host,4));
        list.setPadding(0,dp(host,4),0,dp(host,8));list.setClipToPadding(false);
        adapter=new BaseAdapter(){
            public int getCount(){return shown.size();}
            public Object getItem(int i){return shown.get(i);}
            public long getItemId(int i){return i;}
            public View getView(int i,View old,ViewGroup parent){
                CatalogSnapshot.Card card=shown.get(i);
                LinearLayout row=new LinearLayout(host);row.setGravity(Gravity.CENTER_VERTICAL);
                pad(row,10,8);DashboardSurface.card(row,16,true);
                HomeStyle.Icon icon=new HomeStyle.Icon(host,organizations?"building":"tools",BRAND);DashboardSurface.badge(icon,12,false);
                row.addView(icon,new LinearLayout.LayoutParams(dp(host,40),dp(host,40)));
                LinearLayout copy=new LinearLayout(host);copy.setOrientation(LinearLayout.VERTICAL);
                TextView name=label(host,card.title,15,INK,true);name.setMaxLines(2);name.setEllipsize(android.text.TextUtils.TruncateAt.END);
                add(copy,name,0);
                if(!card.detail.isEmpty()){
                    TextView sub=label(host,card.detail,12,MUTED,false);sub.setMaxLines(2);sub.setEllipsize(android.text.TextUtils.TruncateAt.END);
                    add(copy,sub,3);
                }
                LinearLayout.LayoutParams size=new LinearLayout.LayoutParams(0,-2,1);size.leftMargin=dp(host,10);
                row.addView(copy,size);
                row.addView(new HomeStyle.Icon(host,"chevron",MUTED),new LinearLayout.LayoutParams(dp(host,22),dp(host,22)));
                row.setContentDescription("Открыть карточку: "+card.title);
                return row;
            }
        };
        if(mapEntry!=null&&!organizations&&returnToProfessions==null){
            LinearLayout mapHeader=new LinearLayout(host);mapHeader.setOrientation(LinearLayout.VERTICAL);pad(mapHeader,0,4);
            CatalogMapPreview preview=new CatalogMapPreview(host,null,null);
            surface(preview,SOFT,12,0,false);preview.setClipToOutline(true);
            preview.setContentDescription("Увеличить карту мастерских");preview.setFocusable(true);
            preview.setOnClickListener(v->mapEntry.run());
            mapHeader.addView(preview,new LinearLayout.LayoutParams(-1,dp(host,120)));
            TextView source=label(host,"Источник карты · адреса мастеров не подтверждены",12,MUTED,false);
            pad(source,6,4);source.setMinHeight(dp(host,48));source.setGravity(Gravity.CENTER_VERTICAL);
            source.setFocusable(true);source.setOnClickListener(v->preview.showSource());add(mapHeader,source,0);
            list.addHeaderView(mapHeader,null,false);
            list.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->{
                if(b-t==ob-ot)return;
                int available=b-t-list.getPaddingTop()-list.getPaddingBottom();
                int height=MasterMapViewport.height(available,dp(host,48),dp(host,120),dp(host,320));
                ViewGroup.LayoutParams lp=preview.getLayoutParams();
                if(lp.height!=height){lp.height=height;preview.setLayoutParams(lp);}
            });
        }
        list.setAdapter(adapter);
        list.setOnItemClickListener((parent,row,i,id)->{
            i-=list.getHeaderViewsCount();
            if(i<0||i>=shown.size())return;
            CatalogSnapshot.Card item=shown.get(i);
            openDetail(item.id);
        });
        root.addView(list,new LinearLayout.LayoutParams(-1,0,1));
        query.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int st,int c,int a){}
            public void onTextChanged(CharSequence s,int st,int b,int c){paint();}
            public void afterTextChanged(Editable e){}
        });
        root.setFocusableInTouchMode(true);root.requestFocus();
        store.read(CatalogStore.KARETA,value->{
            if(closed||host.isDestroyed())return;
            snapshot=value;reading=false;paint();
            if(restore!=null){
                int position=restore.getInt("position",0), offset=restore.getInt("offset",0);
                if(position>=0&&position<list.getCount())list.setSelectionFromTop(position,offset);
                String selected=restore.getString("detail");
                restore=null;
                if(selected!=null)openDetail(selected);
            }
            refresh(false);
        });
        paint();return frame;
    }
    View view(){return frame;}
    boolean inDetail(){return detailVisible;}

    boolean back(){
        if(!detailVisible)return false;
        detailVisible=false;detailId=null;
        frame.removeAllViews();
        frame.addView(root,new android.widget.FrameLayout.LayoutParams(-1,-1));
        return true;
    }

    private void openDetail(String id){
        if(snapshot==null||closed)return;
        CatalogSnapshot.Card item=snapshot.find(section(),id);
        if(item==null){paint();return;}
        // Render exactly the selected public snapshot; a detached catalogue list is retained
        // for returning to the same query/scroll. No website, new activity or invented offers.
        long fetched=snapshot.fetched;
        LinearLayout panel=new LinearLayout(host);panel.setOrientation(LinearLayout.VERTICAL);pad(panel,16,6);
        TextView back=label(host,organizations?"‹  К организациям":"‹  К мастерам",14,ACCENT,true);
        back.setMinHeight(dp(host,48));back.setGravity(Gravity.CENTER_VERTICAL);pad(back,10,5);
        DashboardSurface.card(back,16,true);back.setFocusable(true);back.setOnClickListener(v->back());sharedSectionBack(host,back,()->back());
        add(panel,back,0);
        LinearLayout card=new LinearLayout(host);card.setOrientation(LinearLayout.VERTICAL);pad(card,12,12);
        DashboardSurface.card(card,18,false);
        HomeStyle.Icon icon=new HomeStyle.Icon(host,organizations?"building":"tools",BRAND);DashboardSurface.badge(icon,14,false);
        card.addView(icon,new LinearLayout.LayoutParams(dp(host,48),dp(host,48)));
        add(card,label(host,organizations?"Организация · KARETA.KZ":"Мастер · KARETA.KZ",12,ACCENT,true),8);
        TextView title=label(host,item.title,20,INK,true);title.setAccessibilityHeading(true);add(card,title,5);
        add(card,label(host,item.detail.isEmpty()?"Подробности не сохранены.":item.detail,14,INK,false),7);
        add(panel,card,8);
        String date=fetched<=0?"Дата снимка неизвестна":DateFormat.getDateTimeInstance(DateFormat.SHORT,DateFormat.SHORT).format(new Date(fetched));
        add(panel,label(host,"Сохранённые данные: "+date+". Цена, присутствие онлайн и свободное время не подтверждены.",13,MUTED,false),8);
        android.widget.ScrollView detail=new android.widget.ScrollView(host);
        detail.setFillViewport(true);detail.setVerticalScrollBarEnabled(false);detail.addView(panel);
        detailVisible=true;detailId=item.id;frame.removeAllViews();frame.addView(detail,new android.widget.FrameLayout.LayoutParams(-1,-1));
    }
    android.os.Bundle saveState(){
        if(restore!=null)return new android.os.Bundle(restore);
        android.os.Bundle state=new android.os.Bundle();
        if(query!=null)state.putString("query",query.getText().toString());
        if(list!=null){
            state.putInt("position",list.getFirstVisiblePosition());
            View first=list.getChildAt(0);state.putInt("offset",first==null?0:first.getTop());
        }
        if(detailVisible)state.putString("detail",detailId);
        return state;
    }
    void close(){closed=true;}
    private void refresh(boolean force){
        if(closed||reading||refreshing)return;
        refreshing=true;paint();
        store.refreshKareta(force,(result,value)->{
            if(closed||host.isDestroyed())return;
            refreshing=false;outcome=result;if(value!=null)snapshot=value;paint();
        });
    }
    private void paint(){
        if(adapter==null||closed)return;
        refresh.setEnabled(!reading&&!refreshing);refresh.setText(refreshing?"Обновляю…":"Обновить");
        shown.clear();if(snapshot!=null)shown.addAll(snapshot.filtered(section(),query.getText().toString()));
        adapter.notifyDataSetChanged();
        String date=snapshot==null||snapshot.fetched<=0?null:DateFormat.getDateTimeInstance(DateFormat.SHORT,DateFormat.SHORT).format(new Date(snapshot.fetched));
        status.setText(reading?"Читаю сохранённые карточки…":refreshing?"Обновляю каталог…":outcome.label(snapshot!=null,date)+(snapshot!=null?(organizations?" · организаций: ":" · мастеров: ")+shown.size():""));
    }
}
