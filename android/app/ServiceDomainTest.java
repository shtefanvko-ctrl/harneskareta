package org.microcore.genesis.lab;
final class ServiceDomainTest {
    public static void main(String[] args){
        if(ServiceDomain.values().length!=3)throw new AssertionError("exact three cards");
        if(ServiceDomain.restore("auto")!=ServiceDomain.AUTOMOBILE||ServiceDomain.restore("home")!=ServiceDomain.HOME||ServiceDomain.restore("device")!=ServiceDomain.DEVICE||ServiceDomain.restore("bad")!=null||ServiceDomain.restore(null)!=null)throw new AssertionError("stable state");
        for(String[] pair:new String[][]{
            {"maintenance","Техническое обслуживание"},{"diagnostics","Диагностика"},{"wash","Автомойка"},{"detailing","Детейлинг"},{"engine","Двигатель"},{"fuel","Топливная система"},{"cooling_heating","Охлаждение и отопление"},{"climate","Кондиционеры"},{"exhaust","Выхлопная система"},{"transmission","Трансмиссия и сцепление"},{"suspension_steering","Ходовая и рулевое"},{"electrical","Автоэлектрика"},{"lighting","Освещение"},{"multimedia_security","Автозвук и безопасность"},{"brakes","Тормозная система"},{"tires","Шиномонтаж"},{"alignment","Развал-схождение"},{"body_welding","Кузовные и сварочные работы"},{"paint","Малярные работы"},{"glass","Автостёкла"}}){
            if(ServiceDomain.verified(pair[0],pair[1])!=ServiceDomain.AUTOMOBILE||ServiceDomain.includes(ServiceDomain.HOME,pair[0],pair[1])||ServiceDomain.includes(ServiceDomain.DEVICE,pair[0],pair[1]))throw new AssertionError(pair[0]);
        }
        if(ServiceDomain.verified("climate","Домашние кондиционеры")!=null||ServiceDomain.verified("test_26","Диагностика")!=null||ServiceDomain.verified(null,null)!=null)throw new AssertionError("identity mismatch");
        if(!ServiceDomain.includes(null,"test_26","ТЕСТ категория 26")||ServiceDomain.includes(ServiceDomain.AUTOMOBILE,"test_26","ТЕСТ категория 26"))throw new AssertionError("unknown remains global");
        System.out.println("ServiceDomainTest 20 exact pairs and unknown global passed");
    }
}
