package org.microcore.genesis.lab;
final class MainTabModelTest {
    public static void main(String[] args){
        String[] names={"Главная","Мастера","Услуги","Сообщество","Мой аккаунт"};
        if(MainTabModel.COUNT!=names.length)throw new AssertionError("tab count");
        for(int i=0;i<names.length;i++){
            if(!MainTabModel.valid(i)||!MainTabModel.name(i).equals(names[i])||MainTabModel.restore(i)!=i)
                throw new AssertionError("tab order or restore");
            if(MainTabModel.backToHome(i)!=(i!=0))throw new AssertionError("back");
        }
        if(MainTabModel.valid(-1)||MainTabModel.valid(5)||MainTabModel.restore(5)!=MainTabModel.HOME)
            throw new AssertionError("invalid tab");
        if(MainTabModel.swipe(0,-100,5,true)!=1||MainTabModel.swipe(4,-100,0,true)!=4||MainTabModel.swipe(2,100,0,true)!=1||MainTabModel.swipe(2,100,80,true)!=2||MainTabModel.swipe(2,-100,0,false)!=2)throw new AssertionError("horizontal navigation");
        System.out.println("MainTabModelTest passed");
    }
}
