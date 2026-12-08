package com.sourceadmin.modules.punishments;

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
        boolean providerOwnsEnforcement) {

    /** LiteBans adapter currently exposes UUID operations and history, but not IP/alts or a guaranteed network contract. */
    public static PunishmentCapabilities liteBans() {
        return new PunishmentCapabilities(true, false, false, true, false,
                false, true);
    }
}
