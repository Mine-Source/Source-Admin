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
        /** Legacy compatibility flag. Current SourceAdmin adapters do not bridge mute state into SourceChat. */
        boolean sourceChatGlobalMuteBridge) {

    /** @deprecated Legacy v1 capability factory; SourceAdmin no longer ships a native sanction provider. */
    @Deprecated
    public static PunishmentCapabilities nativeLocal() {
        return new PunishmentCapabilities(true, false, false, true, true,
                false, false, false);
    }

    /** LiteBans adapter currently exposes UUID operations and history, but not IP/alts or a guaranteed network contract. */
    public static PunishmentCapabilities liteBans() {
        return new PunishmentCapabilities(true, false, false, true, false,
                false, true, false);
    }
}
