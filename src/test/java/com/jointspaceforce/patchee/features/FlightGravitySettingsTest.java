package com.jointspaceforce.patchee.features;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * The two flight switches, read straight from {@code config/patchee.cfg} at class-load
 * time, before Forge's config exists.
 *
 * <p>
 * Galacticraft's {@code WorldUtil} and Thaumcraft's {@code EventHandlerEntity} load early,
 * so their transformers parse the file themselves. Both keys default to on, a missing file
 * or key keeps the default, and an unreadable boolean reads as off — the safe direction,
 * toward the stock mod.
 */
class FlightGravitySettingsTest {

    @Test
    void defaultsAreOnWhenThereIsNoText() {
        FlightGravitySettings settings = FlightGravitySettings.parse("");
        assertTrue(settings.masterEnabled());
        assertTrue(settings.gravityCancelEnabled());
        assertTrue(settings.bootsSuppressEnabled());
        assertFalse(settings.fromFile(), "parse() is not a file read");
    }

    @Test
    void nullConfigTextKeepsTheDefaults() {
        FlightGravitySettings settings = FlightGravitySettings.parse(null);
        assertTrue(settings.gravityCancelEnabled());
        assertTrue(settings.bootsSuppressEnabled());
    }

    @Test
    void readsTheKeysWithTheForgePrefix() {
        FlightGravitySettings settings = FlightGravitySettings.parse(
            "general {\n" + "    B:enableFlightGravityCancel=false\n"
                + "    B:enableBootsJumpBoostHoverSuppress=false\n"
                + "}\n");
        assertTrue(settings.masterEnabled());
        assertFalse(settings.gravityCancelEnabled());
        assertFalse(settings.bootsSuppressEnabled());
    }

    @Test
    void readsTheKeysWithoutTheForgePrefix() {
        FlightGravitySettings settings = FlightGravitySettings
            .parse("enableFlightGravityCancel=false\n" + "enableBootsJumpBoostHoverSuppress=false\n");
        assertFalse(settings.gravityCancelEnabled());
        assertFalse(settings.bootsSuppressEnabled());
    }

    @Test
    void theTwoSwitchesAreReadSeparately() {
        FlightGravitySettings gravityOff = FlightGravitySettings.parse("B:enableFlightGravityCancel=false\n");
        assertFalse(gravityOff.gravityCancelEnabled());
        assertTrue(gravityOff.bootsSuppressEnabled(), "turning one off must not turn the other off");

        FlightGravitySettings bootsOff = FlightGravitySettings.parse("B:enableBootsJumpBoostHoverSuppress=false\n");
        assertTrue(bootsOff.gravityCancelEnabled());
        assertFalse(bootsOff.bootsSuppressEnabled());
    }

    @Test
    void theMasterSwitchIsReadOnItsOwn() {
        FlightGravitySettings settings = FlightGravitySettings
            .parse("B:enabled=false\nB:enableFlightGravityCancel=true\nB:enableBootsJumpBoostHoverSuppress=true\n");
        assertFalse(settings.masterEnabled());
        assertTrue(settings.gravityCancelEnabled());
        assertTrue(settings.bootsSuppressEnabled());
    }

    @Test
    void anUnreadableBooleanIsOff() {
        FlightGravitySettings settings = FlightGravitySettings
            .parse("B:enableFlightGravityCancel=yes please\nB:enableBootsJumpBoostHoverSuppress=on\n");
        assertFalse(settings.gravityCancelEnabled());
        assertFalse(settings.bootsSuppressEnabled());
    }

    @Test
    void commentsAndUnknownKeysAreIgnored() {
        FlightGravitySettings settings = FlightGravitySettings.parse(
            "# B:enableFlightGravityCancel=false\n" + "B:enableBootsJumpBoostHoverSuppress=true # keep the boots\n"
                + "B:somethingElse=false\n");
        assertTrue(settings.gravityCancelEnabled(), "a commented-out key must not be read");
        assertTrue(settings.bootsSuppressEnabled());
        assertTrue(settings.masterEnabled());
    }

    @Test
    void aMissingFileFallsBackToTheDefaults(@TempDir Path dir) {
        FlightGravitySettings settings = FlightGravitySettings.read(
            dir.resolve("nope.cfg")
                .toFile());
        assertFalse(settings.fromFile());
        assertTrue(settings.masterEnabled());
        assertTrue(settings.gravityCancelEnabled());
        assertTrue(settings.bootsSuppressEnabled());
        assertEquals(
            dir.resolve("nope.cfg")
                .toFile()
                .getPath(),
            settings.path());
    }

    @Test
    void readsARealFile(@TempDir Path dir) throws IOException {
        File file = dir.resolve("patchee.cfg")
            .toFile();
        Files.write(
            file.toPath(),
            ("B:enableFlightGravityCancel=false\n" + "B:enableBootsJumpBoostHoverSuppress=true\n")
                .getBytes(StandardCharsets.UTF_8));
        FlightGravitySettings settings = FlightGravitySettings.read(file);
        assertTrue(settings.fromFile());
        assertFalse(settings.gravityCancelEnabled());
        assertTrue(settings.bootsSuppressEnabled());
        assertEquals(file.getPath(), settings.path());
    }

    @Test
    void theTwoKeysAreDistinctFromTheChestplateKeys() {
        assertEquals("enableFlightGravityCancel", FlightGravity.KEY);
        assertEquals("enableBootsJumpBoostHoverSuppress", BootsJumpBoost.KEY);

        assertNotEquals(FlightGravity.KEY, BootsJumpBoost.KEY);
        assertNotEquals(FlightGravity.KEY, ChestplateFlight.LIFT_KEY);
        assertNotEquals(FlightGravity.KEY, ChestplateFlight.HOLD_KEY);
        assertNotEquals(FlightGravity.KEY, ChestplateFlight.GUARD_KEY);
        assertNotEquals(BootsJumpBoost.KEY, ChestplateFlight.LIFT_KEY);
        assertNotEquals(BootsJumpBoost.KEY, ChestplateFlight.HOLD_KEY);
        assertNotEquals(BootsJumpBoost.KEY, ChestplateFlight.GUARD_KEY);
    }
}
