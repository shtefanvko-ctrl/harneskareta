package org.microcore.genesis.lab;
final class ProfessionTileDesignTest {
    static void need(boolean condition,String label){if(!condition)throw new AssertionError(label);}
    public static void main(String[] args){
        java.util.Set<String> all=new java.util.HashSet<>();
        for(ServiceDomain domain:ServiceDomain.values()){
            need(!ProfessionTileDesign.tiles(domain).isEmpty(),"empty "+domain);
            for(ProfessionTileDesign.Tile tile:ProfessionTileDesign.tiles(domain)){
                need(all.add(tile.label),"duplicate label");
                need(ProfessionTileDesign.query(domain,tile.label).equals(tile.label),"exact label");
                for(ServiceDomain other:ServiceDomain.values())if(other!=domain)need(ProfessionTileDesign.query(other,tile.label)==null,"foreign domain");
            }
            try{ProfessionTileDesign.tiles(domain).clear();throw new AssertionError("mutable");}catch(UnsupportedOperationException expected){}
        }
        need(all.size()==11,"eleven reference search terms");
        need(ProfessionTileDesign.tiles(null).isEmpty(),"unknown domain");
        need(ProfessionTileDesign.query(null,"Автомеханик")==null,"unknown query");
        need(ProfessionTileDesign.query(ServiceDomain.HOME,"электрик")==null,"not a registered shortcut");
        need(ProfessionTileDesign.query(ServiceDomain.HOME,null)==null,"null");
        need(ProfessionTileDesign.show(false,"  "),"blank");
        need(!ProfessionTileDesign.show(false,"CIQA"),"current query retained");
        need(!ProfessionTileDesign.show(true,""),"organization excluded");
        need(!ProfessionTileDesign.show(false,null),"null");
        need(ProfessionTileDesign.columns(320,1f)==1,"narrow");
        need(ProfessionTileDesign.columns(360,1f)==2,"normal");
        need(ProfessionTileDesign.columns(480,1.3f)==1,"large font");
        System.out.println("ProfessionTileDesignTest PASS: 3 domains, 11 exact search shortcuts, cross-domain refusals, immutable, responsive");
    }
}
