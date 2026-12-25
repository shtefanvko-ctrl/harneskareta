package org.microcore.genesis.lab;
import java.nio.file.*;import java.util.*;
final class CatalogMapProjectionGuardActualTest{
 public static void main(String[] a)throws Exception{
  byte[] map=Files.readAllBytes(Paths.get(a[0]));if(!CatalogMapProjectionGuard.known(map))throw new AssertionError("known map");
  CatalogCompanionSpec.png(map);
  byte[] changed=map.clone();changed[100]^=1;
  if(CatalogMapProjectionGuard.known(changed)||CatalogMapProjectionGuard.known(Arrays.copyOf(map,map.length-1))||CatalogMapProjectionGuard.known(null))throw new AssertionError("unknown projection");
  String geo=new String(Files.readAllBytes(Paths.get(a[1])),java.nio.charset.StandardCharsets.UTF_8);
  CatalogCompanionSpec.places(geo);ArchiveCatalog catalog=ArchiveCatalog.parse(null,geo);
  int within=0;for(ArchiveCatalog.Item x:catalog.items)if(x.located()&&CityProjection.normalized(x.lat,x.lon)!=null)within++;
  if(within==0)throw new AssertionError("no known area points");
  System.out.println("PASS original PNG integrity/projection, same-size change/truncation refused; archive "+catalog.items.size()+" exact points, "+within+" in map bounds");
 }
}
