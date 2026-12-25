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

final class ContactsPane {
    private final Activity host;
    private boolean closed;
    ContactsPane(Activity host){this.host=host;}
    static final int READ = 50;
    private static final int LIMIT = 1000;
    private final ExecutorService reader = Executors.newSingleThreadExecutor();
    private final ArrayList<Contact> entries = new ArrayList<>(), filtered = new ArrayList<>();
    private BaseAdapter adapter;
    private TextView status, access, sync, consentStatus, revoke, matchStatus;
    private ContactDiscoveryProgress progress=ContactDiscoveryProgress.unchecked();
    private final ContactDiscoverySession discoverySession=new ContactDiscoverySession();
    private boolean consentBlocked;
    private EditText search;
    private SharedPreferences consent;
    private boolean loading, partial;
    private static final class Contact {
        final String name;
        final LinkedHashSet<String> phones=new LinkedHashSet<>(), emails=new LinkedHashSet<>();
        Contact(String name){this.name=name==null||name.trim().isEmpty()?"Без имени":name;}
    }

    View create() {
        consent=host.getSharedPreferences("contact-discovery-consent",Activity.MODE_PRIVATE);
        LinearLayout page = new LinearLayout(host);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setBackgroundColor(ThemeStore.background(page.getContext(),BACK));
        pad(page,16,6);
        LinearLayout consentCard=new LinearLayout(host);
        consentCard.setOrientation(LinearLayout.VERTICAL);
        surface(consentCard,PAPER,18,BORDER,false);
        consentCard.setElevation(dp(host,1));
        pad(consentCard,12,10);
        add(consentCard,label(host,"Кто уже в KARETA.KZ?",16,INK,true),0);
        consentStatus=label(host,"",13,MUTED,false);
        consentStatus.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        add(consentCard,consentStatus,5);
        matchStatus=label(host,progress.caption(),12,MUTED,false);
        matchStatus.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        add(consentCard,matchStatus,4);
        LinearLayout syncActions=new LinearLayout(host);
        syncActions.setGravity(Gravity.CENTER_VERTICAL);
        sync=action("Сверить контакты",true,this::requestDiscovery);
        syncActions.addView(sync,new LinearLayout.LayoutParams(0,-2,1));
        TextView settings=action("Поля",false,this::showConsent);
        settings.setContentDescription("Выбрать поля и согласие для сверки");
        LinearLayout.LayoutParams settingsSize=new LinearLayout.LayoutParams(-2,-2);
        settingsSize.leftMargin=dp(host,6);
        syncActions.addView(settings,settingsSize);
        add(consentCard,syncActions,6);
        revoke=action("Отозвать согласие",false,this::revokeConsent);
        add(consentCard,revoke,4);
        add(page,consentCard,8);

        search=new EditText(host);
        search.setSingleLine(true); search.setTextSize(14); search.setTextColor(ThemeStore.foreground(search.getContext(),INK));
        search.setHintTextColor(ThemeStore.foreground(search.getContext(),MUTED)); search.setHint("Имя, телефон или email");
        search.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        search.setImeOptions(android.view.inputmethod.EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING);
        search.setSaveEnabled(false);
        pad(search,14,8); search.setMinHeight(dp(host,48));
        surface(search,PAPER,24,BORDER,false);
        add(page,search,8);
        search.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int start,int count,int after){}
            public void onTextChanged(CharSequence s,int start,int before,int count){filter();}
            public void afterTextChanged(Editable s){}
        });
        status=label(host,"",13,MUTED,false);
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        add(page,status,6);
        access=action("Разрешить чтение контактов",false,
            () -> host.requestPermissions(new String[]{Manifest.permission.READ_CONTACTS},READ));
        add(page,access,6);
        ListView list=new ListView(host);
        list.setDivider(null); list.setDividerHeight(dp(host,4));
        list.setPadding(0,dp(host,4),0,dp(host,8));
        list.setClipToPadding(false);
        adapter=new BaseAdapter() {
            @Override public int getCount(){return filtered.size();}
            @Override public Object getItem(int i){return filtered.get(i);}
            @Override public long getItemId(int i){return i;}
            @Override public View getView(int i,View old,ViewGroup parent){
                Contact c=filtered.get(i);
                LinearLayout row=new LinearLayout(host);
                row.setGravity(Gravity.CENTER_VERTICAL);
                pad(row,10,8); surface(row,PAPER,14,0,true);
                TextView avatar=label(host,c.name.substring(0,c.name.offsetByCodePoints(0,1)).toUpperCase(Locale.ROOT),16,ACCENT,true);
                avatar.setGravity(Gravity.CENTER); surface(avatar,TINT,20,0,false);
                row.addView(avatar,new LinearLayout.LayoutParams(dp(host,40),dp(host,40)));
                LinearLayout copy=new LinearLayout(host); copy.setOrientation(LinearLayout.VERTICAL);
                TextView title=label(host,c.name,15,INK,true);
                title.setMaxLines(2); title.setEllipsize(android.text.TextUtils.TruncateAt.END);
                add(copy,title,0);
                add(copy,label(host,"Номера: "+c.phones.size()+" · email: "+c.emails.size(),12,MUTED,false),2);
                LinearLayout.LayoutParams size=new LinearLayout.LayoutParams(0,-2,1);
                size.leftMargin=dp(host,10);
                row.addView(copy,size);
                row.addView(new HomeStyle.Icon(host,"chevron",MUTED),new LinearLayout.LayoutParams(dp(host,22),dp(host,22)));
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
            new AlertDialog.Builder(host).setTitle(c.name).setMessage(info.toString()).setPositiveButton("Закрыть",null).show();
        });
        page.addView(list,new LinearLayout.LayoutParams(-1,0,1));
        page.setFocusableInTouchMode(true); page.requestFocus();
        updateConsent();
        return page;
    }

    private TextView action(String title,boolean primary,Runnable run){
        TextView b=label(host,title,14,primary?PAPER:ACCENT,true);
        b.setGravity(Gravity.CENTER); b.setMinHeight(dp(host,48)); pad(b,8,6);
        b.setMaxLines(2); b.setEllipsize(android.text.TextUtils.TruncateAt.END);
        surface(b,primary?GRAPHITE:PAPER,14,primary?0:BORDER,true);
        b.setFocusable(true); b.setOnClickListener(v->run.run()); return b;
    }

    private int selectedFields(){
        if(consentBlocked)return 0;
        return ContactDiscoveryConsent.current(consent.getInt("version",0),consent.getInt("fields",0));
    }

    private void resetDiscovery(){
        discoverySession.revoke();
        progress=ContactDiscoveryProgress.unchecked();
        renderMatchProgress();
    }

    private void revokeConsent(){
        // Fail closed immediately, even if local preference persistence fails.
        resetDiscovery();consentBlocked=true;
        if(consent.edit().remove("version").remove("fields").commit()){
            updateConsent();
            consentStatus.setText("Согласие отозвано. Разрешённые поля и результат сверки очищены на устройстве.");
        }else{
            updateConsent();
            revoke.setVisibility(View.VISIBLE);
            consentStatus.setText("Сверка остановлена. Не удалось сохранить отзыв; повтори действие.");
        }
    }

    private void updateConsent(){
        int mask=selectedFields();
        // No authenticated contact-matching adapter is connected in this build.
        discoverySession.configure(ContactDiscoveryConsent.VERSION,mask,hasAccess(),false,false);
        if(mask==0){
            consentStatus.setText("Выбери поля для будущей сверки. Сейчас данные не передаются.");
            sync.setText("Сверить контакты");
            revoke.setVisibility(View.GONE);
        }else{
            String fields=((mask&ContactDiscoveryConsent.PHONE)!=0?"телефоны; ":"")+
                ((mask&ContactDiscoveryConsent.EMAIL)!=0?"email; ":"")+
                ((mask&ContactDiscoveryConsent.NAME)!=0?"имена; ":"");
            consentStatus.setText("Разрешённые поля: "+fields.substring(0,fields.length()-2)+".");
            sync.setText("Сверить контакты");
            revoke.setVisibility(View.VISIBLE);
        }
        renderMatchProgress();
    }

    private void renderMatchProgress(){
        if(matchStatus==null)return;
        String text=progress.caption();
        if(progress.verifiedAt>0)text+=" · "+java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.SHORT,java.text.DateFormat.SHORT)
            .format(new java.util.Date(progress.verifiedAt));
        matchStatus.setText(text);
    }

    private void requestDiscovery(){
        if(!hasAccess()||selectedFields()==0){showConsent();return;}
        // Both capabilities must come from a verified adapter; until then begin() is
        // guaranteed to return null and no batch is prepared.
        discoverySession.configure(ContactDiscoveryConsent.VERSION,selectedFields(),hasAccess(),false,false);
        ContactDiscoverySession.Permit permit=discoverySession.begin();
        if(permit!=null) discoverySession.revoke(); // no sender connected in this build
        progress=ContactDiscoveryProgress.unavailable();
        renderMatchProgress();
    }

    private void showConsent(){
        if(!hasAccess()){
            new AlertDialog.Builder(host).setTitle("Сначала доступ Android")
                .setMessage("Разрешение на чтение не означает разрешение на передачу данных.")
                .setNegativeButton("Отмена",null).setPositiveButton("Разрешить чтение",(d,w)->
                    host.requestPermissions(new String[]{Manifest.permission.READ_CONTACTS},READ)).show(); return;
        }
        int mask=selectedFields();
        int[] flags={ContactDiscoveryConsent.PHONE,ContactDiscoveryConsent.EMAIL,ContactDiscoveryConsent.NAME};
        boolean[] selected={(mask&flags[0])!=0,(mask&flags[1])!=0,(mask&flags[2])!=0};
        new AlertDialog.Builder(host).setTitle("Разрешить сверку с KARETA.KZ?")
            .setMultiChoiceItems(new String[]{"Телефоны — найти совпадения","Email — найти совпадения","Имена — подписи совпадений"},selected,
                (dialog,i,checked)->selected[i]=checked)
            .setNegativeButton("Отмена",null).setPositiveButton("Сохранить выбор",(dialog,which)->{
                if(!hasAccess()){update();return;}
                int choice=0;for(int i=0;i<flags.length;i++)if(selected[i])choice|=flags[i];
                choice=ContactDiscoveryConsent.current(ContactDiscoveryConsent.VERSION,choice);
                if(choice==0){revokeConsent();return;}
                resetDiscovery();consentBlocked=true;
                if(consent.edit().putInt("version",ContactDiscoveryConsent.VERSION).putInt("fields",choice).commit()){
                    consentBlocked=false;updateConsent();
                }
                else {updateConsent();revoke.setVisibility(View.VISIBLE);consentStatus.setText("Не удалось сохранить выбор. Сверка остановлена.");}
                // No network call: authenticated, verified matching adapter is not connected.
            }).show();
    }

    void refresh(){if(!closed)update();}
    private boolean hasAccess(){return host.checkSelfPermission(Manifest.permission.READ_CONTACTS)==PackageManager.PERMISSION_GRANTED;}

    private void update(){
        if(!hasAccess()){
            // Revoking Android permission also cancels the saved field choices.
            if(consent.getInt("fields",0)!=0){
                revokeConsent();
            }else{
                resetDiscovery();updateConsent();
            }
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
                    try(Cursor rows=host.getContentResolver().query(email?Email.CONTENT_URI:Phone.CONTENT_URI,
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
            host.runOnUiThread(()->{
                loading=false;if(closed||host.isFinishing()||host.isDestroyed())return;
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

    void permissionResult(int request){
        if(!closed && request==READ){update();updateConsent();}
    }
    void close(){closed=true;discoverySession.revoke();progress=ContactDiscoveryProgress.unchecked();
        reader.shutdownNow();entries.clear();filtered.clear();}
}
