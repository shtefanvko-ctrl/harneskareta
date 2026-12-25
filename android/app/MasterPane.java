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
    private final Runnable directory;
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
    MasterPane(Activity host, android.os.Bundle state,boolean organizations,Runnable directory){this.host=host;store=CatalogStore.get(host);restore=state;this.organizations=organizations;this.directory=directory;}
    View create(){
        frame=new android.widget.FrameLayout(host);
        root=new LinearLayout(host);root.setOrientation(LinearLayout.VERTICAL);pad(root,16,6);
        frame.addView(root,new android.widget.FrameLayout.LayoutParams(-1,-1));
        LinearLayout top=new LinearLayout(host);top.setGravity(Gravity.CENTER_VERTICAL);
        TextView title=label(host,organizations?"СТО и организации":"Мастера",19,INK,true);title.setAccessibilityHeading(true);
        top.addView(title,new LinearLayout.LayoutParams(0,-2,1));
        refresh=label(host,"Обновить",13,ACCENT,true);refresh.setGravity(Gravity.CENTER);
        refresh.setMinHeight(dp(host,44));pad(refresh,10,4);surface(refresh,PAPER,16,BORDER,true);
        refresh.setFocusable(true);refresh.setOnClickListener(v->refresh(true));top.addView(refresh);
        add(root,top,0);
        query=new EditText(host);query.setSingleLine(true);query.setTextSize(14);query.setHint(organizations?"Название, город":"Мастер, профессия, город");
        query.setTextColor(ThemeStore.foreground(query.getContext(),INK));query.setHintTextColor(ThemeStore.foreground(query.getContext(),MUTED));
        query.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        query.setImeOptions(android.view.inputmethod.EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING);
        query.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(120)});
        query.setMinHeight(dp(host,48));pad(query,14,8);surface(query,PAPER,24,BORDER,false);
        if(restore!=null)query.setText(restore.getString("query",""));
        add(root,query,5);
        status=label(host,"Читаю сохранённые карточки…",13,MUTED,false);
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);add(root,status,5);
        if(directory!=null){TextView link=label(host,"Мастерские на карте",13,ACCENT,true);link.setMinHeight(dp(host,44));link.setGravity(Gravity.CENTER);surface(link,TINT,14,0,true);link.setFocusable(true);link.setOnClickListener(v->directory.run());add(root,link,5);}
        list=new ListView(host);list.setDivider(null);list.setDividerHeight(dp(host,4));
        list.setPadding(0,dp(host,4),0,dp(host,8));list.setClipToPadding(false);
        adapter=new BaseAdapter(){
            public int getCount(){return shown.size();}
            public Object getItem(int i){return shown.get(i);}
            public long getItemId(int i){return i;}
            public View getView(int i,View old,ViewGroup parent){
                CatalogSnapshot.Card card=shown.get(i);
                LinearLayout row=new LinearLayout(host);row.setGravity(Gravity.CENTER_VERTICAL);
                pad(row,10,8);surface(row,PAPER,16,BORDER,true);
                HomeStyle.Icon icon=new HomeStyle.Icon(host,organizations?"building":"tools",BRAND);surface(icon,TINT,12,0,false);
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
        list.setAdapter(adapter);
        list.setOnItemClickListener((parent,row,i,id)->{
            if(i>=shown.size())return;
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
                if(position>=0&&position<shown.size())list.setSelectionFromTop(position,offset);
                String selected=restore.getString("detail");
                restore=null;
                if(selected!=null)openDetail(selected);
            }
            refresh(false);
        });
        paint();return frame;
    }
    View view(){return frame;}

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
        back.setMinHeight(dp(host,44));back.setGravity(Gravity.CENTER_VERTICAL);pad(back,10,5);
        surface(back,PAPER,16,BORDER,true);back.setFocusable(true);back.setOnClickListener(v->back());
        add(panel,back,0);
        LinearLayout card=new LinearLayout(host);card.setOrientation(LinearLayout.VERTICAL);pad(card,12,12);
        surface(card,PAPER,18,BORDER,false);card.setElevation(dp(host,1));
        HomeStyle.Icon icon=new HomeStyle.Icon(host,organizations?"building":"tools",BRAND);surface(icon,TINT,14,0,false);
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
