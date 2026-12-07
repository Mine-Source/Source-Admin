package com.sourceadmin.integrations.discord;

import org.junit.jupiter.api.Test;
import org.yaml.snakeyaml.Yaml;

import java.net.URI;
import java.io.InputStream;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DiscordWebhookServiceTest {

    @Test
    void webhookIsDisabledByDefaultAndStaffChatMirroringIsOptIn() throws Exception {
        try (InputStream input = getClass().getClassLoader().getResourceAsStream("discord.yml")) {
            Map<?, ?> config = (Map<?, ?>) new Yaml().load(input);
            assertEquals(Boolean.FALSE, config.get("enabled"));
            Map<?, ?> events = (Map<?, ?>) config.get("events");
            assertEquals(Boolean.FALSE, events.get("staff-chat"));
            assertEquals(Boolean.FALSE, events.get("suggestions"));
        }
    }

    @Test
    void acceptsOnlyHttpsDiscordWebhookEndpoints() {
        assertTrue(DiscordWebhookService.validateWebhookUrl(
                "https://discord.com/api/webhooks/123456789/abcdefghijklmnopqrstuvwxyz").isPresent());
        assertFalse(DiscordWebhookService.validateWebhookUrl(
                "https://discordapp.com/api/webhooks/123456789/abcdefghijklmnopqrstuvwxyz").isPresent());

        assertFalse(DiscordWebhookService.validateWebhookUrl(
                "http://discord.com/api/webhooks/123456789/abcdefghijklmnopqrstuvwxyz").isPresent());
        assertFalse(DiscordWebhookService.validateWebhookUrl(
                "https://discord.com.evil.example/api/webhooks/123456789/abcdefghijklmnopqrstuvwxyz").isPresent());
        assertFalse(DiscordWebhookService.validateWebhookUrl(
                "https://user:password@discord.com/api/webhooks/123456789/abcdefghijklmnopqrstuvwxyz").isPresent());
        assertFalse(DiscordWebhookService.validateWebhookUrl(
                "https://discord.com:8443/api/webhooks/123456789/abcdefghijklmnopqrstuvwxyz").isPresent());
        assertFalse(DiscordWebhookService.validateWebhookUrl(
                "https://discord.com/api/webhooks/123456789/abcdefghijklmnopqrstuvwxyz?wait=true").isPresent());
        assertFalse(DiscordWebhookService.validateWebhookUrl(
                "https://discord.com/api/webhooks/123456789/abcdefghijklmnopqrstuvwxyz#fragment").isPresent());
        assertTrue(DiscordWebhookService.validateWebhookUrl(
                "https://discord.com:443/api/webhooks/123456789/abcdefghijklmnopqrstuvwxyz").isPresent());
        assertFalse(DiscordWebhookService.validateWebhookUrl(
                "https://discord.com/api/other/123456789/token").isPresent());
        assertFalse(DiscordWebhookService.validateWebhookUrl(null).isPresent());
    }

    @Test
    void payloadEscapesJsonAndDisablesDiscordMentions() {
        String payload = DiscordWebhookService.buildPayload("SourceAdmin", "Line \"one\"\\two\n@everyone @here");
        assertTrue(payload.contains("\"content\":"));
        assertTrue(payload.contains("\"allowed_mentions\":{\"parse\":[]}"));
        assertTrue(payload.contains("@\u200beveryone"));
        assertTrue(payload.contains("@\u200bhere"));
        assertTrue(payload.contains("\\\\two\\n"));
    }

    @Test
    void contentIsBoundedAndJsonEscapingPreservesUnicode() {
        assertEquals(1900, DiscordWebhookService.sanitizeContent("x".repeat(5000)).length());
        assertEquals("\\\"á\\\\b\\n\\t", DiscordWebhookService.escapeJson("\"á\\b\n\t"));
        URI uri = DiscordWebhookService.validateWebhookUrl(
                "https://discord.com/api/webhooks/123456789/abcdefghijklmnopqrstuvwxyz").orElseThrow();
        assertEquals("discord.com", uri.getHost());
    }
}
