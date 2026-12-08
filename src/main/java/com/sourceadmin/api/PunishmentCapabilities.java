package com.sourceadmin.api;

/**
 * Explicit capability declaration for the active punishment provider.
 * False means unsupported or not guaranteed; consumers must never infer support.
 */
public record PunishmentCapabilities(
        boolean uuidPunishments,
        boolean ipPunishments,
        boolean altDetection,
        boolean history,
        boolean revocationMetadata,
        boolean networkSynchronization,
        boolean providerOwnsEnforcement,
        /** SourceAdmin-issued mutes are mirrored to the SourceChat permission marker. */
        boolean sourceChatGlobalMuteBridge) {

    /** SourceAdmin's built-in SQLite provider: local UUID sanctions with full local revocation metadata. */
    public static PunishmentCapabilities nativeLocal() {
        return new PunishmentCapabilities(true, false, false, true, true,
                false, false, true);
    }

    /** LiteBans adapter currently exposes UUID operations and history, but not IP/alts or a guaranteed network contract. */
    public static PunishmentCapabilities liteBans() {
        return new PunishmentCapabilities(true, false, false, true, false,
                false, true, true);
    }
}
