package org.microcore.genesis.lab;
final class SectionBackPolicyTest {
    public static void main(String[] args){
        if(SectionBackPolicy.choose(true,1,false)!=SectionBackPolicy.REPLACE_ONE)throw new AssertionError("single action");
        if(SectionBackPolicy.choose(false,1,true)!=SectionBackPolicy.TOP_ONLY)throw new AssertionError("IME fallback");
        if(SectionBackPolicy.choose(true,2,true)!=SectionBackPolicy.TOP_ONLY)throw new AssertionError("ambiguous");
        if(SectionBackPolicy.choose(true,0,true)!=SectionBackPolicy.FALLBACK)throw new AssertionError("known overlay");
        if(SectionBackPolicy.choose(true,0,false)!=SectionBackPolicy.NONE||SectionBackPolicy.choose(false,0,true)!=SectionBackPolicy.NONE)throw new AssertionError("no extra root or keyboard action");
        try{SectionBackPolicy.choose(true,-1,true);throw new AssertionError("negative accepted");}catch(IllegalArgumentException expected){}
        System.out.println("SectionBackPolicyTest passed");
    }
}
