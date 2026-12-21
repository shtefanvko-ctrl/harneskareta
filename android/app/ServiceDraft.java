package org.microcore.genesis.lab;

import org.json.JSONException;
import org.json.JSONObject;

/** Local preview only. Never passed to a network or order transport. */
final class ServiceDraft {
    final String id;
    final String title;

    private ServiceDraft(String id, String title) {
        this.id = id;
        this.title = title;
    }

    static ServiceDraft fromCard(CatalogSnapshot.Card card) {
        return card == null || !CatalogSnapshot.SERVICES.equals(card.section)
            ? null : valid(card.id, card.title);
    }

    static ServiceDraft read(String raw) {
        if (raw == null || raw.isEmpty() || raw.length() > 4096) return null;
        try {
            JSONObject object = new JSONObject(raw);
            if (object.getInt("version") != 1 || !"kareta.kz".equals(object.getString("source"))) return null;
            return valid(object.getString("id"), object.getString("title"));
        } catch (JSONException malformed) {
            return null;
        }
    }

    String encode() {
        try {
            return new JSONObject().put("version", 1).put("source", "kareta.kz")
                .put("id", id).put("title", title).toString();
        } catch (JSONException invalid) {
            throw new IllegalStateException(invalid);
        }
    }

    private static ServiceDraft valid(String id, String title) {
        if (id == null || id.trim().isEmpty() || id.length() > 96 || id.matches("(?s).*[\\p{Cc}\\p{Cf}].*")
            || title == null || title.trim().isEmpty() || title.codePointCount(0, title.length()) > 120
            || title.matches("(?s).*[\\p{Cc}\\p{Cf}].*")) return null;
        return new ServiceDraft(id, title);
    }
}
