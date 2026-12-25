package org.microcore.genesis.lab;
import java.util.*;
final class CatalogReceiptTest {
    static String hex(char c){char[] a=new char[64];Arrays.fill(a,c);return new String(a);}
    static String fixture(long g,String owner,String digest){
        StringBuilder b=new StringBuilder(g+"|"+owner+"|"+digest);
        for(String id:new TreeSet<>(CatalogDatasetSpec.ALL.keySet()))
            b.append('\n').append(id).append("|1|").append(CatalogDatasetSpec.ALL.get(id).min).append('|').append(hex('b'));
        return b.toString();
    }
    static void check(boolean b){if(!b)throw new AssertionError();}
    public static void main(String[] args){
        String a=hex('a'),b=hex('b'),c=hex('c');String s=fixture(2,a,b);
        CatalogReceipt r=CatalogReceipt.parseNative(s);
        check(r!=null&&r.entries.size()==28);
        check(r.entries.values().stream().filter(e->e.spec.database).count()==19);
        check(CatalogDatasetSpec.priority().size()==28&&CatalogDatasetSpec.family("off-attribution").size()==5);
        check(CatalogReceipt.parseNative(s+"\n")==null);
        check(CatalogReceipt.parseNative(s.replace("archive-extras|1|100","../secret|1|100"))==null);
        check(CatalogReceipt.parseNative(s.replace("archive-extras|1|100","archive-extras|1|99"))==null);
        check(CatalogReceipt.parseNative(s.replace("archive-extras|1|100","archive-extras|2|100"))==null);
        check(!CatalogReceipt.parseNative(fixture(1,a,c)).canFollow(r));
        check(!CatalogReceipt.parseNative(fixture(2,a,c)).canFollow(r));
        check(!CatalogReceipt.parseNative(fixture(3,c,c)).canFollow(r));
        check(CatalogReceipt.parseNative(fixture(3,a,c)).canFollow(r));
        check(CatalogReceipt.verify(new byte[]{1},new byte[64],a,null)==null); // missing native is fail closed
        System.out.println("Catalog receipt fixture: exact 28, family, limits, owner/rollback/equivocation, absent JNI fail-closed PASS");
    }
}
