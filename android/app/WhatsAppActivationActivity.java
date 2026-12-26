package org.microcore.genesis.lab;

import android.app.Activity;
import android.content.res.ColorStateList;
import android.graphics.drawable.Drawable;
import android.view.Gravity;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.text.InputFilter;
import android.text.InputType;
import android.view.View;
import android.view.WindowManager;
import android.widget.*;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import static org.microcore.genesis.lab.HomeStyle.*;

/** Native activation pilot. Live access remains disabled until server capability v1 exists.
 * No SMS reading, no WhatsApp access, no network send on opening this screen.
 */
public final class WhatsAppActivationActivity extends ThemedActivity {
    private final WhatsAppActivationState flow=new WhatsAppActivationState();
    private final WhatsAppActivationHttp api=new WhatsAppActivationHttp();
    private final ExecutorService io=Executors.newSingleThreadExecutor();
    private final Handler handler=new Handler(Looper.getMainLooper());
    private WhatsAppSessionStore sessions;
    private TextView status,timer;
    private EditText phone,code;
    private Button check,request,verify,cancel;
    private boolean busy,dead,uncertain;
    private String pendingPhone="";
    private WhatsAppActivationState.Ticket pending;
    private int sequence;
    private long now(){return SystemClock.elapsedRealtime();}
    private final Runnable tick=new Runnable(){public void run(){if(dead)return;refresh();handler.postDelayed(this,1000);}};
    @Override public void onCreate(Bundle b){
        super.onCreate(b);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);LinearLayout body=new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);body.setBackgroundColor(ThemeStore.background(body.getContext(),BACK));body.setClipChildren(false);body.setClipToPadding(false);pad(body,14,12);scroll.addView(body);
        add(body,HomeStyle.sectionHeader(this,"Активация аккаунта","WhatsApp",this::finish),0);
        LinearLayout hero=new LinearLayout(this);hero.setGravity(Gravity.CENTER_VERTICAL);pad(hero,12,12);DashboardSurface.card(hero,22,false);
        FrameLayout badge=new FrameLayout(this);DashboardSurface.badge(badge,18,false);
        badge.addView(new HomeStyle.Icon(this,"contact",ACCENT),new FrameLayout.LayoutParams(dp(this,30),dp(this,30),Gravity.CENTER));
        hero.addView(badge,new LinearLayout.LayoutParams(dp(this,50),dp(this,50)));
        LinearLayout intro=new LinearLayout(this);intro.setOrientation(LinearLayout.VERTICAL);pad(intro,10,0);
        add(intro,label(this,"Подтвердите номер",17,INK,true),0);
        add(intro,label(this,"Код по вашему запросу. Переписку не читаем.",13,MUTED,false),3);
        hero.addView(intro,new LinearLayout.LayoutParams(0,-2,1));add(body,hero,12);
        LinearLayout server=card(body,"activity","Связь с сервером");
        status=label(this,"Сначала проверьте доступность сервера KARETA.",14,INK,false);status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);add(server,status,6);
        check=button(server,"activity","Проверить доступность сервера",this::checkCapabilities,true);
        LinearLayout form=card(body,"contact","Ваш телефон");
        phone=new EditText(this);phone.setHint("+7");phone.setContentDescription("Телефон с кодом страны");phone.setInputType(InputType.TYPE_CLASS_PHONE);phone.setSaveEnabled(false);phone.setId(View.generateViewId());phone.setFilters(new InputFilter[]{new InputFilter.LengthFilter(25)});field(phone);add(form,phone,8);
        request=button(form,"chat","Получить код через WhatsApp",this::request,true);
        LinearLayout confirm=card(body,"qr","Код подтверждения");
        code=new EditText(this);code.setInputType(InputType.TYPE_CLASS_NUMBER|InputType.TYPE_NUMBER_VARIATION_PASSWORD);code.setSaveEnabled(false);code.setId(View.generateViewId());code.setFilters(new InputFilter[]{new InputFilter.LengthFilter(8)});code.setHint("Введите код");field(code);add(confirm,code,8);
        timer=label(this,"",13,MUTED,false);add(confirm,timer,4);
        verify=button(confirm,"contact","Подтвердить код",this::verify,true);
        cancel=button(confirm,"activity","Отменить текущий запрос",this::cancelRequest,false);
        add(body,label(this,"Гермес использует тот же подтверждённый аккаунт.",12,MUTED,false),10);
        setContentView(scroll);sessions=new WhatsAppSessionStore(this);
        io.execute(()->{try{
            WhatsAppActivationContract.Session last=sessions.readLastVerified(System.currentTimeMillis());
            if(last!=null)runOnUiThread(()->{if(!dead&&sequence==0)status.setText("Последний подтверждённый аккаунт: "+last.masked+". Текущий доступ проверяет сервер.");});
        }catch(Exception ignored){}});
        refresh();handler.post(tick);
    }
    private LinearLayout card(LinearLayout body,String icon,String title){
        LinearLayout block=new LinearLayout(this);block.setOrientation(LinearLayout.VERTICAL);block.setClipChildren(false);block.setClipToPadding(false);
        pad(block,12,12);DashboardSurface.card(block,20,false);
        LinearLayout head=new LinearLayout(this);head.setGravity(Gravity.CENTER_VERTICAL);
        head.addView(new HomeStyle.Icon(this,icon,ACCENT),new LinearLayout.LayoutParams(dp(this,28),dp(this,28)));
        TextView heading=label(this,title,16,INK,true);heading.setAccessibilityHeading(true);pad(heading,8,0);head.addView(heading,new LinearLayout.LayoutParams(0,-2,1));
        add(block,head,0);add(body,block,12);return block;
    }
    private void field(EditText e){
        e.setTextSize(16);e.setTextColor(ThemeStore.foreground(this,INK));e.setHintTextColor(ThemeStore.foreground(this,MUTED));e.setMinHeight(dp(this,52));
        DashboardSurface.card(e,16,false);pad(e,12,10);e.setSingleLine(true);
    }
    private Button button(LinearLayout body,String icon,String text,Runnable action,boolean primary){
        Button b=new Button(this);b.setText(text);b.setAllCaps(false);b.setTextSize(14);b.setMinHeight(dp(this,52));b.setGravity(Gravity.CENTER_VERTICAL|Gravity.START);
        int normal=ThemeStore.foreground(this,primary?ACCENT:INK),muted=ThemeStore.foreground(this,MUTED);
        ColorStateList colors=new ColorStateList(new int[][]{new int[]{-android.R.attr.state_enabled},new int[]{}},new int[]{muted,normal});
        b.setTextColor(colors);b.setCompoundDrawableTintList(colors);b.setCompoundDrawablePadding(dp(this,9));
        int id=getResources().getIdentifier("ms_"+icon,"drawable",getPackageName());
        if(id!=0){Drawable d=getDrawable(id).mutate();d.setBounds(0,0,dp(this,24),dp(this,24));b.setCompoundDrawablesRelative(d,null,null,null);}
        if(primary)DashboardSurface.badge(b,16,true);else DashboardSurface.card(b,16,true);
        pad(b,12,10);b.setOnClickListener(v->action.run());add(body,b,8);return b;
    }
    private boolean current(int stamp){return !dead&&!isFinishing()&&sequence==stamp;}
    private void refresh(){
        WhatsAppActivationState.Phase p=flow.phase(now());
        if(p==WhatsAppActivationState.Phase.EXPIRED){code.setText("");timer.setText("Код просрочен. Запросите новый.");}
        else if(p==WhatsAppActivationState.Phase.CODE||p==WhatsAppActivationState.Phase.VERIFYING)
            timer.setText(flow.maskedPhone()+" · срок "+((flow.expiresIn(now())+999)/1000)+" с · повтор "+((flow.resendIn(now())+999)/1000)+" с");
        else timer.setText("");
        check.setEnabled(!busy&&!uncertain&&(p==WhatsAppActivationState.Phase.UNAVAILABLE||p==WhatsAppActivationState.Phase.READY||p==WhatsAppActivationState.Phase.EXPIRED));
        phone.setEnabled(!busy&&!uncertain&&(p==WhatsAppActivationState.Phase.READY||p==WhatsAppActivationState.Phase.EXPIRED));
        request.setEnabled(!busy&&(uncertain||flow.canRequest(now())));
        request.setText(uncertain?"Повторить тот же запрос":p==WhatsAppActivationState.Phase.CODE?"Запросить новый код":"Получить код через WhatsApp");
        code.setEnabled(!busy&&p==WhatsAppActivationState.Phase.CODE);
        verify.setEnabled(!busy&&p==WhatsAppActivationState.Phase.CODE);
        cancel.setEnabled(p!=WhatsAppActivationState.Phase.VERIFIED&&(busy||uncertain||p==WhatsAppActivationState.Phase.CODE||p==WhatsAppActivationState.Phase.EXPIRED));
    }
    private void checkCapabilities(){
        if(busy||uncertain)return;
        int stamp=++sequence;busy=true;flow.capabilities(0,false,false,0);
        status.setText("Проверяю доступность…");refresh();
        io.execute(()->{
            WhatsAppActivationContract.Capabilities cap=null;
            try{cap=api.capabilities();}catch(Exception ignored){}
            final WhatsAppActivationContract.Capabilities result=cap;
            runOnUiThread(()->{if(!current(stamp))return;busy=false;
                if(result!=null&&result.enabled){flow.capabilities(1,true,true,result.codeLength);code.setFilters(new InputFilter[]{new InputFilter.LengthFilter(result.codeLength)});status.setText("Сервер поддерживает ручное подтверждение. Введите свой номер.");}
                else{flow.capabilities(0,false,false,0);status.setText("Сервер активации недоступен или не поддерживает согласованный режим. Локальные функции работают.");}refresh();
            });
        });
    }
    private void request(){
        if(busy)return;
        if(!uncertain){
            String normalized=WhatsAppActivationState.normalizePhone(phone.getText().toString());
            if(normalized.isEmpty()){status.setText("Проверьте номер с международным кодом.");return;}
            pending=flow.request(normalized,now());
            if(pending==null)return;
            pendingPhone=normalized;code.setText("");
        }
        final WhatsAppActivationState.Ticket ticket=pending;final String to=pendingPhone;
        if(ticket==null||to.isEmpty())return;
        final int stamp=++sequence;busy=true;uncertain=false;
        status.setText("Отправляю явный запрос кода…");refresh();
        io.execute(()->{
            WhatsAppActivationContract.Challenge response=null;
            try{response=api.request(to,ticket);}catch(Exception ignored){}
            final WhatsAppActivationContract.Challenge result=response;
            runOnUiThread(()->{if(!current(stamp))return;busy=false;
                if(result!=null&&flow.accepted(ticket,result.id,result.masked,result.ttl,result.resend,now())){
                    pending=null;pendingPhone="";status.setText("Запрос принят сервером. Доставка подтверждается только появлением сообщения.");
                }else if(result==null){uncertain=true;status.setText("Нет подтверждения запроса. Можно повторить тот же запрос без создания нового ключа.");}
                else{pending=null;pendingPhone="";status.setText("Сервер вернул недопустимый ответ. Вход не подтверждён.");}
                refresh();
            });
        });
    }
    private void verify(){
        if(busy)return;
        final String otp=code.getText().toString();
        if(!flow.beginVerify(otp,now())){status.setText("Проверьте длину и срок кода.");return;}
        final WhatsAppActivationState.Ticket ticket=flow.currentTicket();
        final String challenge=flow.challenge();final int stamp=++sequence;
        busy=true;code.setText("");status.setText("Проверяю код на сервере…");refresh();
        io.execute(()->{
            WhatsAppActivationContract.Session response=null;
            try{response=api.verify(challenge,otp,ticket);}catch(Exception ignored){}
            final WhatsAppActivationContract.Session result=response;
            runOnUiThread(()->{if(!current(stamp))return;busy=false;
                if(result!=null&&flow.verifiedByServer(ticket,challenge,now())){
                    // No role grants here; only server verification and encrypted last session.
                    busy=true;status.setText("Номер подтверждён сервером. Защищаю сессию…");
                    // Keystore and file work never blocks the Android main thread.
                    io.execute(()->{
                        boolean stored=false;
                        try{sessions.save(result,System.currentTimeMillis());stored=true;}catch(Exception ignored){}
                        final boolean saved=stored;
                        runOnUiThread(()->{if(!current(stamp))return;busy=false;
                            status.setText(saved?"Номер подтверждён. Сессия сохранена защищённо. Доступ к функциям проверяется сервером.":"Номер подтверждён сервером, но сессию сохранить не удалось.");
                            refresh();
                        });
                    });
                }else{flow.verificationRejected(ticket,now());status.setText("Подтверждение не получено. Проверьте код или запросите новый после истечения срока.");}
                refresh();
            });
        });
    }
    private void cancelRequest(){
        if(flow.phase(now())==WhatsAppActivationState.Phase.VERIFIED)return;
        ++sequence;busy=false;uncertain=false;pending=null;pendingPhone="";flow.cancel();code.setText("");
        status.setText("Запрос отменён на телефоне. Уже отправленный код может поступить; он не активирует аккаунт сам.");refresh();
    }
    @Override protected void onDestroy(){dead=true;++sequence;handler.removeCallbacks(tick);pending=null;pendingPhone="";flow.cancel();if(code!=null)code.setText("");io.shutdownNow();super.onDestroy();}
}
