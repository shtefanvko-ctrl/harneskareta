package org.microcore.genesis.lab;
import java.util.List;

/** The display state of discovery, separate from address-book and consent state. */
final class ContactDiscoveryProgress {
    enum Phase { UNCHECKED, UNAVAILABLE, FAILED, VERIFIED }
    final Phase phase;
    final long verifiedAt;
    final int matched, noMatch, unknown;
    private ContactDiscoveryProgress(Phase state,long time,int matched,int noMatch,int unknown){
        this.phase=state;this.verifiedAt=time;this.matched=matched;this.noMatch=noMatch;this.unknown=unknown;
    }
    static ContactDiscoveryProgress unchecked(){return new ContactDiscoveryProgress(Phase.UNCHECKED,0,0,0,0);}
    static ContactDiscoveryProgress unavailable(){return new ContactDiscoveryProgress(Phase.UNAVAILABLE,0,0,0,0);}
    static ContactDiscoveryProgress failed(){return new ContactDiscoveryProgress(Phase.FAILED,0,0,0,0);}
    /** Receipt time must come from an actual, authenticated and validated match response.
     * The response contract reports missing identifiers as UNKNOWN, not as NO_MATCH.
     */
    static ContactDiscoveryProgress verified(long receivedAt,List<ContactDiscoveryResult.Item> items,
            boolean authenticated,boolean confirmedAdapter,boolean currentConsent){
        if(receivedAt<=0||items==null||items.isEmpty()||!authenticated||!confirmedAdapter||!currentConsent)
            return failed();
        int matched=0,absent=0,unknown=0;
        for(ContactDiscoveryResult.Item item:items){
            if(item==null||item.state==null)return failed();
            switch(item.state){
                case MATCHED:matched++;break;
                case NO_MATCH:absent++;break;
                default:unknown++;
            }
        }
        if(matched+absent==0)return failed();
        return new ContactDiscoveryProgress(Phase.VERIFIED,receivedAt,matched,absent,unknown);
    }
    String caption(){
        switch(phase){
            case UNAVAILABLE:return "Сверка недоступна: вход и источник данных не подключены. Ничего не отправлено.";
            case FAILED:return "Не удалось подтвердить сверку. Совпадения неизвестны.";
            case VERIFIED:return (unknown>0?"Сверка частичная":"Сверка подтверждена")+" · совпадений: "+matched+" · нет совпадений: "+noMatch+" · неизвестно: "+unknown;
            default:return "Контакты ещё не сверялись с KARETA.KZ.";
        }
    }
}
