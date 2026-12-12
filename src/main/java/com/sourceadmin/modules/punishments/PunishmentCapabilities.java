package com.sourceadmin.modules.punishments;

/** False means unsupported or not guaranteed; consumers must never infer support. */
public record PunishmentCapabilities(boolean uuidPunishments, boolean ipPunishments, boolean altDetection,
        boolean history, boolean revocationMetadata, boolean networkSynchronization, boolean providerOwnsEnforcement) {
    public static PunishmentCapabilities liteBans() {
        return new PunishmentCapabilities(true, false, false, true, false, false, true);
    }
    public static PunishmentCapabilities advancedBan() {
        return new PunishmentCapabilities(true, false, false, true, false, false, true);
    }
    public static PunishmentCapabilities libertyBans() {
        return new PunishmentCapabilities(true, false, false, true, false, false, true);
    }
}
