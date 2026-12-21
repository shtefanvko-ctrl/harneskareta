package org.microcore.genesis.lab;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

final class CatalogSnapshot {
    static final int MAX_CARDS = 32;
    static final long FRESH_MS = 30 * 60 * 1000L;
    static final String SERVICES = "services";
    static final String MASTERS = "masters";
    static final String STATIONS = "stations";
    final long fetched;
    final List<Card> cards;

    CatalogSnapshot(long fetched, List<Card> cards) {
        this.fetched = fetched;
        this.cards = Collections.unmodifiableList(new ArrayList<>(cards));
    }

    static final class Card {
        final String section, id, title, detail;
        Card(String section, String id, String title, String detail) {
            this.section = section;
            this.id = id;
            this.title = title;
            this.detail = detail;
        }
    }

    boolean freshAt(long now) {
        return fetched > 0 && now >= fetched && now - fetched < FRESH_MS;
    }

    Card find(String section, String id) {
        if (id == null || id.isEmpty() || id.length() > 96) return null;
        for (Card card : cards) {
            if (card.section.equals(section) && card.id.equals(id)) return card;
        }
        return null;
    }

    List<Card> filtered(String section, String text) {
        List<Card> result = new ArrayList<>();
        for (Card card : cards) {
            if ((section == null || section.equals(card.section)) && matches(card, text)) result.add(card);
        }
        return result;
    }

    static String query(String raw) {
        if (raw == null) return "";
        String words = raw.replaceAll("[\\p{Cc}\\p{Cf}]", " ").trim();
        return words.substring(0, words.offsetByCodePoints(0, Math.min(120, words.codePointCount(0, words.length()))));
    }

    static boolean matches(Card card, String query) {
        String needle = query(query).toLowerCase(java.util.Locale.ROOT).replace('ё', 'е');
        if (needle.isEmpty()) return true;
        String haystack = (card.title + " " + card.detail).toLowerCase(java.util.Locale.ROOT).replace('ё', 'е');
        for (String word : needle.split("\\s+")) if (!haystack.contains(word)) return false;
        return true;
    }

    // Project the public response into display fields. Never persist raw JSON or contact/address fields.
    static CatalogSnapshot fromPublic(String services, String providers, long fetched) throws JSONException {
        ArrayList<Card> cards = new ArrayList<>();
        JSONObject serviceData = data(services);
        JSONObject providerData = data(providers);
        add(cards, SERVICES, serviceData.getJSONArray(SERVICES));
        add(cards, MASTERS, providerData.getJSONArray(MASTERS));
        add(cards, STATIONS, providerData.getJSONArray(STATIONS));
        return new CatalogSnapshot(fetched, cards);
    }

    private static JSONObject data(String raw) throws JSONException {
        org.json.JSONTokener tokener = new org.json.JSONTokener(raw);
        Object top = tokener.nextValue();
        if (!(top instanceof JSONObject) || tokener.nextClean() != 0) {
            throw new JSONException("Invalid catalog response");
        }
        JSONObject object = (JSONObject) top;
        if (!Boolean.TRUE.equals(object.opt("ok"))) throw new JSONException("Public catalog rejected");
        return object.getJSONObject("data");
    }

    private static void add(List<Card> cards, String section, JSONArray values) throws JSONException {
        int added = 0;
        Set<String> seen = new HashSet<>();
        for (int i = 0; i < values.length() && added < MAX_CARDS; i++) {
            JSONObject value = values.getJSONObject(i);
            if (SERVICES.equals(section) && !Boolean.TRUE.equals(value.opt("active"))) continue;
            Object key = value.opt("id");
            String id = key instanceof String || key instanceof Number ? String.valueOf(key) : "";
            String title = display(value, "name", 120);
            if (id.isEmpty() || id.length() > 96 || title.isEmpty() || !seen.add(id)) continue;
            String detail = SERVICES.equals(section) ? display(value, "shortDesc", 160)
                : join(display(value, "spec", 100), display(value, "city", 80));
            cards.add(new Card(section, id, title, detail));
            added++;
        }
    }

    private static String display(JSONObject object, String key, int limit) {
        Object value = object.opt(key);
        if (!(value instanceof String)) return "";
        String text = ((String) value).replaceAll("[\\p{Cc}\\p{Cf}]", " ").trim();
        return text.substring(0, text.offsetByCodePoints(0, Math.min(limit, text.codePointCount(0, text.length()))));
    }

    private static String join(String a, String b) {
        return a.isEmpty() ? b : b.isEmpty() ? a : a + " · " + b;
    }
}
