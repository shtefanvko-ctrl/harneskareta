package org.microcore.genesis.lab;

/** Only a visual role selection: no identity, grant, session or business state. */
final class RoleWorkspacePreview {
    static final int SELECT=-1, CLIENT=0, MASTER=1, SERVICE=2, SHOP=3, COUNT=4, TABS=5;
    static final String DISCLAIMER="Предпросмотр · полномочия не выданы";
    static final String[] ROLES={"Клиент","Мастер","Автосервис","Магазин"};
    static final String[] ROLE_ICONS={"owner_account_identity_vector","owner_service_master","owner_nav_workshop","owner_nav_shop_vector"};
    static final String[][] LABELS={
        {"Главная клиента","Мои заказы","Услуги","Сообщество","Профиль клиента"},
        {"Главная мастера","Биржа","Заказы мастера","Сообщения","Профиль мастера"},
        {"Главная автосервиса","Команда","Заказы СТО","График","Управление"},
        {"Главная магазина","Товары","Склад","Заказы магазина","Управление магазином"}};
    static final String[][] ICONS={
        {"owner_nav_home","owner_order_orders","owner_parts_tools","owner_communication_group","owner_account_identity_vector"},
        {"owner_nav_home","owner_service_booking","owner_order_orders","owner_nav_messages_vector","owner_account_identity_vector"},
        {"owner_nav_home","owner_communication_group","owner_order_orders","owner_service_hours","owner_account_settings"},
        {"owner_nav_home","owner_nav_goods","owner_nav_shop_vector","owner_order_orders","owner_account_settings"}};
    static final String[][] DETAILS={
        {"Автомобиль, дом и устройства","Запись, перенос и история","Подбор услуг и мастеров","Истории ремонтов и вопросы","Личные объекты и доступы"},
        {"Загрузка и ближайшие работы","Время, длительность и лимит","Этапы заказа, дополнительные работы","Диалог по подтверждённому заказу","Специализация, рейтинг и доступы"},
        {"Общий график сервиса","Мастера и привязка по QR","Единая история изменений заказа","Рабочие смены и загрузка","Полномочия и контроль качества"},
        {"Поступления и сборка","Каталог, артикулы, совместимость","Ячейки и 3D-маршрут сборки","Резерв и выдача заказа","Сотрудники и доступы"}};
    static int role(int n){return n>=0&&n<COUNT?n:SELECT;}
    static int tab(int n){return n>=0&&n<TABS?n:0;}
    static String title(int r,int t){return role(r)==SELECT?"Рабочие кабинеты":LABELS[r][tab(t)];}
    // Only screens with actual, explicitly marked local examples skip the explanatory hero.
    static boolean hasDemoContent(int r,int t){
        if(role(r)==SELECT||t<0||t>=TABS)return false;
        switch(r){
            case CLIENT:return true;
            case MASTER:return true;
            case SERVICE:return true;
            case SHOP:return true;
            default:return false;
        }
    }
    static boolean canMutate(int r,int t){return false;} // No verified authority exists in this preview.
    static int backRole(int r){return SELECT;}
    private RoleWorkspacePreview(){}
}
