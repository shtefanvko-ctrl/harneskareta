package org.microcore.genesis.lab;

/** Stable local preference. Unknown and missing values select the approved default. */
enum BodyFont {
    IBM_PLEX("IBM Plex Sans","ibm-plex"),
    INTER("Inter","inter"),
    GOLOS("Golos Text","golos"),
    NOTO("Noto Sans","noto"),
    MONTSERRAT("Montserrat","montserrat");
    final String label,asset;
    BodyFont(String label,String asset){this.label=label;this.asset="fonts/"+asset+".ttf";}
    static BodyFont restore(String value){
        if(value!=null)for(BodyFont f:values())if(f.name().equals(value))return f;
        return IBM_PLEX;
    }
}
