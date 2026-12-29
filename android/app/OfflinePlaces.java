package org.microcore.genesis.lab;
import java.io.*;
import java.security.MessageDigest;
import java.util.*;
import org.json.*;
/** Exact public map snapshot, not a registry of active providers. */
final class OfflinePlaces {
    static final String SHA="30fd5c4b0c2a3a775e0b339421943a72d85e43a8f18643c91a70bde3e21ce3ce";
    static final class Place {
        final String id,name,kind,category,address;final double lat,lon;
        Place(JSONObject p)throws JSONException,IOException{
            id=p.getString("osm_key");name=p.getString("name");kind=p.getString("kind");category=p.getString("category");address=p.getString("address");lat=p.getDouble("lat");lon=p.getDouble("lon");
            if(!id.matches("(node|way|relation)/[1-9][0-9]{0,18}")||name.trim().isEmpty()||name.length()>96||address.length()>128||category.length()>64||(!kind.equals("store")&&!kind.equals("service"))||!OfflineRoadGraph.inBounds(lat,lon))throw new IOException("invalid public place");
        }
    }
    static List<Place> read(InputStream in)throws Exception{
        ByteArrayOutputStream b=new ByteArrayOutputStream();byte[] chunk=new byte[8192];int n;
        while((n=in.read(chunk))!=-1){if(n<=0||b.size()+n>65536)throw new IOException("places size");b.write(chunk,0,n);}
        byte[] raw=b.toByteArray();StringBuilder digest=new StringBuilder();for(byte x:MessageDigest.getInstance("SHA-256").digest(raw))digest.append(String.format(Locale.ROOT,"%02x",x&255));
        if(!SHA.equals(digest.toString()))throw new IOException("places hash");
        JSONArray array=new JSONArray(new String(raw,java.nio.charset.StandardCharsets.UTF_8));if(array.length()!=235)throw new IOException("places count");
        List<Place> places=new ArrayList<>();Set<String> ids=new HashSet<>();int shops=0,addresses=0;
        for(int i=0;i<array.length();i++){Place p=new Place(array.getJSONObject(i));if(!ids.add(p.id))throw new IOException("places duplicate");if(p.kind.equals("store"))shops++;if(!p.address.isEmpty())addresses++;places.add(p);}
        if(shops!=159||addresses!=58)throw new IOException("places scope");
        return Collections.unmodifiableList(places);
    }
    static boolean matches(Place p,String kind,String query){
        String q=query.toLowerCase(Locale.ROOT).trim();
        return ("all".equals(kind)||p.kind.equals(kind))&&(p.name+" "+p.address).toLowerCase(Locale.ROOT).contains(q);
    }
}
