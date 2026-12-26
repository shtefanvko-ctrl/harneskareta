package org.microcore.genesis.lab;
import java.util.*;
/** Map scope for an official KATO selection; only exact bilingual names and same region.
 * Never treat the KATO number as GeoNames ID, infer a nearest city or invent coordinates. */
final class KatoGeoScope {
    static GeoCityScope.Match resolve(KatoCityIndex index,String code,String name,String region,List<GeoCityScope.Match> places) {
        if(index==null||code==null||!code.matches("[0-9]{9}"))return null;
        List<KatoCityIndex.City> exact=index.search(code);
        if(exact.size()!=1)return null;
        KatoCityIndex.City city=exact.get(0);
        if(!code.equals(city.kato)||!GeoCityScope.norm(name).equals(GeoCityScope.norm(city.ru))||
            !GeoCityScope.norm(region).equals(GeoCityScope.norm(city.referenceRegion())))return null;
        // KATO itself attests both language names for the same administratively scoped city.
        return GeoCityScope.resolve(city.ru,city.referenceRegion(),city.ru,city.kk,places);
    }
}
