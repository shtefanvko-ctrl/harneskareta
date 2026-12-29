package org.microcore.genesis.lab;

/** Process-confirmed baseline for both keys in the same visual settings file.
 * A failed disk write may already change SharedPreferences memory. Never treat
 * that as saved, or let a later write flush the indeterminate memory. */
final class VisualPreferenceState {
    interface Backend {
        String read(String key);
        boolean write(String key,String value);
        boolean writeSetup(String theme,String font,String role);
    }
    enum Result { UNCHANGED, SAVED, FAILED }
    static final String THEME="theme", FONT="body_font", ROLE="first_setup_role_v1";
    private boolean loaded,uncertain;
    private int setupRole=FirstSetupFlow.SELECT;
    private ThemePalette.Theme theme=ThemePalette.Theme.BRAND;
    private BodyFont font=BodyFont.IBM_PLEX;
    private void load(Backend backend){
        if(loaded)return;loaded=true;
        try{theme=ThemeSelection.restore(backend.read(THEME)).active;}
        catch(ClassCastException invalid){theme=ThemePalette.Theme.BRAND;}
        catch(RuntimeException unavailable){uncertain=true;}
        try{font=BodyFont.restore(backend.read(FONT));}
        catch(ClassCastException invalid){font=BodyFont.IBM_PLEX;}
        catch(RuntimeException unavailable){uncertain=true;}
        try{setupRole=FirstSetupFlow.savedRole(backend.read(ROLE));}
        catch(ClassCastException invalid){setupRole=FirstSetupFlow.SELECT;}
        catch(RuntimeException unavailable){uncertain=true;}
    }
    synchronized int setupRole(Backend backend){load(backend);return setupRole;}
    synchronized Result completeSetup(Backend backend,FirstSetupFlow choice){
        load(backend);if(uncertain||choice==null||!choice.ready())return Result.FAILED;
        if(setupRole>=0)return setupRole==choice.role&&theme==choice.theme&&font==choice.font?Result.UNCHANGED:Result.FAILED;
        try{if(backend.writeSetup(choice.theme.name(),choice.font.name(),Integer.toString(choice.role))){
            theme=choice.theme;font=choice.font;setupRole=choice.role;return Result.SAVED;
        }}catch(RuntimeException failed){}
        uncertain=true;return Result.FAILED;
    }
    synchronized ThemePalette.Theme theme(Backend backend){load(backend);return theme;}
    synchronized BodyFont font(Backend backend){load(backend);return font;}
    synchronized Result selectTheme(Backend backend,ThemePalette.Theme next){
        load(backend);if(uncertain)return Result.FAILED;
        if(next==null||next==theme)return Result.UNCHANGED;
        if(!commit(backend,THEME,next.name()))return Result.FAILED;
        theme=next;return Result.SAVED;
    }
    synchronized Result selectFont(Backend backend,BodyFont next){
        load(backend);if(uncertain)return Result.FAILED;
        if(next==null||next==font)return Result.UNCHANGED;
        if(!commit(backend,FONT,next.name()))return Result.FAILED;
        font=next;return Result.SAVED;
    }
    private boolean commit(Backend backend,String key,String value){
        try{if(backend.write(key,value))return true;}catch(RuntimeException failed){}
        uncertain=true;return false;
    }
}
