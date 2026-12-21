package org.microcore.genesis.lab;

final class ServiceDraftTest {
    public static void main(String[] args) {
        ServiceDraft draft = ServiceDraft.fromCard(new CatalogSnapshot.Card(
            CatalogSnapshot.SERVICES, "service-12", "Диагностика", "Не переносить в черновик"));
        check(draft != null && draft.id.equals("service-12"));
        ServiceDraft restored = ServiceDraft.read(draft.encode());
        check(restored != null && restored.id.equals(draft.id) && restored.title.equals(draft.title));
        check(!draft.encode().contains("Не переносить"));
        check(restored.preferredTime == ServiceDraft.PartOfDay.NONE);
        check(!draft.encode().contains("preferred_time"));
        for (ServiceDraft.PartOfDay part : ServiceDraft.PartOfDay.values()) {
            ServiceDraft changed = draft.withPreferredTime(part);
            ServiceDraft loaded = ServiceDraft.read(changed.encode());
            check(loaded != null && loaded.preferredTime == part && loaded.id.equals(draft.id));
        }
        ServiceDraft morning = draft.withPreferredTime(ServiceDraft.PartOfDay.MORNING);
        check(draft.retainPreferenceFrom(morning).preferredTime == ServiceDraft.PartOfDay.MORNING);
        ServiceDraft other = ServiceDraft.fromCard(new CatalogSnapshot.Card(
            CatalogSnapshot.SERVICES, "service-13", "Другая услуга", ""));
        check(other.retainPreferenceFrom(morning).preferredTime == ServiceDraft.PartOfDay.NONE);
        check(ServiceDraft.read(morning.encode().replace("morning", "future-choice")).preferredTime
            == ServiceDraft.PartOfDay.NONE);
        check(ServiceDraft.read(morning.withPreferredTime(ServiceDraft.PartOfDay.NONE).encode()).preferredTime
            == ServiceDraft.PartOfDay.NONE);
        check(ServiceDraft.read(draft.encode().replace("kareta.kz", "other.kz")) == null);
        check(ServiceDraft.read(draft.encode().replace("\"version\":1", "\"version\":2")) == null);
        check(ServiceDraft.read("{") == null);
        check(ServiceDraft.fromCard(new CatalogSnapshot.Card(
            CatalogSnapshot.MASTERS, "same-id", "Мастер", "")) == null);
        check(ServiceDraft.fromCard(new CatalogSnapshot.Card(
            CatalogSnapshot.SERVICES, "invalid\nkey", "Услуга", "")) == null);
        System.out.println("ServiceDraftTest passed");
    }
    private static void check(boolean test) {
        if (!test) throw new AssertionError("ServiceDraft invariant");
    }
}
