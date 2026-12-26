package org.microcore.genesis.lab;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;
import org.json.*;

/** Small official city index, distinct from downloaded GeoNames/OSM references. */
final class KatoCityIndex {
    static final String ASSET="kz-cities-kato-20261217.json";
    static final String SOURCE="БНС РК · КАТО · 17.12.2026";
    static final String SHA="4152e1d92ef2575fb7e5bdb53f9a3f8b201141c4fac59c6c0b25c7be976e1927";
    static final int COUNT=90, SIZE=14688;
    static final class City {
        final String kato,ru,kk,regionRu,regionKk;
        City(String kato,String ru,String kk,String regionRu,String regionKk){
            this.kato=kato;this.ru=ru;this.kk=kk;this.regionRu=regionRu;this.regionKk=regionKk;
        }
        /** Canonical region spelling shared by local registry mapping. No guessed GeoNames ID. */
        String referenceRegion(){
            switch(regionRu){
                case "область Абай":return "Абайская область";
                case "область Жетісу":return "Жетысуская область";
                case "область Ұлытау":return "Улутауская область";
                case "":return ru;
                default:return regionRu;
            }
        }
    }
    private final List<City> cities;
    private KatoCityIndex(List<City> cities){this.cities=Collections.unmodifiableList(new ArrayList<>(cities));}
    static KatoCityIndex read(InputStream input)throws IOException {
        try {
            ByteArrayOutputStream out=new ByteArrayOutputStream(SIZE);
            byte[] buf=new byte[4096];int n,total=0;
            while((n=input.read(buf))!=-1){total+=n;if(total>SIZE)throw new IOException("KATO size");out.write(buf,0,n);}
            byte[] bytes=out.toByteArray();
            if(total!=SIZE)throw new IOException("KATO length");
            StringBuilder hex=new StringBuilder();
            for(byte value:MessageDigest.getInstance("SHA-256").digest(bytes))hex.append(String.format(Locale.ROOT,"%02x",value&255));
            if(!SHA.equals(hex.toString()))throw new IOException("KATO checksum");
            JSONObject document=new JSONObject(new String(bytes,StandardCharsets.UTF_8));
            JSONArray values=document.getJSONArray("cities");if(values.length()!=COUNT)throw new IOException("KATO count");
            Set<String> ids=new HashSet<>();List<City> rows=new ArrayList<>();
            for(int i=0;i<values.length();i++){
                JSONObject v=values.getJSONObject(i);String id=v.getString("kato"),ru=v.getString("ru"),kk=v.getString("kk");
                String rr=v.getString("regionRu"),rk=v.getString("regionKk");
                if(!id.matches("[0-9]{9}")||!ids.add(id)||ru.trim().isEmpty()||kk.trim().isEmpty()||rr.isEmpty()!=rk.isEmpty())throw new IOException("KATO row");
                rows.add(new City(id,ru,kk,rr,rk));
            }
            return new KatoCityIndex(rows);
        }catch(IOException e){throw e;}catch(Exception e){throw new IOException("KATO asset invalid",e);}
    }
    private static String norm(String s){return s==null?"":s.trim().toLowerCase(Locale.ROOT).replace('ё','е').replace('–','-').replace('‑','-');}
    List<City> search(String query){
        String q=norm(query);ArrayList<City> result=new ArrayList<>();
        for(City c:cities)if(q.isEmpty()||norm(c.ru).contains(q)||norm(c.kk).contains(q)||norm(c.regionRu).contains(q)||norm(c.regionKk).contains(q)||c.kato.startsWith(q))result.add(c);
        // Prefer exact Russian/Kazakh matches, then local focus on the empty initial list.
        result.sort(Comparator.comparingInt((City c)->!q.isEmpty()&&(norm(c.ru).equals(q)||norm(c.kk).equals(q))?0:q.isEmpty()&&c.kato.equals("631010000")?0:1)
            .thenComparing(c->norm(c.ru)).thenComparing(c->c.kato));
        return Collections.unmodifiableList(result);
    }
}
