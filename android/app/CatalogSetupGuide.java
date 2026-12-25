package org.microcore.genesis.lab;
/** Local guidance only; neither this model nor opening the app authorizes traffic. */
final class CatalogSetupGuide {
 enum Pin{NONE,INVALID,CONFIRMED}
 enum Action{NONE,PAIR_QR,OPEN_ROUTE}
 static final class State{
  final Action action;final String status,button;
  State(Action a,String s,String b){action=a;status=s;button=b;}
 }
 static State resolve(int sdk,boolean checking,boolean busy,Pin pin,boolean seedVerified){
  if(sdk<31)return new State(Action.NONE,"Загрузка с Linux в пилоте доступна с Android 12. Сохранённые справочники остаются доступны.","Недоступно на этой версии Android");
  if(checking||busy)return new State(Action.NONE,"Проверяю локальное состояние. Сеть для загрузки не открывается автоматически.","Проверка…");
  if(pin==Pin.INVALID)return new State(Action.PAIR_QR,"Доверенный узел не подтверждён. Повторите сопряжение по свежему QR Linux.","Сопряжение по QR");
  if(pin==Pin.NONE)return new State(Action.PAIR_QR,"Чтобы получать справочники, сначала подключите свой Linux-узел. Никакие базы ещё не загружаются.","Подключить Linux по QR");
  if(seedVerified)return new State(Action.OPEN_ROUTE,"Начальный справочник подписан и проверен. Полный состав смотрите в хранилище. Для обновления подтвердите маршрут и объём.","Проверить обновление");
  return new State(Action.OPEN_ROUTE,"Сопряжение подтверждено. Загрузку начнём только после подтверждения маршрута, списка и объёма.","Настроить загрузку");
 }
}
