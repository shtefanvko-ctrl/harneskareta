package org.microcore.genesis.lab;

import org.json.JSONException;
import org.json.JSONObject;

/** Local preview only. Never passed to a network or order transport. */
final class ServiceDraft {
    static final String SOURCE = "kareta.kz";
    final String id;
    final String title;
    final PartOfDay preferredTime;

    enum PartOfDay {
        NONE("", "Без предпочтения"), MORNING("morning", "Утро"),
        DAY("day", "День"), EVENING("evening", "Вечер");

        final String code;
        final String label;

        PartOfDay(String code, String label) {
            this.code = code;
            this.label = label;
        }

        static PartOfDay fromStored(Object value) {
            for (PartOfDay choice : values()) {
                if (choice.code.equals(value)) return choice;
            }
            return NONE;
        }
    }

    private ServiceDraft(String id, String title, PartOfDay preferredTime) {
        this.id = id;
        this.title = title;
        this.preferredTime = preferredTime;
    }

    ServiceDraft withPreferredTime(PartOfDay choice) {
        return new ServiceDraft(id, title, java.util.Objects.requireNonNull(choice));
    }

    boolean replaces(ServiceDraft previous) {
        return previous != null && !id.equals(previous.id);
    }

    ServiceDraft retainPreferenceFrom(ServiceDraft previous) {
        return previous != null && id.equals(previous.id) ? withPreferredTime(previous.preferredTime) : this;
    }

    static ServiceDraft fromCard(CatalogSnapshot.Card card) {
        return card == null || !CatalogSnapshot.SERVICES.equals(card.section)
            ? null : valid(card.id, card.title);
    }

    // The draft can only point to a saved service from its original source.
    static CatalogSnapshot.Card linkedCard(String source, String id, CatalogSnapshot snapshot) {
        return SOURCE.equals(source) && snapshot != null ? snapshot.find(CatalogSnapshot.SERVICES, id) : null;
    }

    static ServiceDraft read(String raw) {
        if (raw == null || raw.isEmpty() || raw.length() > 4096) return null;
        try {
            JSONObject object = new JSONObject(raw);
            if (object.getInt("version") != 1 || !SOURCE.equals(object.getString("source"))) return null;
            ServiceDraft draft = valid(object.getString("id"), object.getString("title"));
            return draft == null ? null : draft.withPreferredTime(PartOfDay.fromStored(object.opt("preferred_time")));
        } catch (JSONException malformed) {
            return null;
        }
    }

    String encode() {
        try {
            JSONObject json = new JSONObject().put("version", 1).put("source", SOURCE)
                .put("id", id).put("title", title);
            if (preferredTime != PartOfDay.NONE) json.put("preferred_time", preferredTime.code);
            return json.toString();
        } catch (JSONException invalid) {
            throw new IllegalStateException(invalid);
        }
    }

    private static ServiceDraft valid(String id, String title) {
        if (id == null || id.trim().isEmpty() || id.length() > 96 || id.matches("(?s).*[\\p{Cc}\\p{Cf}].*")
            || title == null || title.trim().isEmpty() || title.codePointCount(0, title.length()) > 120
            || title.matches("(?s).*[\\p{Cc}\\p{Cf}].*")) return null;
        return new ServiceDraft(id, title, PartOfDay.NONE);
    }
}
