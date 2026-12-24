package org.microcore.genesis.lab;
final class CityBoundaryTest {
    public static void main(String[] args)throws Exception{
        String p="{\"name\":\"Test city\",\"box\":[49,82,50,83],\"outer\":[[[49,82],[49,83],[50,83],[50,82],[49,82]]],\"inner\":[]}";
        CityBoundary b=new CityBoundary("{\"cities\":["+p+"],\"regions\":[]}");
        if(!"Test city".equals(b.locate(49.5,82.5,1000).city))throw new AssertionError("inside");
        if(!b.locate(49.0001,82.5,1000).city.isEmpty())throw new AssertionError("accuracy overlaps boundary");
        if(!b.locate(48,82.5,100).city.isEmpty()||!b.locate(49.5,82.5,50000).city.isEmpty())throw new AssertionError("outside/poor accuracy");
        if(args.length>0){
            CityBoundary actual=new CityBoundary(new String(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get(args[0])),java.nio.charset.StandardCharsets.UTF_8));
            CityBoundary.Result result=actual.locate(49.97143,82.60586,500);
            if(!"Усть-Каменогорск".equals(result.city)||!"Восточно-Казахстанская область".equals(result.region))throw new AssertionError("source boundary: "+result.city+" / "+result.region);
        }
        System.out.println("CityBoundaryTest passed");
    }
}
