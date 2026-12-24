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
    private final ArrayList<CatalogSnapshot.Card> shown=new ArrayList<>();
    private CatalogSnapshot snapshot;
    private CatalogRefreshState outcome=CatalogRefreshState.CACHE_ONLY;
    private boolean reading=true,refreshing,closed;
    private LinearLayout root;
    private TextView status,refresh;
    private EditText query;
    private BaseAdapter adapter;
    MasterPane(Activity host){this.host=host;store=CatalogStore.get(host);}
    View create(){
        root=new LinearLayout(host);root.setOrientation(LinearLayout.VERTICAL);pad(root,16,6);
        LinearLayout top=new LinearLayout(host);top.setGravity(Gravity.CENTER_VERTICAL);
        TextView title=label(host,"Мастера",19,INK,true);title.setAccessibilityHeading(true);
        top.addView(title,new LinearLayout.LayoutParams(0,-2,1));
        refresh=label(host,"Обновить",13,ACCENT,true);refresh.setGravity(Gravity.CENTER);
        refresh.setMinHeight(dp(host,44));pad(refresh,10,4);surface(refresh,PAPER,16,BORDER,true);
        refresh.setFocusable(true);refresh.setOnClickListener(v->refresh(true));top.addView(refresh);
        add(root,top,0);
        query=new EditText(host);query.setSingleLine(true);query.setTextSize(14);query.setHint("Мастер, профессия, город");
        query.setTextColor(INK);query.setHintTextColor(MUTED);
        query.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        query.setImeOptions(android.view.inputmethod.EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING);
        query.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(120)});
        query.setMinHeight(dp(host,48));pad(query,14,8);surface(query,PAPER,24,BORDER,false);
        add(root,query,5);
        status=label(host,"Читаю сохранённые карточки…",13,MUTED,false);
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);add(root,status,5);
        ListView list=new ListView(host);list.setDivider(null);list.setDividerHeight(dp(host,4));
        list.setPadding(0,dp(host,4),0,dp(host,8));list.setClipToPadding(false);
        adapter=new BaseAdapter(){
            public int getCount(){return shown.size();}
            public Object getItem(int i){return shown.get(i);}
            public long getItemId(int i){return i;}
            public View getView(int i,View old,ViewGroup parent){
                CatalogSnapshot.Card card=shown.get(i);
                LinearLayout row=new LinearLayout(host);row.setGravity(Gravity.CENTER_VERTICAL);
                pad(row,10,8);surface(row,PAPER,16,BORDER,true);
                HomeStyle.Icon icon=new HomeStyle.Icon(host,"tools",BRAND);surface(icon,TINT,12,0,false);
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
                row.setContentDescription("Открыть карточку мастера: "+card.title);
                return row;
            }
        };
        list.setAdapter(adapter);
        list.setOnItemClickListener((parent,row,i,id)->{
            if(i>=shown.size())return;
            CatalogSnapshot.Card item=shown.get(i);
            host.startActivity(new Intent(host,CatalogDetailActivity.class).putExtra("section",item.section).putExtra("card_id",item.id));
        });
        root.addView(list,new LinearLayout.LayoutParams(-1,0,1));
        query.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int st,int c,int a){}
            public void onTextChanged(CharSequence s,int st,int b,int c){paint();}
            public void afterTextChanged(Editable e){}
        });
        root.setFocusableInTouchMode(true);root.requestFocus();
        store.read(CatalogStore.KARETA,value->{if(closed||host.isDestroyed())return;snapshot=value;reading=false;paint();refresh(false);});
        paint();return root;
    }
    View view(){return root;}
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
        shown.clear();if(snapshot!=null)shown.addAll(snapshot.filtered(CatalogSnapshot.MASTERS,query.getText().toString()));
        adapter.notifyDataSetChanged();
        String date=snapshot==null||snapshot.fetched<=0?null:DateFormat.getDateTimeInstance(DateFormat.SHORT,DateFormat.SHORT).format(new Date(snapshot.fetched));
        status.setText(reading?"Читаю сохранённые карточки…":refreshing?"Обновляю каталог…":outcome.label(snapshot!=null,date)+(snapshot!=null?" · мастеров: "+shown.size():""));
    }
}
