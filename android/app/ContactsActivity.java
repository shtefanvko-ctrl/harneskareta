package org.microcore.genesis.lab;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.os.Bundle;
import android.provider.ContactsContract.CommonDataKinds.Phone;
import android.provider.ContactsContract.CommonDataKinds.Email;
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
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import static org.microcore.genesis.lab.HomeStyle.*;

public final class ContactsActivity extends Activity {
    private static final int READ = 50;
    private static final int LIMIT = 1000;
    private final ExecutorService reader = Executors.newSingleThreadExecutor();
    private final ArrayList<Contact> entries = new ArrayList<>(), filtered = new ArrayList<>();
    private BaseAdapter adapter;
    private TextView status, access, sync, consentStatus, revoke;
    private EditText search;
    private SharedPreferences consent;
    private boolean loading, partial;
    private static final class Contact {
        final String name;
        final LinkedHashSet<String> phones=new LinkedHashSet<>(), emails=new LinkedHashSet<>();
        Contact(String name){this.name=name==null||name.trim().isEmpty()?"Без имени":name;}
    }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        consent=getSharedPreferences("contact-discovery-consent",MODE_PRIVATE);
        getWindow().setStatusBarColor(BACK);
        getWindow().setNavigationBarColor(BACK);
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
            | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setBackgroundColor(BACK);
        add(page, sectionHeader(this,"Контакты","KARETA.KZ · поиск знакомых",this::finish),0);
        LinearLayout consentCard=new LinearLayout(this);
        consentCard.setOrientation(LinearLayout.VERTICAL);
        surface(consentCard,PAPER,18,BORDER,false);
        consentCard.setElevation(dp(this,1));
        pad(consentCard,12,10);
        add(consentCard,label(this,"Кто уже в KARETA.KZ?",16,INK,true),0);
        consentStatus=label(this,"",13,MUTED,false);
        consentStatus.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        add(consentCard,consentStatus,5);
        sync=action("Настроить согласие на сверку",true,this::showConsent);
        add(consentCard,sync,8);
        revoke=action("Отозвать согласие",false,() -> {
            if(consent.edit().remove("version").remove("fields").commit()) updateConsent();
            else consentStatus.setText("Не удалось изменить согласие. Попробуй ещё раз.");
        });
        add(consentCard,revoke,4);
        add(page,consentCard,8);

        search=new EditText(this);
        search.setSingleLine(true); search.setTextSize(14); search.setTextColor(INK);
        search.setHintTextColor(MUTED); search.setHint("Имя, телефон или email");
        search.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        search.setImeOptions(android.view.inputmethod.EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING);
        search.setSaveEnabled(false);
        pad(search,14,8); search.setMinHeight(dp(this,48));
        surface(search,PAPER,24,BORDER,false);
        add(page,search,8);
        search.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int start,int count,int after){}
            public void onTextChanged(CharSequence s,int start,int before,int count){filter();}
            public void afterTextChanged(Editable s){}
        });
        status=label(this,"",13,MUTED,false);
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        add(page,status,6);
        access=action("Разрешить чтение контактов",false,
            () -> requestPermissions(new String[]{Manifest.permission.READ_CONTACTS},READ));
        add(page,access,6);
        ListView list=new ListView(this);
        list.setDivider(null); list.setDividerHeight(dp(this,4));
        list.setPadding(0,dp(this,4),0,dp(this,8));
        list.setClipToPadding(false);
        adapter=new BaseAdapter() {
            @Override public int getCount(){return filtered.size();}
            @Override public Object getItem(int i){return filtered.get(i);}
            @Override public long getItemId(int i){return i;}
            @Override public View getView(int i,View old,ViewGroup parent){
                Contact c=filtered.get(i);
                LinearLayout row=new LinearLayout(ContactsActivity.this);
                row.setGravity(Gravity.CENTER_VERTICAL);
                pad(row,10,8); surface(row,PAPER,14,0,true);
                TextView avatar=label(ContactsActivity.this,c.name.substring(0,c.name.offsetByCodePoints(0,1)).toUpperCase(Locale.ROOT),16,ACCENT,true);
                avatar.setGravity(Gravity.CENTER); surface(avatar,TINT,20,0,false);
                row.addView(avatar,new LinearLayout.LayoutParams(dp(ContactsActivity.this,40),dp(ContactsActivity.this,40)));
                LinearLayout copy=new LinearLayout(ContactsActivity.this); copy.setOrientation(LinearLayout.VERTICAL);
                TextView title=label(ContactsActivity.this,c.name,15,INK,true);
                title.setMaxLines(2); title.setEllipsize(android.text.TextUtils.TruncateAt.END);
                add(copy,title,0);
                add(copy,label(ContactsActivity.this,"Номера: "+c.phones.size()+" · email: "+c.emails.size(),12,MUTED,false),2);
                LinearLayout.LayoutParams size=new LinearLayout.LayoutParams(0,-2,1);
                size.leftMargin=dp(ContactsActivity.this,10);
                row.addView(copy,size);
                row.addView(new HomeStyle.Icon(ContactsActivity.this,"chevron",MUTED),new LinearLayout.LayoutParams(dp(ContactsActivity.this,22),dp(ContactsActivity.this,22)));
                row.setContentDescription(c.name+", открыть локальный контакт; наличие в KARETA.KZ не проверено");
                return row;
            }
        };
        list.setAdapter(adapter);
        list.setOnItemClickListener((parent,row,position,key) -> {
            if(position>=filtered.size()||!hasAccess())return;
            Contact c=filtered.get(position);
            StringBuilder info=new StringBuilder();
            for(String value:c.phones)info.append(value).append('\n');
            for(String value:c.emails)info.append(value).append('\n');
            info.append("\nНаличие в KARETA.KZ пока не проверено.");
            new AlertDialog.Builder(this).setTitle(c.name).setMessage(info.toString()).setPositiveButton("Закрыть",null).show();
        });
        page.addView(list,new LinearLayout.LayoutParams(-1,0,1));
        page.setFocusableInTouchMode(true); page.requestFocus();
        page.setOnApplyWindowInsetsListener((view,insets)->{
            view.setPadding(dp(this,16)+insets.getSystemWindowInsetLeft(),dp(this,10)+insets.getSystemWindowInsetTop(),
                dp(this,16)+insets.getSystemWindowInsetRight(),dp(this,10)+insets.getSystemWindowInsetBottom());
            return insets.consumeSystemWindowInsets();
        });
        setContentView(page); page.requestApplyInsets();
        updateConsent();
    }

    private TextView action(String title,boolean primary,Runnable run){
        TextView b=label(this,title,14,primary?PAPER:ACCENT,true);
        b.setGravity(Gravity.CENTER); b.setMinHeight(dp(this,48)); pad(b,8,6);
        b.setMaxLines(2); b.setEllipsize(android.text.TextUtils.TruncateAt.END);
        surface(b,primary?GRAPHITE:PAPER,14,primary?0:BORDER,true);
        b.setFocusable(true); b.setOnClickListener(v->run.run()); return b;
    }

    private int selectedFields(){
        return ContactDiscoveryConsent.current(consent.getInt("version",0),consent.getInt("fields",0));
    }

    private void updateConsent(){
        int mask=selectedFields();
        if(mask==0){
            consentStatus.setText("Выбери поля для будущей сверки. Сейчас данные не передаются.");
            sync.setText("Настроить согласие на сверку");
            revoke.setVisibility(View.GONE);
        }else{
            String fields=((mask&ContactDiscoveryConsent.PHONE)!=0?"телефоны; ":"")+
                ((mask&ContactDiscoveryConsent.EMAIL)!=0?"email; ":"")+
                ((mask&ContactDiscoveryConsent.NAME)!=0?"имена; ":"");
            consentStatus.setText("Разрешённые поля: "+fields+"сверка пока недоступна. Ничего не отправлено.");
            sync.setText("Изменить согласие");
            revoke.setVisibility(View.VISIBLE);
        }
    }

    private void showConsent(){
        if(!hasAccess()){
            new AlertDialog.Builder(this).setTitle("Сначала доступ Android")
                .setMessage("Разрешение на чтение не означает разрешение на передачу данных.")
                .setNegativeButton("Отмена",null).setPositiveButton("Разрешить чтение",(d,w)->
                    requestPermissions(new String[]{Manifest.permission.READ_CONTACTS},READ)).show(); return;
        }
        int mask=selectedFields();
        int[] flags={ContactDiscoveryConsent.PHONE,ContactDiscoveryConsent.EMAIL,ContactDiscoveryConsent.NAME};
        boolean[] selected={(mask&flags[0])!=0,(mask&flags[1])!=0,(mask&flags[2])!=0};
        new AlertDialog.Builder(this).setTitle("Разрешить сверку с KARETA.KZ?")
            .setMultiChoiceItems(new String[]{"Телефоны — найти совпадения","Email — найти совпадения","Имена — подписи совпадений"},selected,
                (dialog,i,checked)->selected[i]=checked)
            .setNegativeButton("Отмена",null).setPositiveButton("Сохранить выбор",(dialog,which)->{
                if(!hasAccess()){update();return;}
                int choice=0;for(int i=0;i<flags.length;i++)if(selected[i])choice|=flags[i];
                choice=ContactDiscoveryConsent.current(ContactDiscoveryConsent.VERSION,choice);
                if(choice==0){consentStatus.setText("Выбери телефон или email для сверки. Без этого согласие не сохраняется.");return;}
                if(consent.edit().putInt("version",ContactDiscoveryConsent.VERSION).putInt("fields",choice).commit())updateConsent();
                else consentStatus.setText("Не удалось сохранить выбор.");
                // No network call: authenticated, verified matching adapter is not connected.
            }).show();
    }

    @Override protected void onResume(){super.onResume();update();}
    private boolean hasAccess(){return checkSelfPermission(Manifest.permission.READ_CONTACTS)==PackageManager.PERMISSION_GRANTED;}

    private void update(){
        if(!hasAccess()){
            // Revoking Android permission also cancels the saved field choices.
            if(selectedFields()!=0) consent.edit().remove("version").remove("fields").commit();
            updateConsent();
            access.setVisibility(View.VISIBLE);search.setEnabled(false);
            status.setText("Разреши чтение, чтобы увидеть контакты. Отдельное согласие нужно для сверки.");
            entries.clear();filtered.clear();adapter.notifyDataSetChanged();return;
        }
        access.setVisibility(View.GONE);search.setEnabled(true);
        if(loading)return;
        loading=true; status.setText("Открываю контакты…");
        reader.execute(()->{
            LinkedHashMap<String,Contact> loaded=new LinkedHashMap<>();
            boolean ok=true, more=false;
            // Read only the three required local fields plus the local ID for grouping.
            // Never log, persist or transmit contact records.
            try{
                for(boolean email:new boolean[]{false,true}){
                    try(Cursor rows=getContentResolver().query(email?Email.CONTENT_URI:Phone.CONTENT_URI,
                        new String[]{email?Email.CONTACT_ID:Phone.CONTACT_ID,email?Email.DISPLAY_NAME:Phone.DISPLAY_NAME,email?Email.ADDRESS:Phone.NUMBER},
                        null,null,(email?Email.CONTACT_ID:Phone.CONTACT_ID)+" ASC")){
                        if(rows==null){ok=false;break;}
                        for(int n=0;rows.moveToNext();n++){
                            if(n==LIMIT){more=true;break;}
                            String id=rows.getString(0), name=rows.getString(1), value=rows.getString(2);
                            if(id==null||value==null||value.trim().isEmpty())continue;
                            Contact item=loaded.get(id);
                            if(item==null){item=new Contact(name);loaded.put(id,item);}
                            (email?item.emails:item.phones).add(value.trim());
                        }
                    }
                }
            }catch(RuntimeException unavailable){ok=false;}
            final boolean available=ok, limited=more;
            runOnUiThread(()->{
                loading=false;if(isFinishing()||isDestroyed())return;
                if(!hasAccess()){update();return;}
                entries.clear();partial=limited;
                if(available){
                    entries.addAll(loaded.values());
                    entries.sort((a,b)->a.name.compareToIgnoreCase(b.name));
                }
                filter();
                if(!available)status.setText("Список Android недоступен.");
            });
        });
    }

    private void filter(){
        if(adapter==null)return;
        filtered.clear();if(!hasAccess()){adapter.notifyDataSetChanged();return;}
        String query=search.getText().toString().trim().toLowerCase(Locale.ROOT);
        for(Contact c:entries){
            boolean match=c.name.toLowerCase(Locale.ROOT).contains(query);
            if(!match)for(String v:c.phones)if(v.toLowerCase(Locale.ROOT).contains(query)){match=true;break;}
            if(!match)for(String v:c.emails)if(v.toLowerCase(Locale.ROOT).contains(query)){match=true;break;}
            if(match)filtered.add(c);
        }
        adapter.notifyDataSetChanged();
        status.setText((partial?"Часть записей · ":"")+"На телефоне: "+filtered.size()+ (query.isEmpty()?"":" из "+entries.size())+" · совпадения не проверены");
    }

    @Override public void onRequestPermissionsResult(int request,String[] permissions,int[] grants){
        super.onRequestPermissionsResult(request,permissions,grants);if(request==READ){update();updateConsent();}
    }
    @Override protected void onDestroy(){reader.shutdownNow();entries.clear();filtered.clear();super.onDestroy();}
}
