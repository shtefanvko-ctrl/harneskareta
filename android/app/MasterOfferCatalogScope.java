package org.microcore.genesis.lab;

import java.util.*;
import org.json.JSONException;

/** Local demo offer identity. Does not grant a role, create a provider or expose an offer. */
final class MasterOfferCatalogScope {
    private final String key;
    private final ArchiveCatalog catalog;

    private MasterOfferCatalogScope(String key, ArchiveCatalog catalog) {
        this.key = key;
        this.catalog = catalog;
    }

    /** Only a Read returned by the verified catalog reader may enter this boundary. */
    static MasterOfferCatalogScope fromVerifiedRead(CatalogSeedReader.Read read) throws JSONException {
        if (read == null || !validKey(read.key) || read.raw == null)
            throw new JSONException("Missing verified catalog identity");
        CatalogCompanionSpec.seed(read.raw);
        return new MasterOfferCatalogScope(read.key, ArchiveCatalog.parse(read.raw, null));
    }

    static boolean validKey(String key) {
        if (key == null || key.length() > 160) return false;
        if (key.equals("archive:" + CatalogSeedReader.ARCHIVE_SHA)) return true;
        String[] parts = key.split(":", -1);
        if (parts.length != 4 || !parts[0].equals("signed")
                || !CatalogDatasetSpec.digest(parts[1]) || !CatalogDatasetSpec.digest(parts[3])
                || !parts[2].matches("[1-9][0-9]{0,18}")) return false;
        try { return Long.parseLong(parts[2]) > 0; }
        catch (NumberFormatException invalid) { return false; }
    }

    String identity() { return key; }

    /** Source mismatch must require explicit reselection, not silent ID rebinding. */
    ArchiveCatalog.Item exact(String savedKey, String categoryId, String itemId) {
        if (!key.equals(savedKey) || categoryId == null || itemId == null) return null;
        ArchiveCatalog.Item item = catalog.find(ArchiveCatalog.SERVICES, itemId);
        if (item == null || !categoryId.equals(item.categoryId)
                || ServiceDomain.verified(item.categoryId, item.categoryTitle) != ServiceDomain.AUTOMOBILE)
            return null;
        return item;
    }

    List<ArchiveCatalog.Item> items(String categoryId, String query) {
        if (categoryId == null || categoryId.isEmpty()) return Collections.emptyList();
        ArrayList<ArchiveCatalog.Item> out=new ArrayList<>();
        for (ArchiveCatalog.Item item:catalog.filtered(ArchiveCatalog.SERVICES,query,categoryId))
            if (ServiceDomain.verified(item.categoryId,item.categoryTitle)==ServiceDomain.AUTOMOBILE) out.add(item);
        return Collections.unmodifiableList(out);
    }

    List<ArchiveCatalog.Category> categories(Set<String> permitted) {
        if (permitted == null || permitted.isEmpty()) return Collections.emptyList();
        ArrayList<ArchiveCatalog.Category> out = new ArrayList<>();
        for (ArchiveCatalog.Category c : catalog.categories(ArchiveCatalog.SERVICES))
            if (permitted.contains(c.id) && ServiceDomain.verified(c.id, c.title) == ServiceDomain.AUTOMOBILE)
                out.add(c);
        out.sort(Comparator.comparingInt(c -> ServiceTileDesign.rank(c.id)));
        return Collections.unmodifiableList(out);
    }
}
