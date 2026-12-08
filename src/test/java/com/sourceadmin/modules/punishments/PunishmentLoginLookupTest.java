package com.sourceadmin.modules.punishments;

import com.sourceadmin.modules.punishments.Punishment.Type;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PunishmentLoginLookupTest {

    @Test
    void startsBanAndMuteQueriesBeforeWaitingForEitherResult() {
        StubBackend backend = new StubBackend();
        UUID uuid = UUID.randomUUID();

        CompletableFuture<PunishmentService.LoginPunishments> lookup =
                PunishmentService.findLoginPunishments(backend, uuid, 1_000L);

        assertEquals(2, backend.lookups);
        assertFalse(lookup.isDone());

        Punishment ban = punishment(uuid, Type.BAN);
        Punishment mute = punishment(uuid, Type.MUTE);
        backend.ban.complete(Optional.of(ban));

        assertFalse(lookup.isDone());
        backend.mute.complete(Optional.of(mute));

        PunishmentService.LoginPunishments result = lookup.join();
        assertEquals(Optional.of(ban), result.ban());
        assertEquals(Optional.of(mute), result.mute());
        assertTrue(lookup.isDone());
    }

    private static Punishment punishment(UUID uuid, Type type) {
        return new Punishment(1L, uuid, "Player", type, "test", null, "Console",
                1_000L, null, true, null, null, null);
    }

    private static final class StubBackend implements PunishmentBackend {
        private final CompletableFuture<Optional<Punishment>> ban = new CompletableFuture<>();
        private final CompletableFuture<Optional<Punishment>> mute = new CompletableFuture<>();
        private int lookups;

        @Override
        public CompletableFuture<Optional<Punishment>> createExclusive(Punishment punishment, long now) {
            return CompletableFuture.completedFuture(Optional.empty());
        }

        @Override
        public CompletableFuture<Punishment> record(Punishment punishment) {
            return CompletableFuture.completedFuture(punishment);
        }

        @Override
        public CompletableFuture<Optional<Punishment>> findEffective(UUID uuid, Type type, long now) {
            lookups++;
            return type == Type.BAN ? ban : mute;
        }

        @Override
        public CompletableFuture<Boolean> revoke(UUID uuid, Type type, String revokedBy, String reason, long now) {
            return CompletableFuture.completedFuture(false);
        }

        @Override
        public CompletableFuture<List<Punishment>> history(UUID uuid, int limit) {
            return CompletableFuture.completedFuture(List.of());
        }

        @Override
        public CompletableFuture<Integer> count(UUID uuid, Type type) {
            return CompletableFuture.completedFuture(0);
        }

        @Override
        public CompletableFuture<Integer> expireDue(long now) {
            return CompletableFuture.completedFuture(0);
        }

        @Override
        public com.sourceadmin.api.PunishmentCapabilities capabilities() {
            return com.sourceadmin.api.PunishmentCapabilities.nativeLocal();
        }

        @Override
        public String providerId() {
            return "test";
        }
    }
}
