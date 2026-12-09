package com.jointspaceforce.patchee.features;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * The early config reader: BogoSorter's class loads before Forge's config
 * exists, so the transformer parses {@code config/patchee.cfg} itself. These
 * tests pin the one key it reads and the defaults it falls back to, with no game
 * involved.
 */
class BogoSorterTeamWalletSettingsTest {

    @Test
    void aMissingFileMeansEnabled() {
        BogoSorterTeamWalletSettings settings = BogoSorterTeamWalletSettings
            .read(new File("does-not-exist/patchee.cfg"));
        assertTrue(settings.masterEnabled());
        assertFalse(settings.fromFile());
    }

    @Test
    void aNullFileMeansEnabled() {
        BogoSorterTeamWalletSettings settings = BogoSorterTeamWalletSettings.read(null);
        assertTrue(settings.masterEnabled());
        assertFalse(settings.fromFile());
    }

    @Test
    void nullTextMeansEnabled() {
        BogoSorterTeamWalletSettings settings = BogoSorterTeamWalletSettings.parse(null);
        assertTrue(settings.masterEnabled());
        assertEquals(BogoSorterTeamWalletSettings.DEFAULT_ENABLED, settings.masterEnabled());
    }

    @Test
    void readsTheMasterSwitchBeingOff() {
        BogoSorterTeamWalletSettings settings = BogoSorterTeamWalletSettings
            .parse("general {\n    B:enabled=false\n}\n");
        assertFalse(settings.masterEnabled());
    }

    @Test
    void readsTheMasterSwitchBeingOn() {
        BogoSorterTeamWalletSettings settings = BogoSorterTeamWalletSettings
            .parse("general {\n    B:enabled=true\n}\n");
        assertTrue(settings.masterEnabled());
    }

    @Test
    void readsTheKeyWithoutForgeTypePrefix() {
        BogoSorterTeamWalletSettings settings = BogoSorterTeamWalletSettings.parse("enabled=false\n");
        assertFalse(settings.masterEnabled());
    }

    @Test
    void ignoresCommentsBlankLinesUnknownKeysAndTypos() {
        String config = "# comment about enabled=false\n" + "\n"
            + "general {\n"
            + "    B:enableDollyFix=true\n"
            + "    B:enabled=true # trailing comment\n"
            + "    B:enableBogoSorterTeamWallet=false\n"
            + "    B:enableBogoSorterTeamWalletTypo=false\n"
            + "    enabeld=false\n"
            + "}\n";
        BogoSorterTeamWalletSettings settings = BogoSorterTeamWalletSettings.parse(config);
        assertTrue(settings.masterEnabled());
    }

    @Test
    void lastReadableMasterKeyWins() {
        BogoSorterTeamWalletSettings settings = BogoSorterTeamWalletSettings.parse("B:enabled=false\nB:enabled=true\n");
        assertTrue(settings.masterEnabled());
    }

    @Test
    void readsAFileFromDisk(@TempDir Path directory) throws Exception {
        File file = directory.resolve("patchee.cfg")
            .toFile();
        Files.write(file.toPath(), "general {\n    B:enabled=false\n}\n".getBytes(StandardCharsets.UTF_8));

        BogoSorterTeamWalletSettings settings = BogoSorterTeamWalletSettings.read(file);

        assertFalse(settings.masterEnabled());
        assertTrue(settings.fromFile());
        assertEquals(file.getPath(), settings.path());
    }

    @Test
    void theDefaultIsOn() {
        assertTrue(BogoSorterTeamWalletSettings.DEFAULT_ENABLED);
        assertEquals("enabled", BogoSorterTeamWalletSettings.MASTER_KEY);
    }
}
