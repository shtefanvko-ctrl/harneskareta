package org.microcore.genesis.lab;
import java.util.HashSet;
final class BodyFontTest {
    public static void main(String[] args){
        if(BodyFont.restore(null)!=BodyFont.IBM_PLEX||BodyFont.restore("unknown")!=BodyFont.IBM_PLEX||BodyFont.restore("")!=BodyFont.IBM_PLEX)throw new AssertionError("fallback");
        HashSet<String> assets=new HashSet<>();
        for(BodyFont f:BodyFont.values()){
            if(BodyFont.restore(f.name())!=f||!assets.add(f.asset)||!f.asset.startsWith("fonts/"))throw new AssertionError(f);
        }
        if(assets.size()!=5)throw new AssertionError("choice count");
        System.out.println("PASS local body font choice, stable ids and default");
    }
}
