package com.jointspaceforce.patchee.features;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.mojang.authlib.GameProfile;

/**
 * Pins the parts of {@link ServerUtilitiesRankBackend} that can be checked
 * without ServerUtilities or a running game: the chat-name cache clear and the
 * {@code override_chat} gate. The fakes have the same public shape as the real
 * ServerUtilities classes, so the reflection calls under test are the same ones
 * the live server makes.
 */
class ServerUtilitiesRankBackendTest {

    static final class FakeRanks {

        public FakeUniverse universe;
    }

    static final class FakeUniverse {

        public FakeForgePlayer player;
        public int cleared;

        public FakeForgePlayer getPlayer(GameProfile profile) {
            return player;
        }

        public void clearCache() {
            cleared++;
        }
    }

    static final class FakeForgePlayer {

        public int cleared;

        public void clearCache() {
            cleared++;
        }
    }

    static final class FakeRanksConfig {

        public boolean override_chat;
    }

    private static GameProfile profile() {
        return new GameProfile(UUID.randomUUID(), "Steve");
    }

    private static String backendSource() throws IOException {
        return new String(
            Files.readAllBytes(
                Paths.get("src/main/java/com/jointspaceforce/patchee/features/ServerUtilitiesRankBackend.java")),
            StandardCharsets.UTF_8);
    }

    @Test
    void clearChatNameCacheClearsTheAffectedPlayerOnly() {
        FakeRanks ranks = new FakeRanks();
        ranks.universe = new FakeUniverse();
        ranks.universe.player = new FakeForgePlayer();

        assertTrue(ServerUtilitiesRankBackend.clearChatNameCache(ranks, profile()));
        assertEquals(1, ranks.universe.player.cleared);
        assertEquals(0, ranks.universe.cleared);
    }

    @Test
    void clearChatNameCacheFallsBackToUniverseWhenNoPerPlayer() {
        FakeRanks ranks = new FakeRanks();
        ranks.universe = new FakeUniverse();

        assertTrue(ServerUtilitiesRankBackend.clearChatNameCache(ranks, profile()));
        assertEquals(1, ranks.universe.cleared);
    }

    @Test
    void clearChatNameCacheIsSoftWhenTheShapeIsMissing() {
        assertFalse(ServerUtilitiesRankBackend.clearChatNameCache(new Object(), profile()));
        assertFalse(ServerUtilitiesRankBackend.clearChatNameCache(null, profile()));
    }

    @Test
    void overrideChatFalseMakesTheFeatureUnavailable() {
        FakeRanksConfig off = new FakeRanksConfig();
        off.override_chat = false;
        FakeRanksConfig on = new FakeRanksConfig();
        on.override_chat = true;

        assertFalse(ServerUtilitiesRankBackend.overrideChatEnabled(off));
        assertTrue(ServerUtilitiesRankBackend.overrideChatEnabled(on));
        assertFalse(ServerUtilitiesRankBackend.isUsable(true, false));
        assertFalse(ServerUtilitiesRankBackend.isUsable(false, true));
        assertTrue(ServerUtilitiesRankBackend.isUsable(true, true));
    }

    @Test
    void missingOverrideConfigFailsOpen() {
        assertTrue(ServerUtilitiesRankBackend.overrideChatEnabled(null));
        assertTrue(ServerUtilitiesRankBackend.overrideChatEnabled(new Object()));
    }

    @Test
    void applyClearsTheChatCacheAfterSave() throws IOException {
        String source = backendSource();
        assertTrue(
            source.contains("clearChatNameCache(ranks, player.getGameProfile())"),
            "apply() must clear the player's cached chat name after saving");
        assertTrue(source.contains("apply(playerName, \"\");"), "reset() must delegate to apply(\"\")");
    }

    @Test
    void earnedRanksReadsOnlyTheLocalPermission() throws IOException {
        String source = backendSource();
        assertTrue(
            source.contains("a.getLocalPermission.invoke(parent, FORMAT_NODE)"),
            "earnedRanks() must read each rank's own local chat format");
        assertFalse(source.contains("a.getPermission.invoke("), "earnedRanks() must not read inherited permissions");
    }
}
