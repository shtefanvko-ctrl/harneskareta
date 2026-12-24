package org.microcore.genesis.lab;
final class MainTabModelTest {
    public static void main(String[] args){
        String[] names={"Главная","Мастера","Маршрут","Сообщества","Контакты"};
        if(MainTabModel.COUNT!=names.length)throw new AssertionError("tab count");
        for(int i=0;i<names.length;i++){
            if(!MainTabModel.valid(i)||!MainTabModel.name(i).equals(names[i])||MainTabModel.restore(i)!=i)
                throw new AssertionError("tab order or restore");
            if(MainTabModel.backToHome(i)!=(i!=0))throw new AssertionError("back");
        }
        if(MainTabModel.valid(-1)||MainTabModel.valid(5)||MainTabModel.restore(5)!=MainTabModel.HOME)
            throw new AssertionError("invalid tab");
        System.out.println("MainTabModelTest passed");
    }
}
