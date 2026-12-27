package org.microcore.genesis.lab;

import java.util.*;

/** Verified domain mapping, not inference from title words or fabricated availability. */
enum ServiceDomain {
    AUTOMOBILE("auto","Автомобиль","car"),
    HOME("home","Дом","house"),
    DEVICE("device","Устройство","chip");
    final String key,title,icon;
    ServiceDomain(String key,String title,String icon){this.key=key;this.title=title;this.icon=icon;}
    private static final Map<String,String> VERIFIED_AUTO;
    static {
        LinkedHashMap<String,String> map=new LinkedHashMap<>();
        map.put("maintenance","Техническое обслуживание");map.put("diagnostics","Диагностика");
        map.put("wash","Автомойка");map.put("detailing","Детейлинг");map.put("engine","Двигатель");
        map.put("fuel","Топливная система");map.put("cooling_heating","Охлаждение и отопление");
        map.put("climate","Кондиционеры");map.put("exhaust","Выхлопная система");
        map.put("transmission","Трансмиссия и сцепление");map.put("suspension_steering","Ходовая и рулевое");
        map.put("electrical","Автоэлектрика");map.put("lighting","Освещение");
        map.put("multimedia_security","Автозвук и безопасность");map.put("brakes","Тормозная система");
        map.put("tires","Шиномонтаж");map.put("alignment","Развал-схождение");
        map.put("body_welding","Кузовные и сварочные работы");map.put("paint","Малярные работы");map.put("glass","Автостёкла");
        VERIFIED_AUTO=Collections.unmodifiableMap(map);
    }
    static ServiceDomain restore(String key){
        for(ServiceDomain domain:values())if(domain.key.equals(key))return domain;
        return null;
    }
    /** Pinned category identity+caption from the verified local automotive seed.
     * Unknowns remain reachable through all categories and search. New signed
     * domain metadata requires its own schema/integrity gate, not guesses. */
    static ServiceDomain verified(String categoryId,String categoryTitle){
        if(categoryId==null||categoryTitle==null)return null;
        return categoryTitle.equals(VERIFIED_AUTO.get(categoryId))?AUTOMOBILE:null;
    }
    static boolean includes(ServiceDomain domain,String categoryId,String categoryTitle){
        return domain==null||domain==verified(categoryId,categoryTitle);
    }
}
