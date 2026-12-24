package org.microcore.genesis.lab;

/** Versioned, granular permission for future authenticated matching. Never contains contacts. */
final class ContactDiscoveryConsent {
    static final int VERSION = 1;
    static final int PHONE = 1;
    static final int EMAIL = 2;
    static final int NAME = 4;
    static final int ALL = PHONE | EMAIL | NAME;

    static int current(int version, int mask) {
        if (version != VERSION || (mask & ~ALL) != 0 || (mask & (PHONE | EMAIL)) == 0) return 0;
        return mask;
    }

    static boolean maySend(int version, int mask, boolean contactsPermission,
                           boolean authenticated, boolean verifiedMatchingAdapter) {
        return current(version,mask) != 0 && contactsPermission && authenticated && verifiedMatchingAdapter;
    }

    private ContactDiscoveryConsent() {}
}
