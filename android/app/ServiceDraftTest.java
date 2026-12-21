package org.microcore.genesis.lab;

final class ServiceDraftTest {
    public static void main(String[] args) {
        ServiceDraft draft = ServiceDraft.fromCard(new CatalogSnapshot.Card(
            CatalogSnapshot.SERVICES, "service-12", "Диагностика", "Не переносить в черновик"));
        check(draft != null && draft.id.equals("service-12"));
        ServiceDraft restored = ServiceDraft.read(draft.encode());
        check(restored != null && restored.id.equals(draft.id) && restored.title.equals(draft.title));
        check(!draft.encode().contains("Не переносить"));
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
