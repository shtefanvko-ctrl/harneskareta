package org.microcore.genesis.lab;

/** Never remove an existing back action if the shared replacement is unavailable or ambiguous. */
final class SectionBackPolicy {
    static final int TOP_ONLY=0, REPLACE_ONE=1, FALLBACK=2, NONE=3;
    static int choose(boolean navigationVisible,int existingActions,boolean overlay){
        if(existingActions<0)throw new IllegalArgumentException("negative count");
        if(!navigationVisible||existingActions>1)return existingActions>0?TOP_ONLY:NONE;
        if(existingActions==1)return REPLACE_ONE;
        return overlay?FALLBACK:NONE;
    }
}
