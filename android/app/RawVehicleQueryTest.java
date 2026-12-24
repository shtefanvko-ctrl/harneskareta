package org.microcore.genesis.lab;
final class RawVehicleQueryTest {
    public static void main(String[] args){
        String q=RawVehicleQuery.args("A_%\\B")[0];
        if(!q.equals("%A\\_\\%\\\\B%"))throw new AssertionError(q);
        if(RawVehicleQuery.page(20,41)!=1||RawVehicleQuery.page(-1,0)!=0||RawVehicleQuery.page(10000,32693)!=817)throw new AssertionError("bounds");
        System.out.println("RawVehicleQueryTest passed");
    }
}
