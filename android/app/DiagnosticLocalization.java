package org.microcore.genesis.lab;

import java.util.*;

/** Generic OBD-II evidence localization. No physical engine orientation without verified model-specific layout.
 * Source: shipped OBDex CC0 reference rows P0011, P0021, P0171/2/4/5, P0300-0312.
 * Do not infer cylinder-to-bank membership from unrelated models or a DTC alone.
 */
final class DiagnosticLocalization {
    enum System { MISFIRE, FUEL_MIXTURE, CAM_TIMING, UNKNOWN }
    static final class Evidence {
        final String code;final System system;final int bank,cylinder;final String meaning;
        Evidence(String code,System system,int bank,int cylinder,String meaning){this.code=code;this.system=system;this.bank=bank;this.cylinder=cylinder;this.meaning=meaning;}
    }
    static List<Evidence> interpret(Collection<String> raw){
        List<Evidence> out=new ArrayList<>();Set<String> seen=new LinkedHashSet<>();
        if(raw==null)return Collections.emptyList();
        for(String item:raw){
            if(item==null)continue;
            String code=item.trim().toUpperCase(Locale.ROOT);
            if(!code.matches("[PBCU][0-3][0-9A-F]{3}")||!seen.add(code))continue;
            if(seen.size()>64)break;
            if(code.equals("P0300"))out.add(new Evidence(code,System.MISFIRE,0,0,"Случайные/множественные пропуски воспламенения"));
            else if(code.matches("P03(0[1-9]|1[0-2])")){
                int cylinder=Integer.parseInt(code.substring(3));
                out.add(new Evidence(code,System.MISFIRE,0,cylinder,"Пропуски воспламенения, цилиндр №"+cylinder));
            }else if(code.equals("P0011")||code.equals("P0021")){
                int bank=code.equals("P0011")?1:2;
                out.add(new Evidence(code,System.CAM_TIMING,bank,0,"Фазы распредвала A: опережение/работа системы, Bank "+bank));
            }else if(Arrays.asList("P0171","P0172","P0174","P0175").contains(code)){
                int bank=code.equals("P0171")||code.equals("P0172")?1:2;
                boolean rich=code.equals("P0172")||code.equals("P0175");
                out.add(new Evidence(code,System.FUEL_MIXTURE,bank,0,(rich?"Богатая":"Бедная")+" смесь, Bank "+bank));
            }else out.add(new Evidence(code,System.UNKNOWN,0,0,"Точное значение — в справочнике кодов. Локализация не подтверждена."));
        }
        return Collections.unmodifiableList(out);
    }
    static String geometryNotice(){return "Условная схема: номер цилиндра и номер банка не задают физическое расположение. Нужны подтверждённые двигатель, модель, год и схема производителя.";}
    static List<Evidence> forBank(List<Evidence> evidence,int bank){
        if(bank<1||bank>2)return Collections.emptyList();
        List<Evidence> out=new ArrayList<>();for(Evidence e:evidence)if(e.bank==bank)out.add(e);
        return Collections.unmodifiableList(out);
    }
    static List<Evidence> forCylinder(List<Evidence> evidence,int cylinder){
        if(cylinder<1||cylinder>12)return Collections.emptyList();
        List<Evidence> out=new ArrayList<>();for(Evidence e:evidence)if(e.cylinder==cylinder)out.add(e);
        return Collections.unmodifiableList(out);
    }
}
