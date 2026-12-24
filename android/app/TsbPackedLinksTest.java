package org.microcore.genesis.lab;
import java.util.*;
final class TsbPackedLinksTest{
    private static void reject(byte[] b,int n,int k){try{TsbPackedLinks.decode(b,n,k);throw new AssertionError("invalid stream accepted");}catch(IllegalArgumentException good){}}
    public static void main(String[] args)throws Exception{
        byte[] b={1,2,0,3,(byte)0x81,1,4};List<TsbPackedLinks.Entry> e=TsbPackedLinks.decode(b,3,2);
        if(e.size()!=2||e.get(0).bulletin!=130||e.get(1).bulletin!=1||!e.get(1).components.equals(Arrays.asList(2,3)))throw new AssertionError("decode order");
        reject(new byte[]{1},1,1);reject(new byte[]{0,1},1,1);reject(new byte[]{1,0},1,1);reject(new byte[]{1,3,0,2},2,1);reject(b,4,2);
        if(args.length>0){
            List<TsbPackedLinks.Entry> actual=TsbPackedLinks.decode(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get(args[0])),512,359);
            if(actual.size()!=359||actual.stream().mapToInt(x->x.components.size()).sum()!=512)throw new AssertionError("actual source decode");
        }
        System.out.println("TsbPackedLinksTest passed");
    }
}
