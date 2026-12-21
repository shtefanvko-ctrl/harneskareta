package org.microcore.genesis.lab;

import java.nio.file.Files;
import java.nio.file.Paths;
import java.nio.charset.StandardCharsets;
import org.json.JSONException;

public final class CatalogSnapshotTest {
    static void check(boolean condition) {
        if (!condition) throw new AssertionError();
    }
    public static void main(String[] args) throws Exception {
        String services = "{\"ok\":true,\"data\":{\"services\":["
            + "{\"id\":\"a\",\"name\":\"Диагностика\",\"active\":true,\"shortDesc\":\"Описание\",\"basePrice\":2000},"
            + "{\"id\":\"a\",\"name\":\"Повтор\",\"active\":true},"
            + "{\"id\":\"b\",\"name\":\"Архив\",\"active\":false}]}}";
        String providers = "{\"ok\":true,\"data\":{\"masters\":[{\"id\":1,\"name\":\"Мастер\","
            + "\"spec\":\"Электрик\",\"city\":\"Тестоград\",\"phone\":\"NOT-PUBLIC\",\"address\":\"DO-NOT-CACHE\"}],"
            + "\"stations\":[{\"id\":1,\"name\":\"Мастерская\"}]}}";
        CatalogSnapshot snapshot = CatalogSnapshot.fromPublic(services, providers, 1234);
        check(snapshot.fetched == 1234 && snapshot.cards.size() == 3);
        check(snapshot.cards.get(0).title.equals("Диагностика"));
        check(snapshot.cards.get(0).detail.equals("Описание"));
        check(snapshot.cards.get(1).detail.equals("Электрик · Тестоград"));
        check(snapshot.cards.get(2).section.equals(CatalogSnapshot.STATIONS));
        check(CatalogSnapshot.matches(snapshot.cards.get(1), "ТЕСТОГРАД электрик"));
        check(!CatalogSnapshot.matches(snapshot.cards.get(1), "Тестоград сантехник"));
        check(CatalogSnapshot.matches(snapshot.cards.get(2), ""));
        check(CatalogSnapshot.query(null).isEmpty());
        check(snapshot.filtered(null, "мастер").size() == 2);
        check(snapshot.filtered(CatalogSnapshot.MASTERS, "мастер").size() == 1);
        check(snapshot.filtered(CatalogSnapshot.SERVICES, "мастер").isEmpty());
        check(snapshot.filtered(CatalogSnapshot.MASTERS, "").size() == 1);
        check(snapshot.filtered(null, "  ТЕСТОГРАД\nэлектрик ").size() == 1);
        check(snapshot.filtered(null, "DO-NOT-CACHE").isEmpty());
        check(snapshot.filtered(null, "").size() == 3);
        check(snapshot.find(CatalogSnapshot.MASTERS, "1").title.equals("Мастер"));
        check(snapshot.find(CatalogSnapshot.STATIONS, "1").title.equals("Мастерская"));
        check(snapshot.find(CatalogSnapshot.SERVICES, "1") == null);
        check(snapshot.find(CatalogSnapshot.MASTERS, null) == null);
        check(snapshot.find("other", "1") == null);
        check(snapshot.freshAt(1234));
        check(!snapshot.freshAt(1233));
        check(!snapshot.freshAt(1234 + CatalogSnapshot.FRESH_MS));
        check(snapshot.freshAt(1234 + CatalogSnapshot.FRESH_MS - 1));
        try {
            CatalogSnapshot.fromPublic(services, "{\"ok\":false,\"data\":{}}", 0);
            throw new AssertionError("Unsuccessful response accepted");
        } catch (JSONException expected) { }
        try {
            CatalogSnapshot.fromPublic(services + " trailing", providers, 0);
            throw new AssertionError("Trailing content accepted");
        } catch (JSONException expected) { }
        StringBuilder many = new StringBuilder("{\"ok\":true,\"data\":{\"services\":[");
        for (int i = 0; i < 70; i++) {
            if (i > 0) many.append(',');
            many.append("{\"id\":").append(i).append(",\"name\":\"Проверка\",\"active\":true}");
        }
        many.append("]}}");
        check(CatalogSnapshot.fromPublic(many.toString(), providers, 0).cards.size() == CatalogSnapshot.MAX_CARDS + 2);
        if (args.length == 2) {
            CatalogSnapshot live = CatalogSnapshot.fromPublic(
                new String(Files.readAllBytes(Paths.get(args[0])), StandardCharsets.UTF_8),
                new String(Files.readAllBytes(Paths.get(args[1])), StandardCharsets.UTF_8), 0);
            check(live.cards.stream().anyMatch(c -> c.section.equals(CatalogSnapshot.MASTERS)));
            check(live.cards.stream().anyMatch(c -> c.section.equals(CatalogSnapshot.SERVICES)));
            System.out.println("Public API projection: " + live.cards.size() + " cards");
        }
        System.out.println("CatalogSnapshotTest passed");
    }
}
