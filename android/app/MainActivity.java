package org.microcore.genesis.lab;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.Manifest;
import android.widget.Toast;
import android.view.Gravity;
import android.view.View;
import android.graphics.Color;
import static org.microcore.genesis.lab.HomeStyle.*;
import java.util.TreeSet;
import java.util.Set;
import java.util.Arrays;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.content.SharedPreferences;
import android.text.InputFilter;
import android.text.InputType;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.io.File;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class MainActivity extends ThemedActivity {
    private static final ExecutorService WORKER = Executors.newSingleThreadExecutor();
    private static final ExecutorService CATALOG_GUIDE_IO=Executors.newSingleThreadExecutor();
    private static native String nativeStatus(String stateDirectory, boolean append);
    private static native String nativeExchange(String stateDirectory, String peer, String address, boolean sending);
    private static native String nativeRecover(String directory, String peer, String oldRoute);
    private static native boolean nativePair(String stateDirectory, String peer, String address, String invitation);
    static native String nativeSavedLabOrder(String directory, String peer, String local);
    private LinearLayout labReceipt;
    private LinearLayout homeColumn, communityColumn;
    private ScrollView sectionScroll;
    private View sharedNavigation,lowerBack,liveRoot;
    private Runnable activeLowerBack;
    private final android.view.ViewTreeObserver.OnGlobalLayoutListener sectionBackLayout=this::syncSectionBack;
    private android.widget.FrameLayout sectionHost;
    private static final int HOME_TAB=MainTabModel.HOME, MASTERS_TAB=MainTabModel.MASTERS, SERVICES_TAB=MainTabModel.SERVICES, COMMUNITY_TAB=MainTabModel.COMMUNITY, ACCOUNT_TAB=MainTabModel.ACCOUNT;
    private final View[] navTabs=new View[MainTabModel.COUNT];
    private int currentTab=HOME_TAB;
    private MasterPane masterPane;
    private WorldPane worldPane;
    private boolean shopsVisible;
    private MasterPane organizationPane;
    private CatalogPane catalogPane;
    private ArchivePane archivePane,servicesTabPane;
    private Bundle servicesTabState;
    private boolean mapVisible;
    private boolean archiveReturnCatalog,archiveReturnMaster,archiveReturnOrganization,archiveReturnWorld;
    private ShellMetrics metrics;
    private CityMapPane mapPane;
    private ContactsPane contactsPane;
    private Bundle mapSavedState, masterSavedState;
    private boolean routeRequested=true;
    private int homeScroll, communityScroll;
    private int communityFilter;
    private LinearLayout communityCards;
    private TextView[] communityChips;
    private TextView labReceiptStatus;
    private long labReceiptRead;
    private TextView status;
    private TextView networkStatus;
    private Button pull;
    private Button send;
    private EditText peer;
    private EditText address;
    private Button add;
    private LinearLayout platforms;
    private static final int SCAN = 40;
    private static final int CAMERA = 41;
    private static final int FIRST_ACCESS=42, CITY_ACCESS=43, SCAN_SERVER=44, CAMERA_SERVER=45, CHAT_SCREEN=46, HERMES_INTAKE=47;
    private CityLocation cityLocation;
    private View cityControl;
    private HermesRevealLayout hermesBar;
    private android.animation.ValueAnimator hermesAnimator;
    private boolean hermesShown=true,hermesHomeContext=true,hermesSwipe,tabSwipe,hermesDragging;
    private float hermesX,hermesY,hermesStart;
    private SharedPreferences cityPrefs(){return getPreferences(MODE_PRIVATE);}
    private LinearLayout menuContent;
    private ScrollView accountScrollView;
    private int accountScroll;
    private boolean themeRebuild;
    private ThemeChooserDialog themeChooser;
    private BodyFontDialog bodyFontDialog;
    private FirstAccessDialog firstAccessDialog;
    private LaunchIntroDialog launchIntro;
    private FirstSetupDialog firstSetup;
    private android.app.Dialog menuDialog,platformsDialog;
    private KaretaModal burgerModal,appSettingsModal,mapSettingsModal,rulesModal,qrModal,platformRemoveModal;
    private CityPicker cityPicker;
    private KaretaModal noticesModal;
    private ReferenceStorageDialog referenceStorage;
    private static final String[] OPEN_SITES = {"kareta.kz", "vseuslugi.kz", "electric.kz"};
    private Button trust;
    private Button forget;
    private TextView autoStatus;
    private TextView connectionTitle, probeEvidence;
    private Button checkConnection;
    private LinearLayout diagnostics;
    private TextView diagnosticToggle;
    private static final String[] SITE_NAMES = {"Карета", "ВсеУслуги", "Electric"};
    private static final String[] SITE_ICONS = {"car", "tools", "chip"};
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final ReconnectPlan retry = new ReconnectPlan();
    private final Runnable reconnect = this::autoPull;
    private boolean visible,refreshReferencesAfterStop;
    private final RegistryQueryEpoch catalogGuideEpoch=new RegistryQueryEpoch();
    private TextView catalogGuideCaption,catalogGuideButton;
    private boolean busy;
    private String localId;
    private String trustedId;
    private String trustedRoute;
    private long generation;
    private long nextDiscovery;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        cityLocation=new CityLocation(this);
        metrics=ShellMetrics.of(getResources().getConfiguration().screenWidthDp,getResources().getConfiguration().fontScale);
        getWindow().setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN | android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        LinearLayout column = new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);
        pad(column, 16, 6);
        column.setPadding(dp(this,16),dp(this,6),dp(this,16),dp(this,14));
        column.setClipChildren(false);
        column.setClipToPadding(false);
        LivePalette.fill(column,BACK);

        homeColumn = column;
        LinearLayout sharedHead = new LinearLayout(this);
        sharedHead.setOrientation(LinearLayout.VERTICAL);
        pad(sharedHead, metrics.outer, 4);
        sharedHead.setElevation(dp(this,2));
        LivePalette.fill(sharedHead,BACK);
        sharedHead.setClipChildren(false);
        sharedHead.setClipToPadding(false);
        renderSharedHeader(sharedHead);
        renderHermes(column);
        menuContent = new LinearLayout(this);
        menuContent.setOrientation(LinearLayout.VERTICAL);
        pad(menuContent, 16, 12);
        // Independent platforms are reachable from the account, not the settings-only burger.
        platforms = new LinearLayout(this);
        platforms.setOrientation(LinearLayout.VERTICAL);
        renderPlatforms();

        LinearLayout connectionCard = new LinearLayout(this);
        connectionCard.setOrientation(LinearLayout.VERTICAL);
        pad(connectionCard, 14, 12);
        DashboardSurface.card(connectionCard,16,false);
        mediaRow(connectionCard, "activity", "Связь с устройствами", INK, TINT);
        connectionTitle = label(this, "Нет подключённого узла", 16, INK, true);
        connectionTitle.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        add(connectionCard, connectionTitle, 8);
        autoStatus = label(this, "Для сопряжения отсканируй QR приглашения.", 13, MUTED, false);
        add(connectionCard, autoStatus, 3);
        probeEvidence = label(this, "", 13, MUTED, false);
        probeEvidence.setVisibility(View.GONE);
        add(connectionCard, probeEvidence, 6);
        checkConnection = new Button(this);LivePalette.nativeButton(checkConnection);
        checkConnection.setText("Проверить тестовую связь");
        checkConnection.setEnabled(false);
        checkConnection.setOnClickListener(v -> {
            if (visible && !busy && trustedId != null && currentLabPair(trustedId, localId)) {
                handler.removeCallbacks(reconnect);
                autoPull();
            }
        });
        add(connectionCard, checkConnection, 6);
        add(menuContent, connectionCard, 14);


        diagnosticToggle = label(this, "Диагностика  ▾", 15, ACCENT, true);
        pad(diagnosticToggle, 14, 14);
        DashboardSurface.card(diagnosticToggle,14,true);
        diagnosticToggle.setMinHeight(dp(this,48));
        diagnosticToggle.setOnClickListener(view -> expandDiagnostics(diagnostics.getVisibility() != View.VISIBLE));
        add(menuContent, diagnosticToggle, 12);
        diagnostics = new LinearLayout(this);
        diagnostics.setOrientation(LinearLayout.VERTICAL);
        pad(diagnostics, 14, 12);
        DashboardSurface.card(diagnostics,14,false);
        add(menuContent, diagnostics, 8);
        diagnostics.setVisibility(View.GONE);

        status = new TextView(this);LivePalette.text(status,INK);
        status.setTextIsSelectable(true);
        status.setPadding(0, dp(this,8), 0, dp(this,8));
        diagnostics.addView(status);
        add = new Button(this);LivePalette.nativeButton(add);
        add.setText("Записать тестовое событие");
        add.setOnClickListener(view -> refresh(true));
        diagnostics.addView(add);

        peer = field("Публичный ID Linux-узла", 64);
        address = field("IPv4 и UDP-порт, например 192.168.1.10:9933", 21);
        diagnostics.addView(peer);
        diagnostics.addView(address);
        networkStatus = new TextView(this);LivePalette.text(networkStatus,INK);
        pull = new Button(this);LivePalette.nativeButton(pull);
        pull.setText("Получить тестовое событие");
        pull.setOnClickListener(view -> exchange(false));
        diagnostics.addView(pull);
        send = new Button(this);LivePalette.nativeButton(send);
        send.setText("Отправить тестовое событие");
        send.setOnClickListener(view -> exchange(true));
        diagnostics.addView(send);
        diagnostics.addView(networkStatus);
        trust = new Button(this);LivePalette.nativeButton(trust);
        trust.setText("Доверять узлу и подключаться автоматически");
        trust.setOnClickListener(view -> saveTrust());
        diagnostics.addView(trust);
        forget = new Button(this);LivePalette.nativeButton(forget);
        forget.setText("Отключить автоподключение");
        forget.setOnClickListener(view -> clearTrust());
        diagnostics.addView(forget);
        Button catalogRoute = new Button(this);LivePalette.nativeButton(catalogRoute);
        catalogRoute.setText("Разрешить загрузку справочников (пилот)");
        catalogRoute.setOnClickListener(view -> openCatalogSetup());
        diagnostics.addView(catalogRoute);
        add(diagnostics, hermesAction("route", "Учебный пример на телефоне", false,
            () -> startActivity(new Intent(this, OrderLabActivity.class))), 8);
        renderLabReceipt(diagnostics);
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setClipToPadding(true);
        scroll.setClipChildren(true);
        LivePalette.fill(scroll,BACK);
        scroll.addView(column);
        sectionScroll = scroll;
        LinearLayout screen = new LinearLayout(this);
        screen.setOrientation(LinearLayout.VERTICAL);
        LivePalette.fill(screen,BACK);
        screen.setClipChildren(false);
        screen.setClipToPadding(false);
        screen.addView(sharedHead,new LinearLayout.LayoutParams(-1,-2));
        sectionHost=new android.widget.FrameLayout(this);
        sectionHost.setClipChildren(true);sectionHost.setClipToPadding(true);
        sectionHost.addView(scroll,new android.widget.FrameLayout.LayoutParams(-1,-1));
        screen.addView(sectionHost,new LinearLayout.LayoutParams(-1,0,1f));
        LinearLayout.LayoutParams navSize = new LinearLayout.LayoutParams(-1,-2);
        navSize.setMargins(dp(this,metrics.navMargin),dp(this,4),dp(this,metrics.navMargin),dp(this,8));
        View navigation=bottomNavigation();sharedNavigation=navigation;
        lowerBack=buildLowerBack();
        LinearLayout.LayoutParams backSize=new LinearLayout.LayoutParams(-2,dp(this,48));
        backSize.gravity=Gravity.RIGHT;backSize.rightMargin=dp(this,metrics.navMargin+4);
        backSize.leftMargin=dp(this,metrics.navMargin);backSize.topMargin=dp(this,2);
        screen.addView(lowerBack,backSize);
        screen.addView(navigation,navSize);
        sectionHost.getViewTreeObserver().addOnGlobalLayoutListener(sectionBackLayout);
        screen.setOnApplyWindowInsetsListener((view, insets) -> {
            ThemeStore.protectNavigation(view,insets);
            // A 320x640 phone with IME has only about half of its height.
            // Preserve the editable section instead of measuring the fixed
            // masthead and navigation above it and ejecting focus from search.
            boolean keyboard;
            int left=insets.getSystemWindowInsetLeft(),top=insets.getSystemWindowInsetTop();
            int right=insets.getSystemWindowInsetRight(),bottom=insets.getSystemWindowInsetBottom();
            if(android.os.Build.VERSION.SDK_INT>=30){
                keyboard=insets.isVisible(android.view.WindowInsets.Type.ime());
                android.graphics.Insets area=insets.getInsets(android.view.WindowInsets.Type.systemBars()
                        |android.view.WindowInsets.Type.displayCutout()|android.view.WindowInsets.Type.ime());
                left=area.left;top=area.top;right=area.right;bottom=area.bottom;
            }else keyboard=bottom>insets.getStableInsetBottom()+dp(this,80);
            int shellVisibility=keyboard?View.GONE:View.VISIBLE;
            if(sharedHead.getVisibility()!=shellVisibility)sharedHead.setVisibility(shellVisibility);
            if(navigation.getVisibility()!=shellVisibility)navigation.setVisibility(shellVisibility);
            view.setPadding(left,top,right,bottom);
            return insets.consumeSystemWindowInsets();
        });
        liveRoot=screen;setContentView(screen);
        screen.requestApplyInsets();
        if(savedInstanceState!=null){
            communityFilter=savedInstanceState.getInt("community_filter")>=2?2:1;
            homeScroll=savedInstanceState.getInt("home_scroll");
            accountScroll=savedInstanceState.getInt("account_scroll");
            communityScroll=savedInstanceState.getInt("community_scroll");
            mapSavedState=savedInstanceState.getBundle("map_state");
            servicesTabState=savedInstanceState.getBundle("services_tab");
            masterSavedState=savedInstanceState.getBundle("master_state");
            routeRequested=savedInstanceState.getBoolean("route_mode",true);
            int savedTab=MainTabModel.restore(savedInstanceState.getInt("main_tab",savedInstanceState.getBoolean("community_visible")?COMMUNITY_TAB:HOME_TAB));
            if(savedTab!=HOME_TAB){int restoredHome=homeScroll;showTab(savedTab);homeScroll=restoredHome;}
            else sectionScroll.post(()->sectionScroll.scrollTo(0,homeScroll));
            if(savedInstanceState.getString("world_category")!=null){
                String wc=savedInstanceState.getString("world_category"),wo=savedInstanceState.getString("world_object");
                openWorld(wc,wo);
                if(worldPane!=null)worldPane.restoreViewport(new WorldViewportState(wc,wo,savedInstanceState.getInt("world_scroll"),savedInstanceState.getInt("world_list_scroll")));
            }
            else if(savedInstanceState.getBoolean("shops_open"))openShops();
            if(savedInstanceState.getBundle("catalog_pane")!=null)showCatalogPane("",-1,savedInstanceState.getBundle("catalog_pane"));
            if(savedInstanceState.getBundle("archive_pane")!=null)openArchive(ArchiveCatalog.SERVICES,savedInstanceState.getBundle("archive_pane"));
            else if(savedInstanceState.getBoolean("map_open")){
                if(currentTab==MASTERS_TAB)openMasterMap();else openMap(routeRequested);
            }
            else if(savedInstanceState.getBoolean("contacts_open")&&currentTab==ACCOUNT_TAB)chooseContact();
            setHermesVisible(savedInstanceState.getBoolean("hermes_shown",true));
        }
        refresh(false);
        if(savedInstanceState==null||!savedInstanceState.getBoolean("theme_rebuild"))CatalogStore.get(this).refreshKareta(false, null);
        FirstLaunchPolicy.Step initial=FirstLaunchPolicy.decide(cityPrefs().getBoolean("first_intro_v1",false),cityPrefs().getBoolean("first_access_v2",false),ThemeStore.setupRole(this));
        if(initial==FirstLaunchPolicy.Step.INTRO)showLaunchIntro();
        else if(initial==FirstLaunchPolicy.Step.SETUP)showFirstSetup(savedInstanceState==null?null:savedInstanceState.getBundle("first_setup_draft"));
        else if(initial==FirstLaunchPolicy.Step.ACCESS)showFirstAccess(true);
    }

    private View buildLowerBack(){
        LinearLayout action=new LinearLayout(this);
        action.setGravity(Gravity.CENTER);pad(action,14,4);action.setMinimumWidth(dp(this,112));
        DashboardSurface.card(action,12,true);
        TextView arrow=label(this,"‹",25,ACCENT,true);
        action.addView(arrow,new LinearLayout.LayoutParams(dp(this,25),-2));
        TextView title=label(this,"Назад",15,ACCENT,true);
        action.addView(title,new LinearLayout.LayoutParams(-2,-2));
        action.setContentDescription("Назад");action.setFocusable(true);
        action.setOnClickListener(v->{syncSectionBack();Runnable run=activeLowerBack;if(run!=null)run.run();});
        action.setVisibility(View.GONE);return action;
    }
    private void collectSectionBack(View view,java.util.ArrayList<View> result){
        // An intentionally relocated control is GONE, but remains in the
        // active pane. Detect its exact callback before checking own visibility.
        if(view.getTag() instanceof HomeStyle.SectionBackAction){result.add(view);return;}
        if(view.getVisibility()!=View.VISIBLE||!(view instanceof android.view.ViewGroup))return;
        android.view.ViewGroup group=(android.view.ViewGroup)view;
        for(int i=0;i<group.getChildCount();i++)collectSectionBack(group.getChildAt(i),result);
    }
    private void syncSectionBack(){
        syncHermesContext();
        if(sectionHost==null||sharedNavigation==null||lowerBack==null)return;
        java.util.ArrayList<View> actions=new java.util.ArrayList<>();
        collectSectionBack(sectionHost,actions);
        boolean overlay=archivePane!=null||catalogPane!=null||worldPane!=null||mapVisible||contactsPane!=null||shopsVisible||organizationPane!=null;
        int mode=SectionBackPolicy.choose(sharedNavigation.getVisibility()==View.VISIBLE,actions.size(),overlay);
        boolean relocated=mode==SectionBackPolicy.REPLACE_ONE;
        for(View action:actions){
            int wanted=relocated?View.GONE:View.VISIBLE;
            if(action.getVisibility()!=wanted)action.setVisibility(wanted);
        }
        activeLowerBack=relocated?((HomeStyle.SectionBackAction)actions.get(0).getTag()).run:
            mode==SectionBackPolicy.FALLBACK?this::onBackPressed:null;
        int wanted=activeLowerBack==null?View.GONE:View.VISIBLE;
        if(lowerBack.getVisibility()!=wanted)lowerBack.setVisibility(wanted);
    }

    private View bottomNavigation() {
        LinearLayout bar = new LinearLayout(this);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        pad(bar, metrics.navPad, 6);
        bar.setClipChildren(false);bar.setClipToPadding(false);
        DashboardSurface.card(bar,20,false);
        for(int i=0;i<MainTabModel.COUNT;i++){
            final int tab=i;
            navTabs[i]=mapShortcut(MainTabModel.icon(i),MainTabModel.name(i),()->{

                if(tab==MASTERS_TAB&&currentTab==MASTERS_TAB&&catalogPane==null&&archivePane==null&&masterPane!=null&&masterPane.back())return;
                showTab(tab);
            });
            LinearLayout.LayoutParams tabSize=tileParams(false);
            if(i>0)tabSize.leftMargin=dp(this,metrics.navGap());
            bar.addView(navTabs[i],tabSize);
        }
        selectNav();
        return bar;
    }

    private void renderSharedHeader(LinearLayout column) {
        LinearLayout masthead = new LinearLayout(this);
        masthead.setOrientation(metrics.stackedHeader?LinearLayout.VERTICAL:LinearLayout.HORIZONTAL);
        masthead.setGravity(Gravity.CENTER);
        pad(masthead, metrics.headerPad, 4);
        DashboardSurface.card(masthead,20,false);
        int officialLogo=getResources().getIdentifier("kareta_logo_full","drawable",getPackageName());
        android.widget.ImageView logo=new android.widget.ImageView(this);
        logo.setImageResource(officialLogo!=0?officialLogo:getResources().getIdentifier("kareta_placeholder","drawable",getPackageName()));
        logo.setScaleType(android.widget.ImageView.ScaleType.FIT_CENTER);
        logo.setPadding(dp(this,5),dp(this,3),dp(this,5),dp(this,3));
        // Approved transparent logo includes dark graphite lettering. Keep its
        // exact bitmap unchanged and provide a deliberately light brand plaque
        // in graphite mode rather than tinting or losing the lettering.
        LivePalette.bind(logo,"background",v->{if(ThemeStore.palette(v.getContext()).dark)
            v.setBackground(new CeramicDrawable(v.getContext(),12,0xfffaf9f7,0xffefeeeb,0xffddd9d4,0xffffffff));
            else v.setBackground(null);});
        logo.setContentDescription("KARETA.KZ. Главная");
        logo.setOnClickListener(v->showTab(HOME_TAB));
        logo.setFocusable(true);
        masthead.addView(logo,metrics.stackedHeader?new LinearLayout.LayoutParams(-1,dp(this,44)):new LinearLayout.LayoutParams(0,dp(this,44),1));
        LinearLayout actions=new LinearLayout(this);
        actions.setGravity(Gravity.CENTER);
        actions.addView(headerIcon("person","Локальный профиль",this::localProfile),new LinearLayout.LayoutParams(dp(this,metrics.button),dp(this,48)));
        cityControl=headerIcon("pin","Выбрать город",this::showCityChoice);
        updateCityIcon(cityCaption());
        actions.addView(cityControl,new LinearLayout.LayoutParams(dp(this,metrics.button),dp(this,48)));
        actions.addView(headerIcon("bell","Уведомления",this::localNotices),new LinearLayout.LayoutParams(dp(this,metrics.button),dp(this,48)));
        actions.addView(headerIcon("menu","Меню настроек",this::openMenu),new LinearLayout.LayoutParams(dp(this,metrics.button),dp(this,48)));
        masthead.addView(actions,new LinearLayout.LayoutParams(-2,-2));
        add(column,masthead,0);
        LinearLayout hero=new LinearLayout(this);
        hero.setOrientation(metrics.stackedHermes?LinearLayout.VERTICAL:LinearLayout.HORIZONTAL);
        hero.setGravity(Gravity.CENTER_VERTICAL);
        pad(hero,metrics.heroPad,6);
        DashboardSurface.card(hero,24,false);
        hero.addView(searchSurface("Расскажите Гермесу",true),metrics.stackedHermes?new LinearLayout.LayoutParams(-1,-2):new LinearLayout.LayoutParams(0,-2,1));
        LinearLayout shortcuts=new LinearLayout(this);
        shortcuts.setGravity(Gravity.END|Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams chatSize=new LinearLayout.LayoutParams(dp(this,48),dp(this,48));
        chatSize.leftMargin=dp(this,metrics.heroGap);
        shortcuts.addView(heroShortcut("chat","Чаты Гермеса",()->openChat(false)),chatSize);
        LinearLayout.LayoutParams qrSize=new LinearLayout.LayoutParams(dp(this,48),dp(this,48));
        qrSize.leftMargin=dp(this,metrics.heroGap);
        shortcuts.addView(heroShortcut("qr","QR площадки",this::startScan),qrSize);
        LinearLayout.LayoutParams shortcutSize=new LinearLayout.LayoutParams(metrics.stackedHermes?-1:-2,-2);
        if(metrics.stackedHermes)shortcutSize.topMargin=dp(this,metrics.heroGap);
        hero.addView(shortcuts,shortcutSize);
        hermesBar=new HermesRevealLayout(this,dp(this,8));
        hermesBar.addView(hero,new android.widget.FrameLayout.LayoutParams(-1,-2));
        add(column,hermesBar,0);
    }

    private void showLaunchIntro(){
        launchIntro=new LaunchIntroDialog(this);
        launchIntro.show(()->{
            if(!cityPrefs().edit().putBoolean("first_intro_v1",true).commit()){
                Toast.makeText(this,"Не удалось сохранить начало. Повторите после перезапуска.",Toast.LENGTH_LONG).show();
                showLaunchIntro();return;
            }
            showFirstSetup(null);
        });
    }
    private void showFirstSetup(Bundle restored){
        firstSetup=new FirstSetupDialog(this,restored);
        firstSetup.show(choice->{
            ThemeStore.Change result=ThemeStore.completeSetup(this,choice);
            if(result==ThemeStore.Change.FAILED)return false;
            // First-run visual/font initialization precedes Main use; never changes authority.
            themeRebuild=true;handler.post(()->{if(!isFinishing()&&!isDestroyed())recreate();});return true;
        },this::showLaunchIntro);
    }
    private void showFirstAccess(){showFirstAccess(false);}
    private void showFirstAccess(boolean initial){
        if(firstAccessDialog==null)firstAccessDialog=new FirstAccessDialog(this);
        firstAccessDialog.show(()->{
                cityPrefs().edit().putBoolean("first_access_v2",true).apply();
                java.util.ArrayList<String> missing=new java.util.ArrayList<>();
                for(String permission:new String[]{Manifest.permission.CAMERA,Manifest.permission.READ_CONTACTS,Manifest.permission.ACCESS_COARSE_LOCATION})if(checkSelfPermission(permission)!=PackageManager.PERMISSION_GRANTED)missing.add(permission);
                if(android.os.Build.VERSION.SDK_INT>=33&&checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED)missing.add(Manifest.permission.POST_NOTIFICATIONS);
                if(missing.isEmpty())afterFirstAccess();else requestPermissions(missing.toArray(new String[0]),FIRST_ACCESS);
            },()->cityPrefs().edit().putBoolean("first_access_v2",true).apply(),initial);
    }
    private void afterFirstAccess(){
        if(checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION)==PackageManager.PERMISSION_GRANTED){cityPrefs().edit().putBoolean("city_auto",true).apply();detectCity();}
        if(contactsPane!=null)contactsPane.refresh();
    }
    private void cancelHermesAnimation(){
        if(hermesAnimator!=null){hermesAnimator.cancel();hermesAnimator=null;}
    }
    private boolean innerSurface(){
        return worldPane!=null||shopsVisible||organizationPane!=null||catalogPane!=null||archivePane!=null||mapVisible||contactsPane!=null;
    }
    private boolean hermesAvailable(){
        return MainTabModel.hermesAvailable(currentTab,innerSurface());
    }
    private void syncHermesContext(){
        boolean next=hermesAvailable();
        if(next==hermesHomeContext)return;
        hermesHomeContext=next;
        cancelHermesAnimation();
        hermesSwipe=false;tabSwipe=false;hermesDragging=false;
        if(hermesBar!=null)hermesBar.setReveal(next&&hermesShown?1f:0f);
    }
    private void setHermesVisible(boolean show){
        cancelHermesAnimation();
        hermesShown=show;hermesHomeContext=hermesAvailable();
        if(hermesBar!=null)hermesBar.setReveal(hermesHomeContext&&show?1f:0f);
    }
    private void settleHermes(boolean show){
        cancelHermesAnimation();
        if(!hermesAvailable()){syncHermesContext();return;}
        hermesShown=show;
        if(hermesBar==null)return;
        float target=show?1f:0f;
        if(hermesBar.reveal()==target)return;
        hermesAnimator=android.animation.ValueAnimator.ofFloat(hermesBar.reveal(),target);
        hermesAnimator.setDuration(160L);
        hermesAnimator.addUpdateListener(a->hermesBar.setReveal((Float)a.getAnimatedValue()));
        hermesAnimator.start();
    }
    @Override public boolean dispatchTouchEvent(android.view.MotionEvent event){
        int action=event.getActionMasked();
        float d=getResources().getDisplayMetrics().density;
        if(action==android.view.MotionEvent.ACTION_DOWN){
            android.graphics.Rect bounds=new android.graphics.Rect();
            android.view.accessibility.AccessibilityManager accessibility=(android.view.accessibility.AccessibilityManager)getSystemService(ACCESSIBILITY_SERVICE);
            hermesX=event.getRawX();hermesY=event.getRawY();
            hermesDragging=false;
            boolean safeTouch=sectionHost!=null&&!innerSurface()&&!(getCurrentFocus() instanceof EditText)
                &&(accessibility==null||!accessibility.isTouchExplorationEnabled())
                &&sectionHost.getGlobalVisibleRect(bounds)&&bounds.contains((int)hermesX,(int)hermesY)
                &&!horizontalChild(sectionHost,(int)hermesX,(int)hermesY);
            hermesSwipe=safeTouch&&hermesAvailable();
            tabSwipe=MainTabModel.tabSwipeAvailable(currentTab,innerSurface(),safeTouch);
        }else if(action==android.view.MotionEvent.ACTION_POINTER_DOWN||action==android.view.MotionEvent.ACTION_CANCEL){
            if(hermesDragging)settleHermes(hermesShown);
            hermesSwipe=false;tabSwipe=false;hermesDragging=false;
        }
        boolean handled=super.dispatchTouchEvent(event);
        float dx=(event.getRawX()-hermesX)/d,dy=(event.getRawY()-hermesY)/d;
        if(action==android.view.MotionEvent.ACTION_MOVE&&tabSwipe&&HermesGesture.vertical(dx,dy))tabSwipe=false;
        if(action==android.view.MotionEvent.ACTION_MOVE&&hermesSwipe&&hermesAvailable()&&hermesBar!=null){
            if(!hermesDragging){
                if(HermesGesture.horizontal(dx,dy))hermesSwipe=false;
                else if(HermesGesture.vertical(dx,dy)){
                    hermesDragging=true;tabSwipe=false;
                    cancelHermesAnimation();hermesStart=hermesBar.reveal();
                }
            }
            if(hermesDragging){
                hermesBar.setReveal(HermesGesture.progress(hermesStart,dy,hermesBar.fullHeight()/d));
            }
        }else if(action==android.view.MotionEvent.ACTION_UP){
            boolean next=HermesGesture.visible(hermesShown,dx,dy,hermesSwipe&&hermesAvailable());
            int tab=MainTabModel.swipe(currentTab,dx,dy,tabSwipe&&!innerSurface());
            if(tab!=currentTab)showTab(tab);
            else if(hermesDragging||next!=hermesShown)settleHermes(next);
            hermesSwipe=false;tabSwipe=false;hermesDragging=false;
        }
        return handled;
    }

    private boolean horizontalChild(View view,int x,int y){
        android.graphics.Rect bounds=new android.graphics.Rect();
        if(view==null||!view.getGlobalVisibleRect(bounds)||!bounds.contains(x,y))return false;
        if(view instanceof CatalogMapPreview||view instanceof android.widget.HorizontalScrollView||view.canScrollHorizontally(-1)||view.canScrollHorizontally(1))return true;
        if(view instanceof android.view.ViewGroup){android.view.ViewGroup group=(android.view.ViewGroup)view;
            for(int i=0;i<group.getChildCount();i++)if(horizontalChild(group.getChildAt(i),x,y))return true;}
        return false;
    }

    private String cityCaption(){
        String city=cityPrefs().getString("city_choice",""),region=cityPrefs().getString("city_region","");
        return city.isEmpty()?"Выбрать город":"Город: "+city+(region.isEmpty()?"":" · "+region);
    }
    private void updateCityIcon(String caption){
        if(cityControl==null)return;
        cityControl.setContentDescription(caption+". Выбрать или определить город");
        cityControl.setTooltipText(caption);
        cityControl.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
    }
    private void showCityChoice(){manualCity();}
    private void requestAutomaticCity(){
        if(checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION)!=PackageManager.PERMISSION_GRANTED){
            requestPermissions(new String[]{Manifest.permission.ACCESS_COARSE_LOCATION},CITY_ACCESS);
        }else{cityPrefs().edit().putBoolean("city_auto",true).apply();detectCity();}
    }
    private void manualCity(){
        if(cityPicker!=null&&cityPicker.isShowing())return;
        cityPicker=new CityPicker(this,value->{
            if(value.name.isEmpty())return;
            boolean changed=!value.name.equals(cityPrefs().getString("city_choice",""))||!value.region.equals(cityPrefs().getString("city_region",""))||value.geonameId!=cityPrefs().getLong("city_geoname_id",0)||!value.katoCode.equals(cityPrefs().getString("city_kato",""));
            cityLocation.cancel();cityPrefs().edit().putString("city_choice",value.name).putString("city_region",value.region).putLong("city_geoname_id",value.geonameId).putString("city_kato",value.katoCode).putBoolean("city_auto",false).apply();
            updateCityIcon(cityCaption());if(changed)refreshVisibleReference();
        },this::requestAutomaticCity);
        cityPicker.show(cityPrefs().getString("city_choice",""));
    }
    private void detectCity(){
        if(cityControl==null||cityLocation==null||checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION)!=PackageManager.PERMISSION_GRANTED)return;
        updateCityIcon("Определяю город…");
        cityLocation.start(result->{
            if(!cityPrefs().getBoolean("city_auto",false))return;
            if(!result.city.isEmpty()){
                boolean changed=!result.city.equals(cityPrefs().getString("city_choice",""))||!result.region.equals(cityPrefs().getString("city_region",""))||cityPrefs().getLong("city_geoname_id",0)!=0||!cityPrefs().getString("city_kato","").isEmpty();
                cityPrefs().edit().putString("city_choice",result.city).putString("city_region",result.region).remove("city_geoname_id").remove("city_kato").apply();updateCityIcon(cityCaption());if(changed)refreshVisibleReference();
            }else{String last=cityPrefs().getString("city_choice","");
                updateCityIcon(!result.region.isEmpty()?"Регион: "+result.region+" · уточнить город":last.isEmpty()?"Город не определён · выбрать":"Последний город: "+last+" · уточнить");}
        });
    }

    private View headerIcon(String icon,String caption,Runnable action) {
        LinearLayout cell = new LinearLayout(this);
        cell.setGravity(Gravity.CENTER);
        MenuSurface.flatControl(cell);
        cell.addView(new HomeStyle.Icon(this,icon,GRAPHITE),new LinearLayout.LayoutParams(dp(this,26),dp(this,26)));
        cell.setContentDescription(caption);
        cell.setFocusable(true);
        cell.setOnClickListener(v -> action.run());
        return cell;
    }

    private void localProfile() {showTab(ACCOUNT_TAB);}
    private void openAccountActivation(){startActivity(new Intent(this,WhatsAppActivationActivity.class));}
    private View accountContent(){
        ScrollView scroll=new ScrollView(this);accountScrollView=scroll;LinearLayout body=new LinearLayout(this);body.setOrientation(LinearLayout.VERTICAL);pad(body,16,8);scroll.addView(body);
        scroll.post(()->{if(accountScrollView==scroll&&currentTab==ACCOUNT_TAB)scroll.scrollTo(0,accountScroll);});
        body.setClipChildren(false);body.setClipToPadding(false);
        add(body,AccountSurface.profile(this),4);
        TextView quick=label(this,"Быстрый доступ",16,INK,true);quick.setAccessibilityHeading(true);add(body,quick,15);
        add(body,AccountSurface.pair(this,
            AccountSurface.tile(this,"contact","Активировать аккаунт","Через WhatsApp",this::openAccountActivation),
            AccountSurface.tile(this,"orders","Мои заявки","Черновики и статусы",()->startActivity(new Intent(this,ServiceDraftActivity.class)))),8);
        add(body,AccountSurface.pair(this,
            AccountSurface.tile(this,"people","Контакты","Локальная адресная книга",this::chooseContact),
            AccountSurface.tile(this,"pin","Город","Выбор или автоопределение",this::showCityChoice)),10);
        add(body,AccountSurface.setting(this,"chat","Чаты Гермеса","Внутри Кареты",()->openChat(false)),3);
        add(body,AccountSurface.setting(this,"tools","Демо-кабинет мастера","Локальные услуги и график",()->startActivity(new Intent(this,MasterSettingsActivity.class))),3);
        TextView settings=label(this,"Настройки",16,INK,true);settings.setAccessibilityHeading(true);add(body,settings,16);
        add(body,AccountSurface.setting(this,"activity","Доступы приложения","Камера, контакты, геолокация, уведомления",this::showFirstAccess),6);
        add(body,AccountSurface.setting(this,"grid","Настройки приложения","Темы, связь и диагностика",this::openMenu),3);
        add(body,AccountSurface.setting(this,"grid","Мои площадки","Управление источниками",this::openPlatforms),3);
        return scroll;
    }

    private void localNotices() {
        if(noticesModal==null)noticesModal=new KaretaModal(this);
        noticesModal.show("bell","Уведомления","Уведомления сервера пока не подключены.",
            new KaretaModal.Action("orders","Мои заявки","Локальные черновики и статусы",()->startActivity(new Intent(this,ServiceDraftActivity.class))),
            new KaretaModal.Action("activity","Настройки уведомлений","Разрешения Android",()->{
                Intent settings=new Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS);
                settings.putExtra(android.provider.Settings.EXTRA_APP_PACKAGE,getPackageName());
                try{startActivity(settings);}catch(android.content.ActivityNotFoundException e){showFirstAccess();}
            }));
    }

    private void addCatalogSetupGuide(LinearLayout column){
        LinearLayout box=new LinearLayout(this);box.setOrientation(LinearLayout.VERTICAL);pad(box,12,9);DashboardSurface.card(box,16,false);
        add(box,label(this,"Справочники на телефоне",15,INK,true),0);
        catalogGuideCaption=label(this,"Проверяю локальное состояние…",12,MUTED,false);catalogGuideCaption.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);add(box,catalogGuideCaption,4);
        catalogGuideButton=label(this,"Проверка…",14,ACCENT,true);catalogGuideButton.setMinHeight(dp(this,48));pad(catalogGuideButton,10,8);surface(catalogGuideButton,TINT,12,0,true);catalogGuideButton.setFocusable(true);catalogGuideButton.setOnClickListener(v->openCatalogSetup());add(box,catalogGuideButton,4);
        catalogGuideButton.setEnabled(false);add(column,box,6);
    }
    private void showCatalogGuideState(CatalogSetupGuide.State state){
        if(catalogGuideCaption!=null)catalogGuideCaption.setText(state.status);
        if(catalogGuideButton!=null){catalogGuideButton.setText(state.button);catalogGuideButton.setEnabled(state.action!=CatalogSetupGuide.Action.NONE);catalogGuideButton.setAlpha(state.action==CatalogSetupGuide.Action.NONE?.6f:1f);}
    }
    private CatalogSetupGuide.State catalogGuideProbe(){
        CatalogSetupGuide.Pin pin=CatalogSetupGuide.Pin.NONE;boolean verified=false;
        try{
            CatalogPairPin p=CatalogPairPin.read(getApplicationContext());
            if(p!=null){
                // A failed or revoked ordinary trust record cannot be presented as paired.
                SharedPreferences prefs=trustPrefs();boolean agrees=p.owner.equals(prefs.getString("peer",""))&&p.route.equals(prefs.getString("route",""));
                pin=agrees?CatalogSetupGuide.Pin.CONFIRMED:CatalogSetupGuide.Pin.INVALID;
                if(agrees)try{
                    CatalogReaderBridge bridge=new CatalogReaderBridge(this);
                    CatalogReadSelection.Selected selected=bridge.select(CatalogSeedReader.ID);
                    if(selected.source==CatalogReadSelection.Source.SIGNED_CURRENT||selected.source==CatalogReadSelection.Source.SIGNED_PREVIOUS){
                        bridge.requireStillSelected(selected,CatalogSeedReader.ID);verified=true;
                    }
                }catch(Exception seedUnavailable){verified=false;} // Missing data does not invalidate a valid pair.
                CatalogPairPin after=CatalogPairPin.read(getApplicationContext());
                if(after==null||!p.owner.equals(after.owner)||!p.route.equals(after.route)||!p.owner.equals(prefs.getString("peer",""))||!p.route.equals(prefs.getString("route",""))){pin=CatalogSetupGuide.Pin.INVALID;verified=false;}
            }
        }catch(Exception failure){pin=CatalogSetupGuide.Pin.INVALID;verified=false;}
        return CatalogSetupGuide.resolve(android.os.Build.VERSION.SDK_INT,false,false,pin,verified);
    }
    private void checkCatalogGuide(boolean clicked){
        if(!visible||isFinishing()||isDestroyed())return;
        if(android.os.Build.VERSION.SDK_INT<31){showCatalogGuideState(CatalogSetupGuide.resolve(android.os.Build.VERSION.SDK_INT,false,false,CatalogSetupGuide.Pin.NONE,false));if(clicked)Toast.makeText(this,"Пилот доступен с Android 12.",Toast.LENGTH_SHORT).show();return;}
        if(clicked&&busy){Toast.makeText(this,"Дождитесь текущей операции.",Toast.LENGTH_SHORT).show();return;}
        int ticket=catalogGuideEpoch.advance();showCatalogGuideState(CatalogSetupGuide.resolve(android.os.Build.VERSION.SDK_INT,true,false,CatalogSetupGuide.Pin.NONE,false));
        CATALOG_GUIDE_IO.execute(()->{
            if(!catalogGuideEpoch.isCurrent(ticket))return;
            CatalogSetupGuide.State next=catalogGuideProbe();
            handler.post(()->{
                if(!catalogGuideEpoch.isCurrent(ticket)||!visible||isDestroyed()||isFinishing())return;
                showCatalogGuideState(next);
                if(!clicked)return;
                if(busy){Toast.makeText(this,"Дождитесь текущей операции.",Toast.LENGTH_SHORT).show();return;}
                if(next.action==CatalogSetupGuide.Action.PAIR_QR)startServerScan();
                else if(next.action==CatalogSetupGuide.Action.OPEN_ROUTE)startActivity(new Intent(this,CatalogRouteActivity.class));
            });
        });
    }
    void openCatalogSetup(){checkCatalogGuide(true);}
    // The map entry never opens the camera. Pairing is a separate explicit
    // action in Settings; the protected route screen explains missing trust.
    private void openGeoCatalogSetup(){
        if(!visible||isFinishing()||isDestroyed())return;
        if(android.os.Build.VERSION.SDK_INT<31){Toast.makeText(this,"Загрузка с Linux доступна с Android 12.",Toast.LENGTH_SHORT).show();return;}
        if(busy){Toast.makeText(this,"Дождитесь текущей операции.",Toast.LENGTH_SHORT).show();return;}
        startActivity(new Intent(this,CatalogRouteActivity.class).putExtra("entry_geo",true));
    }

    private void renderHermes(LinearLayout column) {
        add(column,homeLink("search","Каталоги","Услуги · мастера · товары · запчасти и другие",this::openCatalogDirectory),0);
        addMap(column);
        TextView heading = label(this, "Мой мир", 19, INK, true);
        heading.setAccessibilityHeading(true);
        add(column, heading, 12);
        LinearLayout subjects = new LinearLayout(this);
        subjects.addView(propertyCard("car", "Мой гараж", () -> openWorld("garage",null)), tileParams(false));
        subjects.addView(propertyCard("house", "Мой дом", () -> openWorld("home",null)), tileParams(true));
        subjects.addView(propertyCard("chip", "Мои устройства", () -> openWorld("devices",null)), tileParams(true));
        subjects.setClipChildren(false);
        subjects.setClipToPadding(false);
        add(column, subjects, 8);
        addReferencePromotions(column);
        add(column, homeLink("orders", "Мои заявки", "Черновик и состояние обмена",
            () -> startActivity(new Intent(this, ServiceDraftActivity.class))), 12);
        addCatalogSetupGuide(column); // Connection is secondary to the user’s main screen.
    }

    /** Build only after onCreate has constructed the diagnostics parent. */
    private void renderLabReceipt(LinearLayout parent) {
        labReceipt = new LinearLayout(this);
        labReceipt.setOrientation(LinearLayout.VERTICAL);
        pad(labReceipt, 12, 9);
        labReceipt.setMinimumHeight(dp(this, 48));
        DashboardSurface.card(labReceipt,14,true);
        mediaRow(labReceipt, "route", "Учебная заявка · Linux", INK, TINT);
        labReceiptStatus = label(this, "", 13, MUTED, false);
        add(labReceipt, labReceiptStatus, 4);
        labReceipt.setVisibility(View.GONE);
        add(parent, labReceipt, 8);
    }

    private void selectNav(){
        for(int i=0;i<navTabs.length;i++)if(navTabs[i]!=null){
            MenuSurface.apply((LinearLayout)navTabs[i],i==currentTab);
        }
    }

    private void showCommunity(boolean open){showTab(open?COMMUNITY_TAB:HOME_TAB);}

    private void showTab(int tab){
        if(sectionHost==null||!MainTabModel.valid(tab))return;
        if(tab==HOME_TAB)hermesShown=true;
        boolean overlay=worldPane!=null||shopsVisible||organizationPane!=null||catalogPane!=null||archivePane!=null||mapVisible||contactsPane!=null;
        if(currentTab==tab&&!overlay){if(tab==HOME_TAB)setHermesVisible(true);else syncHermesContext();return;}
        if(currentTab==ACCOUNT_TAB&&!overlay&&accountScrollView!=null)accountScroll=accountScrollView.getScrollY();
        if(worldPane!=null)worldPane.dismissVehicleChoice();
        worldPane=null;shopsVisible=false;mapVisible=false;
        if(servicesTabPane!=null){servicesTabState=servicesTabPane.saveState();servicesTabPane.close();servicesTabPane=null;}
        if(archivePane!=null){archivePane.close();archivePane=null;}
        if(organizationPane!=null){organizationPane.close();organizationPane=null;}
        if(catalogPane!=null){catalogPane.close();catalogPane=null;}
        if(currentTab==HOME_TAB&&!overlay)homeScroll=sectionScroll.getScrollY();
        else if(currentTab==COMMUNITY_TAB&&!overlay)communityScroll=sectionScroll.getScrollY();
        if(contactsPane!=null){contactsPane.close();contactsPane=null;}
        // The header, Hermes and bottom bar stay attached. Only this central frame changes.
        sectionHost.removeAllViews();
        currentTab=tab;
        View content;
        if(tab==HOME_TAB||tab==COMMUNITY_TAB){
            sectionScroll.removeAllViews();
            if(tab==COMMUNITY_TAB&&communityColumn==null)communityColumn=buildCommunity();
            sectionScroll.addView(tab==HOME_TAB?homeColumn:communityColumn);
            content=sectionScroll;
            final int y=tab==HOME_TAB?homeScroll:communityScroll;
            sectionScroll.post(()->{if(currentTab==tab)sectionScroll.scrollTo(0,y);});
        }else if(tab==MASTERS_TAB){
            if(masterPane==null){masterPane=new MasterPane(this,masterSavedState,false,()->openArchive(ArchiveCatalog.WORKSHOPS,null),()->openChat(false)).withMap(this::openMasterMap);content=masterPane.create();masterSavedState=null;}
            else content=masterPane.view();
        }else if(tab==SERVICES_TAB){
            servicesTabPane=new ArchivePane(this,ArchiveCatalog.SERVICES,servicesTabState,()->showTab(HOME_TAB),null,true);content=servicesTabPane.create();servicesTabState=null;
        }else{
            content=accountContent();
        }
        sectionHost.addView(content,new android.widget.FrameLayout.LayoutParams(-1,-1));
        if(tab==HOME_TAB)setHermesVisible(true);else syncHermesContext();
        selectNav();
    }

    private void openWorld(String category,String objectId){
        if(currentTab!=HOME_TAB)showTab(HOME_TAB);
        if(worldPane==null&&!shopsVisible)homeScroll=sectionScroll.getScrollY();
        shopsVisible=false;
        worldPane=new WorldPane(this,category,objectId,()->showTab(HOME_TAB),this::openWorldReference);
        sectionHost.removeAllViews();
        sectionHost.addView(worldPane.create(),new android.widget.FrameLayout.LayoutParams(-1,-1));syncHermesContext();
    }
    private void openWorldReference(WorldRegistry.Item item){
        // Explicit local reference lookup uses only the object title, never notes or details.
        if(worldPane==null||item==null||!item.id.equals(worldPane.selected))return;
        WorldReferenceRoute route=WorldReferenceRoute.forItem(item);
        if(route==null)return;
        Bundle state=new Bundle();state.putString("kind",route.kind);state.putString("query",route.query);
        if(route.repair){
            Bundle knowledge=new Bundle();knowledge.putString("query",route.query);knowledge.putBoolean("repair",true);
            state.putBundle("knowledge",knowledge);
        }
        openArchive(route.kind,state);
    }
    private void openOrganizations(){
        if(organizationPane!=null)return;
        if(currentTab==COMMUNITY_TAB)communityScroll=sectionScroll.getScrollY();
        organizationPane=new MasterPane(this,null,true,()->openArchive(ArchiveCatalog.WORKSHOPS,null));
        sectionHost.removeAllViews();sectionHost.addView(organizationPane.create(),new android.widget.FrameLayout.LayoutParams(-1,-1));syncHermesContext();
    }
    private void openUnifiedSearch(){Bundle state=new Bundle();state.putBoolean("unified",true);openArchive(ArchiveCatalog.SERVICES,state);}
    private void openCatalogDirectory(){Bundle state=new Bundle();state.putBoolean("directory",true);openArchive(ArchiveCatalog.SERVICES,state);}
    private void openShops(){openArchive(ArchiveCatalog.STORES,null);}
    private void openArchive(String kind,Bundle state){
        if(archivePane!=null){archivePane.close();}
        else if(worldPane==null&&!shopsVisible&&organizationPane==null&&catalogPane==null&&archivePane==null){
            if(currentTab==HOME_TAB)homeScroll=sectionScroll.getScrollY();
            if(currentTab==COMMUNITY_TAB)communityScroll=sectionScroll.getScrollY();
        }
        shopsVisible=false;
        archiveReturnWorld=worldPane!=null;
        archiveReturnCatalog=catalogPane!=null;
        archiveReturnOrganization=organizationPane!=null;
        archiveReturnMaster=currentTab==MASTERS_TAB&&masterPane!=null&&!archiveReturnCatalog&&!archiveReturnOrganization;
        archivePane=new ArchivePane(this,kind,state,this::closeArchive,q->showCatalogPane(q,-1,null));
        sectionHost.removeAllViews();sectionHost.addView(archivePane.create(),new android.widget.FrameLayout.LayoutParams(-1,-1));syncHermesContext();
    }
    private void closeArchive(){
        if(archivePane==null)return;
        View prior=archiveReturnWorld&&worldPane!=null?worldPane.view():archiveReturnCatalog&&catalogPane!=null?catalogPane.view():archiveReturnOrganization&&organizationPane!=null?organizationPane.view():archiveReturnMaster&&masterPane!=null?masterPane.view():null;
        if(prior==null){showTab(currentTab);return;}
        archivePane.close();archivePane=null;sectionHost.removeAllViews();sectionHost.addView(prior,new android.widget.FrameLayout.LayoutParams(-1,-1));syncHermesContext();
    }

    @Override public void onBackPressed(){
        if(archivePane!=null){if(!archivePane.back())closeArchive();return;}
        if(mapVisible||contactsPane!=null){showTab(currentTab);return;}
        if(catalogPane!=null){if(!catalogPane.back())showTab(currentTab);return;}
        if(worldPane!=null){if(!worldPane.back())showTab(currentTab);return;}
        if(shopsVisible){showTab(currentTab);return;}
        if(organizationPane!=null){if(!organizationPane.back())showTab(currentTab);return;}
        if(currentTab==MASTERS_TAB&&masterPane!=null&&masterPane.back())return;
        if(currentTab==SERVICES_TAB&&servicesTabPane!=null&&servicesTabPane.back())return;
        if(MainTabModel.backToHome(currentTab))showTab(HOME_TAB);
        else super.onBackPressed();
    }

    @Override protected void onSaveInstanceState(Bundle state){
        if(firstSetup!=null&&ThemeStore.setupRole(this)<0)state.putBundle("first_setup_draft",firstSetup.state());
        state.putInt("main_tab",currentTab);state.putBoolean("hermes_shown",hermesShown);
        state.putBoolean("theme_rebuild",themeRebuild);
        state.putInt("account_scroll",currentTab==ACCOUNT_TAB&&accountScrollView!=null?accountScrollView.getScrollY():accountScroll);
        state.putBoolean("map_open",mapVisible);state.putBoolean("contacts_open",contactsPane!=null);
        if(servicesTabPane!=null)state.putBundle("services_tab",servicesTabPane.saveState());else if(servicesTabState!=null)state.putBundle("services_tab",servicesTabState);
        if(worldPane!=null){WorldViewportState w=worldPane.viewportState();state.putString("world_category",w.category);state.putString("world_object",w.object);state.putInt("world_scroll",w.current);state.putInt("world_list_scroll",w.list);}
        state.putBoolean("shops_open",shopsVisible);
        if(catalogPane!=null)state.putBundle("catalog_pane",catalogPane.saveState());
        if(archivePane!=null)state.putBundle("archive_pane",archivePane.saveState());
        state.putInt("community_filter",communityFilter);
        state.putInt("home_scroll",currentTab==HOME_TAB&&!mapVisible&&worldPane==null&&!shopsVisible&&catalogPane==null&&archivePane==null?sectionScroll.getScrollY():homeScroll);
        state.putInt("community_scroll",currentTab==COMMUNITY_TAB&&catalogPane==null&&organizationPane==null&&!shopsVisible&&archivePane==null?sectionScroll.getScrollY():communityScroll);
        state.putBoolean("route_mode",routeRequested);
        if(masterPane!=null)state.putBundle("master_state",masterPane.saveState());
        else if(masterSavedState!=null)state.putBundle("master_state",masterSavedState);
        if(mapPane!=null){ Bundle m=new Bundle();mapPane.saveState(m);state.putBundle("map_state",m);}
        else if(mapSavedState!=null)state.putBundle("map_state",mapSavedState);
        super.onSaveInstanceState(state);
    }

    @Override protected void onDestroy(){
        liveRoot=null;ThemeStore.cancelPreview(this);cancelHermesAnimation();
        if(sectionHost!=null&&sectionHost.getViewTreeObserver().isAlive())sectionHost.getViewTreeObserver().removeOnGlobalLayoutListener(sectionBackLayout);
        if(firstSetup!=null){firstSetup.dismiss();firstSetup=null;}
        if(launchIntro!=null){launchIntro.dismiss();launchIntro=null;}
        if(firstAccessDialog!=null){firstAccessDialog.dismiss();firstAccessDialog=null;}
        if(themeChooser!=null){themeChooser.dismiss();themeChooser=null;}
        if(bodyFontDialog!=null){bodyFontDialog.dismiss();bodyFontDialog=null;}
        if(worldPane!=null)worldPane.dismissVehicleChoice();
        if(cityPicker!=null){cityPicker.dismiss();cityPicker=null;}
        if(noticesModal!=null){noticesModal.dismiss();noticesModal=null;}
        if(referenceStorage!=null){referenceStorage.dismiss();referenceStorage=null;}
        for(KaretaModal d:new KaretaModal[]{burgerModal,appSettingsModal,mapSettingsModal,rulesModal,qrModal,platformRemoveModal})if(d!=null)d.dismiss();
        if(menuDialog!=null)menuDialog.dismiss();if(platformsDialog!=null)platformsDialog.dismiss();
        if(contactsPane!=null){contactsPane.close();contactsPane=null;}
        if(servicesTabPane!=null){servicesTabPane.close();servicesTabPane=null;}
        if(masterPane!=null){masterPane.close();masterPane=null;}
        if(organizationPane!=null){organizationPane.close();organizationPane=null;}
        if(catalogPane!=null){catalogPane.close();catalogPane=null;}
        if(archivePane!=null){archivePane.close();archivePane=null;}
        super.onDestroy();
    }

    private LinearLayout buildCommunity() {
        LinearLayout content=new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);content.setClipChildren(false);pad(content,16,8);
        TextView stories=label(this,"Истории",19,INK,true);stories.setAccessibilityHeading(true);add(content,stories,0);
        // No synthetic avatar or story is rendered when the authorized source is absent.
        add(content,label(this,"Истории пока не загружены",14,MUTED,false),6);
        communityFilter=communityFilter>=2?2:1;
        LinearLayout filters=new LinearLayout(this);filters.setGravity(Gravity.CENTER_VERTICAL);
        communityChips=new TextView[2];
        String[] names={"Истории ремонта","Вопросы и советы"};
        for(int i=0;i<names.length;i++){
            final int type=i+1;
            TextView chip=label(this,names[i],13,GRAPHITE,true);
            chip.setMinHeight(dp(this,48));chip.setGravity(Gravity.CENTER);pad(chip,5,6);
            chip.setFocusable(true);chip.setOnClickListener(v->selectCommunityFilter(type));
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1);
            if(i>0)lp.leftMargin=dp(this,6);
            filters.addView(chip,lp);communityChips[i]=chip;styleCommunityFilter(chip,communityFilter==type);
        }
        add(content,filters,12);
        communityCards=new LinearLayout(this);communityCards.setOrientation(LinearLayout.VERTICAL);add(content,communityCards,8);
        renderCommunityCards();
        // Keep all three real directory entrypoints. They are not post filters.
        TextView section=label(this,"Мастера и организации",16,INK,true);section.setAccessibilityHeading(true);add(content,section,12);
        String[] categoryNames={"Мастера","СТО","Магазины"};String[] icons={"tools","car","shop"};
        Runnable[] actions={()->showTab(MASTERS_TAB),this::openOrganizations,this::openShops};
        TextView probe=label(this,"",13,GRAPHITE,false);
        float required=dp(this,48)+2*dp(this,1);for(String title:categoryNames)required=Math.max(required,probe.getPaint().measureText(title)+dp(this,4));
        int cols=3,width=dp(this,metrics.width)-2*dp(this,16);
        while(cols>1&&(width-(cols-1)*dp(this,8))/cols<required)cols--;
        LinearLayout row=null;
        for(int i=0;i<categoryNames.length;i++){
            if(i%cols==0){row=new LinearLayout(this);row.setGravity(Gravity.CENTER);row.setClipChildren(false);row.setClipToPadding(false);add(content,row,8);}
            row.addView(communityCategory(icons[i],categoryNames[i],actions[i]),tileParams(i%cols!=0));
        }
        return content;
    }

    private void selectCommunityFilter(int selected) {
        communityFilter=selected>=2?2:1;
        if(communityChips!=null)for(int i=0;i<communityChips.length;i++)styleCommunityFilter(communityChips[i],i+1==communityFilter);
        renderCommunityCards();
    }

    private void styleCommunityFilter(TextView chip,boolean selected){
        // One quiet accent surface, without an elevated card for every filter.
        surface(chip,selected?TINT:PAPER,10,0,true);
        chip.setElevation(0);
        LivePalette.text(chip,selected?ACCENT:INK);
        chip.setSelected(selected);
    }

    private View communityCategory(String icon,String caption,Runnable action) {
        LinearLayout cell=new LinearLayout(this);
        cell.setOrientation(LinearLayout.VERTICAL);
        cell.setGravity(Gravity.CENTER);
        pad(cell,1,4);
        LinearLayout iconArea=new LinearLayout(this);iconArea.setGravity(Gravity.CENTER);
        iconArea.addView(new HomeStyle.Icon(this,icon,ACCENT),new LinearLayout.LayoutParams(dp(this,26),dp(this,26)));
        cell.addView(iconArea,new LinearLayout.LayoutParams(dp(this,40),dp(this,40)));
        TextView title=label(this,caption,13,GRAPHITE,false);
        title.setGravity(Gravity.CENTER);
        title.setMinLines(1); title.setMaxLines(1);
        title.setEllipsize(android.text.TextUtils.TruncateAt.END);
        title.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->{
            if(!android.util.Log.isLoggable("KaretaCommunityLayout",android.util.Log.DEBUG))return;
            android.text.Layout layout=title.getLayout();if(layout==null)return;
            boolean complete=layout.getLineCount()==1&&layout.getEllipsisCount(0)==0;
            android.util.Log.d("KaretaCommunityLayout","font="+getResources().getConfiguration().fontScale+
                    " category="+caption+" complete="+complete);
        });
        add(cell,title,4);
        cell.setFocusable(true); cell.setContentDescription(caption); cell.setOnClickListener(v -> action.run());
        DashboardSurface.card(cell,14,true);
        return cell;
    }

    private void openChat(boolean community){
        startActivityForResult(new Intent(this,KaretaChatActivity.class).putExtra("chat_scope",community?"community":"hermes"),CHAT_SCREEN);
    }

    private void renderCommunityCards() {
        communityCards.removeAllViews();
        TextView title=label(this,communityFilter==2?"Ответы и обсуждение":"Работы мастеров и клиентов · только лайки",15,INK,true);
        title.setAccessibilityHeading(true);
        add(communityCards,title,0);
        add(communityCards,CommunityFeedSurface.chats(this,()->openChat(true)),8);
        add(communityCards,CommunityFeedSurface.unavailable(this,communityFilter==2),8);
    }

    private View homeLink(String icon, String caption, String detail, Runnable action) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(dp(this,52));
        pad(row, 10, 8);
        DashboardSurface.card(row,20,true);
        row.addView(new HomeStyle.Icon(this, icon, detail == null ? GRAPHITE : BRAND),
            new LinearLayout.LayoutParams(dp(this,28),dp(this,28)));
        LinearLayout copy = new LinearLayout(this);
        copy.setOrientation(LinearLayout.VERTICAL);
        add(copy, label(this, caption, 14, INK, true), 0);
        if (detail != null) add(copy, label(this, detail, 12, MUTED, false), 4);
        LinearLayout.LayoutParams size = new LinearLayout.LayoutParams(0, -2, 1f);
        size.leftMargin=dp(this,8);
        row.addView(copy,size);
        if (detail != null) row.addView(new HomeStyle.Icon(this,"chevron",MUTED),
            new LinearLayout.LayoutParams(dp(this,24),dp(this,24)));
        row.setContentDescription(caption);
        row.setFocusable(true);
        row.setOnClickListener(v -> action.run());
        return row;
    }

    private View heroShortcut(String icon, String caption, Runnable action) {
        LinearLayout control = new LinearLayout(this);
        control.setGravity(Gravity.CENTER);
        MenuSurface.flatControl(control);
        control.setContentDescription(caption);
        control.setFocusable(true);
        control.addView(new HomeStyle.Icon(this, icon, BRAND), new LinearLayout.LayoutParams(dp(this,28),dp(this,28)));
        control.setOnClickListener(v -> action.run());
        return control;
    }

    private View searchSurface(String caption, boolean chat) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(dp(this, 48));
        pad(row, 10, 5);
        if(chat)MenuSurface.flatControl(row);else surface(row,PAPER,16,BORDER,true);
        row.addView(new HomeStyle.Icon(this,"search",chat ? BRAND : MUTED), new LinearLayout.LayoutParams(dp(this,24),dp(this,24)));
        TextView text = label(this, caption, 14, INK, false);
        text.setGravity(Gravity.CENTER_VERTICAL);
        text.setMaxLines(2);
        text.setEllipsize(android.text.TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1f);
        lp.leftMargin = dp(this, 8);
        row.addView(text, lp);
        if(chat)row.addView(new HomeStyle.Icon(this,"chevron",MUTED),new LinearLayout.LayoutParams(dp(this,18),dp(this,18)));
        row.setContentDescription(caption);
        row.setFocusable(true);
        row.setOnClickListener(v -> {if(chat)startActivityForResult(new Intent(this,HermesIntakeActivity.class),HERMES_INTAKE);else openUnifiedSearch();});
        return row;
    }

    private View propertyCard(String icon, String caption, Runnable action) {
        LinearLayout tile = new LinearLayout(this);
        tile.setOrientation(LinearLayout.VERTICAL);
        tile.setGravity(Gravity.CENTER_HORIZONTAL);
        pad(tile, 6, 6);
        DashboardSurface.card(tile,18,true);
        LinearLayout badge=new LinearLayout(this);badge.setGravity(Gravity.CENTER);
        badge.setElevation(0);
        badge.addView(new HomeStyle.Icon(this,icon,BRAND),new LinearLayout.LayoutParams(dp(this,30),dp(this,30)));
        tile.addView(badge,new LinearLayout.LayoutParams(dp(this,48),dp(this,48)));
        TextView text = label(this, caption, 13, INK, true);
        text.setGravity(Gravity.CENTER);
        text.setMinLines(1);
        text.setMaxLines(2);
        text.setEllipsize(android.text.TextUtils.TruncateAt.END);
        add(tile, text, 4);
        tile.setContentDescription(caption);
        tile.setFocusable(true);
        tile.setOnClickListener(v -> action.run());
        return tile;
    }

    private android.widget.ImageView referenceImage(String name) {
        int resource = getResources().getIdentifier(name, "drawable", getPackageName());
        if (resource == 0) return null;
        android.widget.ImageView photo = new android.widget.ImageView(this);
        photo.setImageResource(resource);
        photo.setScaleType(android.widget.ImageView.ScaleType.CENTER_CROP);
        photo.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        return photo;
    }

    private void addReferencePromotions(LinearLayout column) {
        android.widget.ImageView oil = referenceImage("reference_promo_oil");
        android.widget.ImageView plumbing = referenceImage("reference_promo_plumbing");
        // The optional, privately supplied reference pack is illustrative, not backend promotions.
        if (oil == null || plumbing == null) return;
        TextView heading = label(this, "Акции и предложения", 19, INK, true);
        heading.setAccessibilityHeading(true);
        add(column, heading, 12);
        add(column, label(this, "Демо · скидки для примера", 13, MUTED, false), 4);
        android.widget.HorizontalScrollView scroll = new android.widget.HorizontalScrollView(this);
        scroll.setHorizontalScrollBarEnabled(false);
        scroll.setClipToPadding(false);
        scroll.setPadding(dp(this,3),dp(this,2),dp(this,3),dp(this,6));
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setClipChildren(false);
        row.setClipToPadding(false);
        int screenDp = getResources().getConfiguration().screenWidthDp;
        int promoWidth = Math.max(144, Math.min(216, (screenDp - 48) / 2));
        row.addView(referencePromotion(oil, "Замена масла", "−20%", "СТО"), new LinearLayout.LayoutParams(dp(this, promoWidth), -1));
        LinearLayout.LayoutParams second = new LinearLayout.LayoutParams(dp(this, promoWidth), -1);
        second.leftMargin = dp(this, 8);
        row.addView(referencePromotion(plumbing, "Сантехнические работы", "−15%", "Мастер"), second);
        scroll.addView(row);
        add(column, scroll, 6);
    }

    private View referencePromotion(android.widget.ImageView photo, String caption, String discount, String kind) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        pad(card, 8, 8);
        DashboardSurface.card(card,18,false);
        surface(photo, SOFT, 16, 0, false);
        photo.setClipToOutline(true);
        card.addView(photo, new LinearLayout.LayoutParams(-1, dp(this, 84)));
        TextView offerTitle = label(this, caption, 14, INK, true);
        offerTitle.setGravity(Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        offerTitle.setMinLines(2);
        offerTitle.setMaxLines(2);
        offerTitle.setEllipsize(android.text.TextUtils.TruncateAt.END);
        add(card, offerTitle, 6);
        TextView price = label(this, discount + " · " + kind, 13, ACCENT, true);
        price.setGravity(Gravity.CENTER);
        price.setMaxLines(2);
        price.setEllipsize(android.text.TextUtils.TruncateAt.END);
        add(card, price, 4);
        card.setContentDescription("Демонстрационный пример: " + caption + ", " + discount + ", " + kind);
        return card;
    }

    private void addMap(LinearLayout column) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        pad(card, 8, 8);
        DashboardSurface.card(card,20,false);
        TextView nearby = label(this, "Мир вокруг меня", 19, INK, true);
        nearby.setAccessibilityHeading(true);
        add(column, nearby, 12);
        add(card, label(this, "Усть-Каменогорск", 12, MUTED, false), 0);
        CatalogMapPreview preview = new CatalogMapPreview(this,null,null);
        surface(preview, SOFT, 16, 0, false);
        preview.setClipToOutline(true);
        preview.setContentDescription("Увеличить карту Усть-Каменогорска");
        preview.setFocusable(true);
        preview.setOnClickListener(view -> openMap(false));
        android.widget.FrameLayout mapPanel = new android.widget.FrameLayout(this);
        surface(mapPanel, SOFT, 16, 0, false);
        mapPanel.setClipToOutline(true);
        mapPanel.addView(preview, new android.widget.FrameLayout.LayoutParams(-1,-1));
        TextView mapEntry = label(this, "Открыть карту  ›", 13, PAPER, true);
        mapEntry.setGravity(Gravity.CENTER);
        mapEntry.setMinHeight(dp(this,40));
        pad(mapEntry,10,4);
        surface(mapEntry, GRAPHITE, 24, 0, true);
        mapEntry.setFocusable(true);
        mapEntry.setOnClickListener(v -> openMap(false));
        android.widget.FrameLayout.LayoutParams entrySize = new android.widget.FrameLayout.LayoutParams(-2,-2, Gravity.BOTTOM | Gravity.END);
        entrySize.setMargins(dp(this,8),dp(this,8),dp(this,8),dp(this,8));
        mapPanel.addView(mapEntry,entrySize);
        LinearLayout.LayoutParams size = new LinearLayout.LayoutParams(-1, dp(this, 116));
        size.topMargin = dp(this, 6);
        card.addView(mapPanel, size);
        // Attribution stays visible on the map, not as a separate home-screen row.
        TextView attribution = label(this, "© OpenStreetMap", 10, GRAPHITE, false);
        pad(attribution, 5, 3);
        surface(attribution, PAPER, 8, 0, true);
        attribution.setGravity(Gravity.CENTER);
        attribution.setOnClickListener(view -> preview.showSource());
        attribution.setFocusable(true);
        android.widget.FrameLayout.LayoutParams sourceSize = new android.widget.FrameLayout.LayoutParams(-2,-2, Gravity.BOTTOM | Gravity.START);
        sourceSize.setMargins(dp(this,4),0,0,dp(this,4));
        mapPanel.addView(attribution, sourceSize);
        LinearLayout org = new LinearLayout(this);
        org.setGravity(Gravity.CENTER_VERTICAL);
        org.setMinimumHeight(dp(this,44));
        pad(org,6,4);
        surface(org,PAPER,12,0,true);
        org.addView(new HomeStyle.Icon(this,"shop",GRAPHITE),new LinearLayout.LayoutParams(dp(this,24),dp(this,24)));
        TextView orgText=label(this,"Магазины",13,INK,true);
        orgText.setPadding(dp(this,8),0,0,0);
        org.addView(orgText,new LinearLayout.LayoutParams(0,-2,1));
        org.addView(new HomeStyle.Icon(this,"chevron",MUTED),new LinearLayout.LayoutParams(dp(this,20),dp(this,20)));
        org.setFocusable(true); org.setContentDescription("Магазины");
        org.setOnClickListener(v -> openShops());
        add(card,org,4);
        add(card,homeLink("route","Скачать геоданные","Пакеты с Linux · отдельное подтверждение",this::openGeoCatalogSetup),6);
        add(column,card,8);
    }

    private View mapShortcut(String icon, String caption, Runnable action) {
        LinearLayout tile = new LinearLayout(this);
        tile.setOrientation(LinearLayout.VERTICAL);
        tile.setGravity(Gravity.CENTER);
        tile.setMinimumHeight(dp(this,52));
        pad(tile,2,5);
        tile.addView(new HomeStyle.Icon(this,icon,BRAND),new LinearLayout.LayoutParams(dp(this,26),dp(this,26)));
        tile.setFocusable(true);
        tile.setContentDescription(caption);
        tile.setTooltipText(caption);
        tile.setOnClickListener(v -> action.run());
        return tile;
    }

    private void openMasterMap(){
        if(currentTab!=MASTERS_TAB||masterPane==null||masterPane.inDetail()||worldPane!=null||archivePane!=null||catalogPane!=null||organizationPane!=null||contactsPane!=null||shopsVisible)return;
        showMapWithinOrigin(false);
    }
    private void openMap(boolean route) {
        if(currentTab!=HOME_TAB||worldPane!=null||archivePane!=null||catalogPane!=null||organizationPane!=null||contactsPane!=null)showTab(HOME_TAB);
        showMapWithinOrigin(route);
    }
    private void showMapWithinOrigin(boolean route){
        if(!mapVisible&&currentTab==HOME_TAB)homeScroll=sectionScroll.getScrollY();
        mapVisible=true;routeRequested=route;
        View map;
        if(mapPane==null){mapPane=new CityMapPane(this);map=mapPane.create(route,mapSavedState);mapSavedState=null;}
        else {mapPane.setRoute(route);map=mapPane.view();}
        sectionHost.removeAllViews();sectionHost.addView(map,new android.widget.FrameLayout.LayoutParams(-1,-1));syncHermesContext();
    }

    private static String themeLabel(ThemePalette.Theme theme){
        switch(theme){
            case CERAMIC:return "Светлая керамика";
            case GRAPHITE:return "Тёмный графит";
            case HARMONY_1:return "Гармония · малахит";
            case HARMONY_2:return "Гармония · фиалка";
            default:return "Фирменная Карета";
        }
    }
    private void openThemeChooser(){
        if(menuDialog!=null)menuDialog.dismiss();
        ThemePalette.Theme[] themes=ThemePalette.Theme.values();String[] labels=new String[themes.length];
        for(int i=0;i<themes.length;i++)labels[i]=themeLabel(themes[i]);
        if(themeChooser==null)themeChooser=new ThemeChooserDialog(this);
        themeChooser.show(labels,next->{if(ThemeStore.preview(this,next))repaintTheme();},next->{
                // Never interrupt an active pairing/local write for a cosmetic change.
                if(busy){Toast.makeText(this,"Дождитесь завершения текущей операции",Toast.LENGTH_SHORT).show();return false;}
                ThemeStore.Change result=ThemeStore.select(this,next);
                if(result==ThemeStore.Change.FAILED){Toast.makeText(this,"Сохранение темы не подтверждено. Перезапустите приложение.",Toast.LENGTH_LONG).show();return false;}
                ThemeStore.cancelPreview(this);repaintTheme();return true;
            },()->{if(ThemeStore.cancelPreview(this))repaintTheme();});
    }
    private void repaintTheme(){
        if(liveRoot==null||isFinishing()||isDestroyed())return;
        LivePalette.refresh(liveRoot,sectionScroll,homeColumn,communityColumn,menuContent,platforms,accountScrollView,
            masterPane==null?null:masterPane.view(),worldPane==null?null:worldPane.view(),
            organizationPane==null?null:organizationPane.view(),catalogPane==null?null:catalogPane.view(),
            archivePane==null?null:archivePane.view(),servicesTabPane==null?null:servicesTabPane.view(),
            mapPane==null?null:mapPane.view());
        ThemeStore.protectNavigation(liveRoot,liveRoot.getRootWindowInsets());
        ThemeStore.bars(this);
    }

    private void openBodyFontChooser(){
        if(busy){Toast.makeText(this,"Дождитесь завершения текущей операции",Toast.LENGTH_SHORT).show();return;}
        if(bodyFontDialog==null)bodyFontDialog=new BodyFontDialog(this);
        bodyFontDialog.show(next->{
            if(busy){Toast.makeText(this,"Дождитесь завершения текущей операции",Toast.LENGTH_SHORT).show();return;}
            ThemeStore.Change changed=BodyFontStore.select(this,next);
            if(changed==ThemeStore.Change.SAVED){themeRebuild=true;recreate();}
            else if(changed==ThemeStore.Change.FAILED)Toast.makeText(this,"Не удалось сохранить шрифт",Toast.LENGTH_SHORT).show();
        });
    }

    private void openMenu() {
        if(burgerModal==null)burgerModal=new KaretaModal(this);
        burgerModal.show("menu","Настройки","",
            new KaretaModal.Action("grid","Настройки приложения","Темы и доступы",this::openAppSettings),
            new KaretaModal.Action("bell","Уведомления","",this::localNotices),
            new KaretaModal.Action("car","Диагностика автомобиля ELM327","Выбор автомобиля",this::openGarageDiagnostics),
            new KaretaModal.Action("orders","Правила","",this::openRules),
            new KaretaModal.Action("qr","Подключить сервер по QR","Linux / MicroCore",this::startServerScan),
            new KaretaModal.Action("pin","Карты","Просмотр и загрузка",this::openMapSettings),
            new KaretaModal.Action("activity","Состояние сервера","Связь, справочники и технические параметры",this::openNodeSettings));
    }
    private void openAppSettings(){
        if(appSettingsModal==null)appSettingsModal=new KaretaModal(this);
        appSettingsModal.show("grid","Настройки приложения","",
            new KaretaModal.Action("grid","Темы оформления",themeLabel(ThemeStore.current(this)),this::openThemeChooser),
            new KaretaModal.Action("grid","Шрифт оформления",BodyFontStore.current(this).label,this::openBodyFontChooser),
            new KaretaModal.Action("activity","Доступы приложения","Разрешения Android",this::showFirstAccess),
            new KaretaModal.Action("chip","Хранилище справочников","",()->{if(referenceStorage==null)referenceStorage=new ReferenceStorageDialog(this);referenceStorage.show();}));
    }
    private void openGarageDiagnostics(){
        showTab(HOME_TAB);
        openWorld("garage",null);
        if(worldPane!=null)worldPane.garageDiagnostics();
    }
    private void openRules(){
        if(rulesModal==null)rulesModal=new KaretaModal(this);
        rulesModal.show("orders","Правила","Официальные правила сервиса пока не опубликованы. Доступы и передача данных требуют отдельного согласия.",
            new KaretaModal.Action("activity","Доступы приложения","",this::showFirstAccess));
    }
    private void openMapSettings(){
        if(mapSettingsModal==null)mapSettingsModal=new KaretaModal(this);
        mapSettingsModal.show("pin","Карты","",
            new KaretaModal.Action("pin","Открыть карту","Внутри Кареты",()->openMap(false)),
            new KaretaModal.Action("route","Загрузить географию и карту","Подписанный список и отдельное подтверждение",this::openGeoCatalogSetup));
    }
    private void openNodeSettings(){
        if(menuDialog!=null&&menuDialog.isShowing())return;
        menuDialog=showPersistentPanel("Состояние сервера",menuContent,false);
    }
    private void openPlatforms(){
        if(platformsDialog!=null&&platformsDialog.isShowing())return;
        platformsDialog=showPersistentPanel("Мои площадки",platforms,true);
    }
    private android.app.Dialog showPersistentPanel(String title,LinearLayout content,boolean platformPanel){
        if(content.getParent()!=null||isFinishing()||isDestroyed())return null;
        android.app.Dialog dialog=new android.app.Dialog(this);dialog.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE);
        LinearLayout root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);root.setClipChildren(false);root.setClipToPadding(false);pad(root,12,10);
        DashboardSurface.card(root,24,false);
        TextView heading=label(this,title,20,INK,true);heading.setAccessibilityHeading(true);add(root,heading,2);
        ScrollView viewport=new ScrollView(this);viewport.setClipChildren(true);viewport.setClipToPadding(true);viewport.addView(content);root.addView(viewport,new LinearLayout.LayoutParams(-1,0,1));
        TextView close=label(this,"Закрыть",15,ACCENT,true);close.setGravity(Gravity.CENTER);close.setMinHeight(dp(this,48));DashboardSurface.card(close,16,true);close.setOnClickListener(v->dialog.dismiss());add(root,close,6);
        dialog.setContentView(root);dialog.setOnDismissListener(d->{viewport.removeView(content);if(platformPanel){if(platformsDialog==dialog)platformsDialog=null;}else if(menuDialog==dialog)menuDialog=null;});
        dialog.show();android.view.Window window=dialog.getWindow();if(window!=null){
            window.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(android.graphics.Color.TRANSPARENT));window.addFlags(android.view.WindowManager.LayoutParams.FLAG_DIM_BEHIND);window.setDimAmount(ThemeStore.dialogDim(this));
            int[] safe=CityDialogWindow.safe(this,480,650,10,16);window.setGravity(Gravity.CENTER);window.setLayout(safe[0],safe[1]);
            window.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE|android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);
        }return dialog;
    }

    private void chooseContact() {
        if(currentTab!=ACCOUNT_TAB||mapVisible||archivePane!=null||catalogPane!=null)showTab(ACCOUNT_TAB);
        if(contactsPane!=null)return;
        contactsPane=new ContactsPane(this);sectionHost.removeAllViews();sectionHost.addView(contactsPane.create(),new android.widget.FrameLayout.LayoutParams(-1,-1));syncHermesContext();contactsPane.refresh();
    }

    private LinearLayout.LayoutParams tileParams(boolean gutter) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, -1, 1);
        if (gutter) params.leftMargin = dp(this, 8);
        return params;
    }

    private View hermesAction(String icon, String caption, boolean primary, Runnable action) {
        LinearLayout tile = new LinearLayout(this);
        tile.setOrientation(LinearLayout.VERTICAL);
        tile.setGravity(Gravity.CENTER);
        tile.setMinimumHeight(dp(this, 76));
        pad(tile, 4, 8);
        int fg = primary ? Color.WHITE : BRAND;
        surface(tile, primary ? ACCENT : SOFT, 20, 0, true);
        tile.addView(new HomeStyle.Icon(this, icon, fg), new LinearLayout.LayoutParams(dp(this, 24), dp(this, 24)));
        TextView text = label(this, caption, 13, primary ? Color.WHITE : INK, true);
        text.setGravity(Gravity.CENTER);
        text.setMinLines(2);
        text.setMaxLines(2);
        text.setEllipsize(android.text.TextUtils.TruncateAt.END);
        add(tile, text, 6);
        tile.setContentDescription("qr".equals(icon) ? "Сканировать QR" : caption);
        tile.setFocusable(true);
        tile.setOnClickListener(view -> action.run());
        return tile;
    }

    private void showCatalogPane(String query,int section,Bundle state){
        if(worldPane==null&&!shopsVisible&&organizationPane==null&&catalogPane==null&&archivePane==null){
            if(currentTab==HOME_TAB)homeScroll=sectionScroll.getScrollY();
            if(currentTab==COMMUNITY_TAB)communityScroll=sectionScroll.getScrollY();
        }
        if(catalogPane!=null)catalogPane.close();
        if(archivePane!=null){archivePane.close();archivePane=null;}
        if(worldPane!=null)worldPane.dismissVehicleChoice();
        worldPane=null;shopsVisible=false;mapVisible=false;
        if(organizationPane!=null){organizationPane.close();organizationPane=null;}
        if(currentTab==ACCOUNT_TAB&&contactsPane!=null){contactsPane.close();contactsPane=null;}
        catalogPane=new CatalogPane(this,query,section,state,()->showTab(currentTab),()->{Bundle a=new Bundle();a.putString("kind",ArchiveCatalog.SERVICES);a.putString("query",catalogPane.currentQuery());a.putBoolean("directory",true);openArchive(ArchiveCatalog.SERVICES,a);});
        sectionHost.removeAllViews();sectionHost.addView(catalogPane.create(),new android.widget.FrameLayout.LayoutParams(-1,-1));syncHermesContext();
    }

    private void expandDiagnostics(boolean expanded) {
        diagnostics.setVisibility(expanded ? View.VISIBLE : View.GONE);
        diagnosticToggle.setText(expanded ? "Диагностика  ▴" : "Диагностика  ▾");
    }

    private void mediaRow(LinearLayout parent, String icon, String title, int color, int iconFill) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        HomeStyle.Icon graphic = new HomeStyle.Icon(this, icon, color);
        surface(graphic, iconFill, 10, 0, false);
        row.addView(graphic, new LinearLayout.LayoutParams(dp(this,36),dp(this,36)));
        TextView name = label(this, title, 15, color, true);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1f);
        lp.leftMargin = dp(this, 10);
        row.addView(name, lp);
        parent.addView(row, new LinearLayout.LayoutParams(-1,-2));
    }

    private void connection(String title, int color, String detail) {
        connectionTitle.setText(title);
        LivePalette.text(connectionTitle,color);
        autoStatus.setText(detail);
        renderProbeEvidence();
    }

    private void renderProbeEvidence() {
        if (probeEvidence == null) return;
        if (trustedId == null || localId == null) {
            probeEvidence.setVisibility(View.GONE);
            return;
        }
        SharedPreferences prefs = trustPrefs();
        String recordedRoute = prefs.getString("probe_route", "");
        long when = prefs.getLong("probe_time", 0L);
        if (ReconnectPlan.validEvidence(trustedId, localId, prefs.getString("probe_peer", ""),
                prefs.getString("probe_local", ""), recordedRoute, when)) {
            java.util.Date date = new java.util.Date(when);
            probeEvidence.setText("Последний подтверждённый тестовый обмен: "
                + android.text.format.DateFormat.getMediumDateFormat(this).format(date)
                + ", " + android.text.format.DateFormat.getTimeFormat(this).format(date)
                + "\nАдрес на тот момент: " + recordedRoute
                + "\nЭто история проверки, не непрерывное соединение.");
        } else {
            probeEvidence.setText("Подтверждённый тестовый обмен пока не записан.");
        }
        probeEvidence.setVisibility(View.VISIBLE);
    }

    private EditText field(String hint, int length) {
        EditText field = new EditText(this);LivePalette.text(field,INK);LivePalette.hint(field,MUTED);DashboardSurface.card(field,14,false);
        field.setSingleLine(true);
        field.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        field.setFilters(new InputFilter[] {new InputFilter.LengthFilter(length)});
        field.setHint(hint);
        return field;
    }

    private String stateDirectory() {
        return new File(getNoBackupFilesDir(), "genesis-lab").getAbsolutePath();
    }

    private SharedPreferences sitesPrefs() {
        return getSharedPreferences("platforms", MODE_PRIVATE);
    }

    private Set<String> addedSites() {
        return new TreeSet<>(sitesPrefs().getStringSet("domains", new TreeSet<>()));
    }

    private void renderPlatforms() {
        platforms.removeAllViews();
        Set<String> added = addedSites();
        for (String host : OPEN_SITES) showPlatform(host, false);
        for (String host : added) {
            if (!Arrays.asList(OPEN_SITES).contains(host)) showPlatform(host, true);
        }
    }

    private void showPlatform(String domain, boolean removable) {
        int index = Arrays.asList(OPEN_SITES).indexOf(domain);
        LinearLayout button = new LinearLayout(this);
        button.setOrientation(LinearLayout.HORIZONTAL);
        button.setGravity(Gravity.CENTER_VERTICAL);
        pad(button, 12, 10);
        button.setMinimumHeight(dp(this,64));
        DashboardSurface.card(button,16,true);
        HomeStyle.Icon graphic = new HomeStyle.Icon(this, index < 0 ? "globe" : SITE_ICONS[index], ACCENT);
        DashboardSurface.badge(graphic,12,false);
        button.addView(graphic, new LinearLayout.LayoutParams(dp(this,40),dp(this,40)));
        LinearLayout labels = new LinearLayout(this);
        labels.setOrientation(LinearLayout.VERTICAL);
        labels.addView(label(this, index < 0 ? domain : SITE_NAMES[index], 16, INK, true));
        labels.addView(label(this, index < 0 ? "Добавленная площадка" : domain, 13, MUTED, false));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0,-2,1f);
        lp.leftMargin = dp(this,12);
        button.addView(labels,lp);
        button.addView(new HomeStyle.Icon(this,"open",MUTED),new LinearLayout.LayoutParams(dp(this,26),dp(this,26)));
        boolean nativeCatalog = CatalogStore.KARETA.equals(domain);
        button.setContentDescription((index < 0 ? domain : SITE_NAMES[index])
            + (nativeCatalog ? ", открыть каталог" : ", открыть данные площадки"));
        button.setFocusable(true);
        button.setOnClickListener(view -> {
            if (platformsDialog != null) platformsDialog.dismiss();
            startActivity(nativeCatalog ? new Intent(this, CatalogActivity.class)
                : new Intent(this, PlatformActivity.class).putExtra("domain", domain));
        });
        if (removable) button.setOnLongClickListener(view -> {
            if(platformRemoveModal==null)platformRemoveModal=new KaretaModal(this);
            platformRemoveModal.show("grid","Убрать площадку?",domain,
                new KaretaModal.Action("grid","Убрать","Только из вашего списка",()->{
                    Set<String> added=addedSites();added.remove(domain);
                    if(sitesPrefs().edit().putStringSet("domains",added).commit())renderPlatforms();
                    else Toast.makeText(this,"Не удалось изменить список",Toast.LENGTH_SHORT).show();
                }));
            return true;
        });
        add(platforms,button,8);
    }

    private void startScan(){startScan(false);}
    private void startServerScan(){startScan(true);}
    private void startScan(boolean server){
        if(checkSelfPermission(Manifest.permission.CAMERA)!=PackageManager.PERMISSION_GRANTED){
            requestPermissions(new String[]{Manifest.permission.CAMERA},server?CAMERA_SERVER:CAMERA);return;
        }
        startActivityForResult(new Intent(this,ScanActivity.class),server?SCAN_SERVER:SCAN);
    }

    @Override public void onRequestPermissionsResult(int code, String[] permissions, int[] grants) {
        super.onRequestPermissionsResult(code, permissions, grants);
        if ((code == CAMERA||code==CAMERA_SERVER) && grants.length == 1 && grants[0] == PackageManager.PERMISSION_GRANTED) startScan(code==CAMERA_SERVER);
        if(code==ContactsPane.READ&&contactsPane!=null)contactsPane.permissionResult(code);
        if(code==FIRST_ACCESS)afterFirstAccess();
        if(code==CITY_ACCESS&&checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION)==PackageManager.PERMISSION_GRANTED){cityPrefs().edit().putBoolean("city_auto",true).apply();detectCity();}
    }

    @Override public void onActivityResult(int code, int result, Intent data) {
        super.onActivityResult(code, result, data);
        if(code==HERMES_INTAKE){
            if(result==RESULT_OK&&data!=null){
                String action=data.getStringExtra("hermes_action");
                if("search".equals(action))openUnifiedSearch();else if("garage".equals(action))openWorld("garage",null);
            }
            return;
        }
        if(code==CHAT_SCREEN){
            if(result==RESULT_OK&&data!=null){
                String action=data.getStringExtra("chat_action");
                if("activate".equals(action))openAccountActivation();else if("search".equals(action))openUnifiedSearch();
            }
            return;
        }
        if ((code != SCAN&&code!=SCAN_SERVER) || result != RESULT_OK) return;
        QrInvite invite = QrInvite.parse(data == null ? null : data.getStringExtra("qr"));
        if(qrModal==null)qrModal=new KaretaModal(this);
        if(invite!=null&&!invite.acceptsPurpose(code==SCAN_SERVER)){
            qrModal.show("qr","Другой тип QR",code==SCAN_SERVER?"Для подключения нужен QR Linux / MicroCore.":"Для QR сервера используйте Настройки → Подключить сервер по QR.");return;
        }
        if(invite==null){
            qrModal.show("qr","QR не распознан","Код не является площадкой HTTPS или приглашением MicroCore LAN.");
        }else if(invite.domain!=null){
            qrModal.show("grid","Добавить площадку?",invite.domain+"\nВнешний сайт не открывается. Контакты, заказы и история не передаются.",
                new KaretaModal.Action("grid","Добавить","Источник данных",()->{
                    Set<String> added=addedSites();
                    if(Arrays.asList(OPEN_SITES).contains(invite.domain)||added.contains(invite.domain))Toast.makeText(this,"Уже в списке",Toast.LENGTH_SHORT).show();
                    else if(added.size()>=32||!sitesPrefs().edit().putStringSet("domains",append(added,invite.domain)).commit())Toast.makeText(this,"Не удалось добавить площадку",Toast.LENGTH_SHORT).show();
                    else renderPlatforms();
                }));
        }else if(invite.token!=null){
            if(localId==null)return;
            qrModal.show("qr","Подключить Linux-узел?","Адрес: "+invite.route+"\nID Linux: "+invite.peer+"\n\nНа Linux сверьте ID этого телефона: "+localId,
                new KaretaModal.Action("route","Подключить","После сверки идентификаторов",()->pair(invite)));
        }else{
            qrModal.show("qr","Тестовый Linux-узел",invite.route+"\nПубличный ID: "+invite.peer+"\nПодключение сработает, если Linux уже разрешил доступ этого телефона.",
                new KaretaModal.Action("route","Сохранить и подключиться","Явное подтверждение",()->{peer.setText(invite.peer);address.setText(invite.route);saveTrust();}));
        }
    }

    private void pair(QrInvite invite) {
        if (busy || localId == null || localId.equals(invite.peer)) {
            Toast.makeText(this, "Дождись текущей операции и повтори сканирование", Toast.LENGTH_SHORT).show();
            return;
        }
        final long ticket = ++generation;
        busy = true;
        controls();
        handler.removeCallbacks(reconnect);
        connection("Подтверди телефон на Linux", INK, "Сверь ID на двух экранах и введи на Linux yes.");
        final String dir = stateDirectory();
        WORKER.execute(() -> {
            CatalogPairMutation mutation = null;
            boolean accepted = false;
            try {
                // Retire the old catalog pin before native pairing; the lease
                // spans the actual native call and current UI trust commit.
                mutation = CatalogAndroidPairMutation.begin(getApplicationContext());
                accepted = nativePair(dir, invite.peer, invite.route, invite.token);
            } catch (java.io.IOException | RuntimeException | LinkageError unavailable) {
                // No new catalog trust is established by a failed operation.
            }
            final CatalogPairMutation held = mutation;
            final boolean paired = accepted;
            if (!handler.post(() -> finishPair(invite, ticket, held, paired))) {
                closePairMutation(held);
            }
        });
    }

    private static boolean closePairMutation(CatalogPairMutation mutation) {
        if (mutation == null) return true;
        try { mutation.close(); return true; }
        catch (java.io.IOException | RuntimeException unavailable) { return false; }
    }

    private void finishPair(QrInvite invite, long ticket, CatalogPairMutation mutation, boolean accepted) {
        final boolean current = visible && !isDestroyed() && !isFinishing() && ticket == generation;
        final boolean[] saved = {false};
        boolean confirmed = false;
        boolean retired;
        try {
            if (current && mutation != null && accepted) {
                try {
                    confirmed = mutation.finishPair(true, true, invite.peer, invite.route, () -> {
                        saved[0] = commitTrustValues(invite.peer, invite.route);
                        return saved[0];
                    });
                } catch (java.io.IOException | RuntimeException unavailable) {
                    // Ordinary trust may have committed; catalog pin is not confirmed.
                }
            }
        } finally {
            // Always release even on unexpected failure, without suppressing it.
            retired = closePairMutation(mutation);
        }
        if (isDestroyed() || isFinishing()) return;
        busy = false;
        controls();
        if (!current) { schedule(0); return; }
        if (saved[0]) {
            peer.setText(invite.peer);
            address.setText(invite.route);
            applySavedTrust(invite.peer, invite.route);
            if (!confirmed || !retired)
                autoStatus.setText("Узел сохранён. Разрешение справочников не подтверждено; повторите сопряжение после закрытия сеанса.");
        } else {
            connection("Сопряжение не завершено", WARNING,
                mutation == null ? "Закройте сеанс справочников и повторите."
                                 : "Запустите новое приглашение Linux и повторите.");
            schedule(2000);
        }
    }

    private static Set<String> append(Set<String> sites, String domain) {
        sites.add(domain);
        return sites;
    }

    /** Recreate only the visible archive shell after a source/city context change.
     * Save query/scroll and nested selections; each reader revalidates exact binding.
     * Do not change archive-return flags or the tab/header; detached panes stay detached. */
    private void refreshVisibleReference(){
        if(sectionHost==null||isFinishing()||isDestroyed())return;
        if(archivePane!=null&&archivePane.view()!=null&&archivePane.view().getParent()==sectionHost){
            Bundle state=archivePane.saveState();archivePane.close();sectionHost.removeAllViews();
            archivePane=new ArchivePane(this,state.getString("kind",ArchiveCatalog.SERVICES),state,this::closeArchive,q->showCatalogPane(q,-1,null));
            sectionHost.addView(archivePane.create(),new android.widget.FrameLayout.LayoutParams(-1,-1));syncHermesContext();
        }else if(servicesTabPane!=null&&servicesTabPane.view()!=null&&servicesTabPane.view().getParent()==sectionHost){
            Bundle state=servicesTabPane.saveState();servicesTabPane.close();sectionHost.removeAllViews();
            servicesTabPane=new ArchivePane(this,state.getString("kind",ArchiveCatalog.SERVICES),state,()->showTab(HOME_TAB),null,true);
            sectionHost.addView(servicesTabPane.create(),new android.widget.FrameLayout.LayoutParams(-1,-1));
        }
    }

    @Override
    protected void onStart() {
        super.onStart();
        visible = true;
        checkCatalogGuide(false);
        if(refreshReferencesAfterStop){refreshReferencesAfterStop=false;refreshVisibleReference();}
        if(cityPrefs().getBoolean("city_auto",false))detectCity();
        if(currentTab==ACCOUNT_TAB&&contactsPane!=null)contactsPane.refresh();
        // The order screen may have authenticated a new route for this same peer.
        if (trustedId != null && localId != null) {
            SharedPreferences prefs = trustPrefs();
            if (trustedId.equals(prefs.getString("peer", ""))
                && localId.equals(prefs.getString("local", ""))) {
                String saved = prefs.getString("route", "");
                if (!saved.equals(trustedRoute) && ReconnectPlan.validPeer(trustedId, saved)) {
                    if (trustedRoute.equals(address.getText().toString())) address.setText(saved);
                    trustedRoute = saved;
                }
            }
        }
        refreshLabReceipt();
        schedule(0);
    }

    @Override
    protected void onStop() {
        if(themeChooser!=null)themeChooser.dismiss();if(ThemeStore.cancelPreview(this))repaintTheme();
        visible = false;refreshReferencesAfterStop=true;catalogGuideEpoch.advance();
        if(cityLocation!=null)cityLocation.cancel();
        generation++;
        handler.removeCallbacks(reconnect);
        super.onStop();
    }

    private boolean currentLabPair(String peerId, String ownId) {
        SharedPreferences prefs = trustPrefs();
        return peerId.equals(prefs.getString("peer", ""))
            && ownId.equals(prefs.getString("local", ""))
            && ReconnectPlan.validPeer(peerId, prefs.getString("route", ""));
    }

    private void refreshLabReceipt() {
        final long ticket = ++labReceiptRead;
        labReceipt.setVisibility(View.GONE);
        labReceipt.setOnClickListener(null);
        final String ownId = localId;
        final String peerId = trustedId;
        if (!visible || ownId == null || peerId == null || !currentLabPair(peerId, ownId)) return;
        final String directory = stateDirectory();
        WORKER.execute(() -> {
            String value = null;
            try {
                value = nativeSavedLabOrder(directory, peerId, ownId);
            } catch (LinkageError unavailable) {
                // Keep the receipt hidden when the native journal cannot be read.
            }
            final String caption = OrderLabStatus.read(value).homeCaption();
            runOnUiThread(() -> {
                if (!visible || isDestroyed() || isFinishing() || ticket != labReceiptRead
                    || !currentLabPair(peerId, ownId) || caption == null) return;
                labReceiptStatus.setText(caption);
                labReceipt.setFocusable(true);
                labReceipt.setOnClickListener(v -> {
                    if (currentLabPair(peerId, ownId)) startActivity(
                        new Intent(this, OrderLabActivity.class).putExtra("lan", true));
                });
                labReceipt.setVisibility(View.VISIBLE);
            });
        });
    }

    private SharedPreferences trustPrefs() {
        return getSharedPreferences("lab-trust", MODE_PRIVATE);
    }

    private void loadTrust() {
        SharedPreferences prefs = trustPrefs();
        String id = prefs.getString("peer", "");
        String route = prefs.getString("route", "");
        if (localId.equals(prefs.getString("local", "")) && ReconnectPlan.validPeer(id, route)) {
            trustedId = id;
            trustedRoute = route;
            peer.setText(id);
            address.setText(route);
            connection("Узел сохранён", INK, route);
        }
    }

    private void saveTrust() {
        String id = peer.getText().toString().trim();
        String route = address.getText().toString().trim();
        if (localId == null || !ReconnectPlan.validPeer(id, route) || id.equalsIgnoreCase(localId)) {
            autoStatus.setText("Проверь ID другого узла и его частный IPv4:порт.");
            return;
        }
        boolean saved = false;
        boolean retired = true;
        try (CatalogPairMutation mutation = CatalogAndroidPairMutation.begin(getApplicationContext())) {
            saved = mutation.finishManual(() -> commitTrustValues(id, route));
        } catch (java.io.IOException | RuntimeException unavailable) {
            retired = false;
        }
        if (saved) applySavedTrust(id, route);
        if (!retired) autoStatus.setText("Закрытие допуска справочников не подтверждено. Закройте сеанс и повторите.");
        else if (!saved) autoStatus.setText("Не удалось сохранить узел.");
    }

    private boolean commitTrustValues(String id, String route) {
        return trustPrefs().edit().putString("peer", id).putString("route", route)
            .putString("local", localId).commit();
    }

    private void applySavedTrust(String id, String route) {
        trustedId = id;
        trustedRoute = route;
        checkCatalogGuide(false);
        generation++;
        retry.reset();
        connection("Узел сохранён", INK, route);
        refreshLabReceipt();
        controls();
        schedule(0);
    }

    private void clearTrust() {
        boolean cleared = false;
        boolean retired = true;
        try (CatalogPairMutation mutation = CatalogAndroidPairMutation.begin(getApplicationContext())) {
            cleared = mutation.finishManual(() -> trustPrefs().edit().clear().commit());
        } catch (java.io.IOException | RuntimeException unavailable) {
            retired = false;
        }
        if (!cleared) {
            autoStatus.setText("Отключение не подтверждено. Закройте сеанс справочников и повторите.");
            return;
        }
        generation++;
        handler.removeCallbacks(reconnect);
        trustedId = null;
        checkCatalogGuide(false);
        trustedRoute = null;
        retry.reset();
        connection("Нет подключённого узла", INK, "Автоподключение выключено.");
        if (!retired) autoStatus.setText("Узел удалён. Закрытие допуска справочников не подтверждено.");
        refreshLabReceipt();
        controls();
    }

    private void schedule(long delay) {
        handler.removeCallbacks(reconnect);
        if (visible && !busy && localId != null && trustedId != null) {
            handler.postDelayed(reconnect, delay);
        }
    }

    private void autoPull() {
        if (visible && !busy && trustedId != null) {
            runExchange(trustedId, trustedRoute, false, true);
        }
    }

    private void controls() {
        boolean enabled = !busy && localId != null;
        add.setEnabled(enabled);
        pull.setEnabled(enabled);
        send.setEnabled(enabled);
        trust.setEnabled(enabled);
        forget.setEnabled(trustedId != null);
        checkConnection.setEnabled(enabled && trustedId != null);
    }

    private void exchange(boolean sending) {
        String id = peer.getText().toString().trim();
        String route = address.getText().toString().trim();
        if (!ReconnectPlan.validPeer(id, route)) {
            networkStatus.setText("Введи публичный ID из строки READY и частный IPv4:порт.");
            return;
        }
        runExchange(id, route, sending, false);
    }

    private String recover(String dir, String id, String route) {
        android.net.wifi.WifiManager wifi = (android.net.wifi.WifiManager) getApplicationContext()
            .getSystemService(WIFI_SERVICE);
        if (wifi == null) return null;
        android.net.wifi.WifiManager.MulticastLock lock = null;
        try {
            lock = wifi.createMulticastLock("microcore:lab-discovery");
            lock.setReferenceCounted(false);
            lock.acquire();
            return nativeRecover(dir, id, route);
        } catch (RuntimeException | LinkageError unavailable) {
            return null;
        } finally {
            if (lock != null && lock.isHeld()) lock.release();
        }
    }

    private void runExchange(String id, String route, boolean sending, boolean automatic) {
        final String dir = stateDirectory();
        final long ticket = generation;
        final boolean mayDiscover = automatic && !sending && android.os.SystemClock.elapsedRealtime() >= nextDiscovery;
        busy = true;
        controls();
        handler.removeCallbacks(reconnect);
        TextView label = automatic ? autoStatus : networkStatus;
        if (automatic) connection("Подключение…", INK, route);
        else label.setText("Подключаюсь к тестовому узлу…");
        WORKER.execute(() -> {
            final String direct = nativeExchange(dir, id, route, sending);
            final boolean attempted = direct == null && mayDiscover;
            final String hint = attempted ? recover(dir, id, route) : null;
            final String[] found = hint == null ? new String[0] : hint.split("\n", -1);
            final boolean moved = found.length == 2 && ReconnectPlan.validPeer(id, found[0])
                && !route.equals(found[0]) && found[1].matches("[0-9]{1,39}");
            final String result = moved ? found[1] : direct;
            runOnUiThread(() -> {
                if (isDestroyed() || isFinishing()) return;
                busy = false;
                controls();
                if (!visible || ticket != generation) {
                    schedule(0);
                    return;
                }
                if (automatic) {
                    if (attempted) nextDiscovery = android.os.SystemClock.elapsedRealtime() + 30_000;
                    if (moved && id.equals(trustedId) && route.equals(trustedRoute)
                            && trustPrefs().edit().putString("route", found[0]).commit()) {
                        trustedRoute = found[0];
                        address.setText(trustedRoute);
                    }
                    if (result == null) connection("Тестовый обмен не подтверждён", WARNING,
                        "Проверь обычное тестовое окно Linux (не режим --orders). Это не доказательство отключения устройства.");
                    else {
                        String checkedRoute = moved ? found[0] : route;
                        if (id.equals(trustedId) && localId != null && currentLabPair(id, localId)) {
                            trustPrefs().edit().putString("probe_peer", id)
                                .putString("probe_local", localId).putString("probe_route", checkedRoute)
                                .putLong("probe_time", System.currentTimeMillis()).apply();
                        }
                        connection("Тестовый обмен подтверждён", GOOD,
                            moved ? "Подтверждён новый адрес: " + checkedRoute : checkedRoute);
                    }
                    networkStatus.setText(result == null ? "Автоматический обмен не подтверждён."
                        : "В журнале событий от этого узла: " + result);
                    schedule(retry.after(result != null));
                } else {
                    if (result == null) {
                        label.setText("Обмен не подтверждён. Проверь Wi-Fi, адрес и допуск.");
                    } else {
                        label.setText(sending
                            ? ("0".equals(result) ? "Уже было сохранено на Linux" : "Linux подтвердил запись: " + result)
                            : "В журнале событий от этого узла: " + result);
                    }
                    schedule(2000);
                }
            });
        });
    }

    private void refresh(boolean append) {
        busy = true;
        controls();
        status.setText("Проверяю локальный журнал…");
        final String directory = stateDirectory();
        WORKER.execute(() -> {
            String result = null;
            try {
                System.loadLibrary("microcore_android");
                result = nativeStatus(directory, append);
            } catch (LinkageError error) {
                // Keep the write action disabled if the bundled ABI cannot load.
            }
            final String[] fields = result == null ? new String[0] : result.split("\n", -1);
            runOnUiThread(() -> {
                if (isDestroyed() || isFinishing()) return;
                busy = false;
                if (fields.length != 2) {
                    localId = null;
                    controls();
                    status.setText("Не удалось открыть или обновить тестовый узел. Данные не сбрасывались.");
                    return;
                }
                status.setText("Публичный ID устройства\n" + fields[0]
                    + "\n\nСохранено событий: " + fields[1]);
                if (localId == null) {
                    localId = fields[0];
                    loadTrust();
                    refreshLabReceipt();
                }
                controls();
                schedule(0);
            });
        });
    }
}
