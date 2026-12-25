package org.microcore.genesis.lab;

/** Stable local catalog routes. No availability or active-provider claims. */
final class CatalogDirectory {
    static final String[] BASIC={ArchiveCatalog.SERVICES,ArchiveCatalog.PRODUCTS,ArchiveCatalog.OEM,ArchiveCatalog.STORES,ArchiveCatalog.WORKSHOPS,ArchiveCatalog.VEHICLES};
    static final String[] TITLES={"Услуги","Товары и запчасти","Оригинальные номера OE","Магазины Усть-Каменогорска","Мастерские и СТО","Марки и модели","Все модели транспорта","Казахстан: магазины и услуги","Цены и тарифы","Товары Казахстана и мира","Ремонты и профессии","Номера деталей NHTSA","Характеристики автомобилей","Технические бюллетени","Исторические автомобили EPA","Мировые штрихкоды OFF","Коды неисправностей OBD-II"};
    static final String[] DETAILS={"Архив услуг Кареты · поиск работ и цен","Архив товаров · поиск артикулов","Проверенные справочные OE-связи","Публичные магазины Усть-Каменогорска","Публичные точки услуг, не зарегистрированные мастера","Справочник марок и моделей","Полный исходный реестр NHTSA vPIC","Геоточки, территории, классификаторы","Статистика БНС, Open Prices и архив","Мировые товарные коды и местный справочник","Опыт ремонтов и профессиональные справочники","Номера производителя из отзывных кампаний","Испытания EPA, двигатель, привод, КПП","Индекс документов NHTSA по автомобилю","США 1978–2001 · оригинальные оценки расхода","Точный поиск по проверенному индексу OFF","Коды DTC и параметры PID · справочник OBDex"};
    static final String[] ICONS={"tools","shop","search","shop","tools","car","car","route","orders","shop","chip","search","car","orders","car","search","tools"};
    static final int COUNT=TITLES.length;
    static final String[] GROUPS={"Услуги и исполнители","Покупки и цены","Автомобили и запчасти","Опыт ремонта и профессии"};
    static final int[][] ROUTES={{0,4,3,7},{1,9,8,15},{5,2,6,11,12,13,14,16},{10}};
    static boolean valid(int route){return route>=0&&route<COUNT;}
    static String basic(int route){return route>=0&&route<BASIC.length?BASIC[route]:null;}
}
