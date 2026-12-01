package com.jointspaceforce.patchee.features;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

/**
 * The two flight-related switches, read straight from {@code config/patchee.cfg}.
 *
 * <p>
 * Galacticraft's {@code WorldUtil} and Thaumcraft's {@code EventHandlerEntity} load
 * before Forge's config system exists, so the transformers cannot ask Forge for the
 * switches: they parse the file themselves. The format understood is the one Forge
 * writes ({@code B:key=true} inside a {@code general { ... }} block); comments and
 * unknown keys are ignored. A missing file or a missing key uses the documented
 * default; an unreadable boolean reads as {@code false}, the same thing Forge's own
 * boolean read does and the safe direction (toward stock mod behaviour).
 *
 * <p>
 * The key names live in {@link FlightGravity} and {@link BootsJumpBoost} and are
 * reused by {@link com.jointspaceforce.patchee.Config}, so the early reader and the
 * normal config cannot drift apart.
 *
 * <p>
 * Pure text in, plain values out: no Minecraft, no Forge, no file system in the
 * parsing path, so it is unit-testable.
 */
public final class FlightGravitySettings {

    /** The values a unit test pins {@link #current()} to; normally {@code null}. */
    private static volatile FlightGravitySettings injected;

    private final boolean masterEnabled;
    private final boolean gravityCancelEnabled;
    private final boolean bootsSuppressEnabled;
    private final boolean fromFile;
    private final String path;

    private FlightGravitySettings(boolean masterEnabled, boolean gravityCancelEnabled, boolean bootsSuppressEnabled,
        boolean fromFile, String path) {
        this.masterEnabled = masterEnabled;
        this.gravityCancelEnabled = gravityCancelEnabled;
        this.bootsSuppressEnabled = bootsSuppressEnabled;
        this.fromFile = fromFile;
        this.path = path;
    }

    /** Read {@code config/patchee.cfg} relative to the game directory, or the defaults. */
    public static FlightGravitySettings read() {
        return read(new File(new File(System.getProperty("user.dir", "."), "config"), "patchee.cfg"));
    }

    /**
     * The settings the class-load patches use: the real file in the game, or the
     * value a test injected through {@link #injectForTest(FlightGravitySettings)}.
     */
    public static FlightGravitySettings current() {
        FlightGravitySettings fixed = injected;
        return fixed != null ? fixed : read();
    }

    /** Test seam: make {@link #current()} return {@code settings} until cleared. */
    static void injectForTest(FlightGravitySettings settings) {
        injected = settings;
    }

    /** Test seam: go back to reading the real file. */
    static void clearInjectedForTest() {
        injected = null;
    }

    /** Package-private: read one file. {@link #read()} supplies the game's path. */
    static FlightGravitySettings read(File file) {
        String path = file.getPath();
        try {
            if (!file.isFile()) {
                return new FlightGravitySettings(
                    true,
                    FlightGravity.DEFAULT_ENABLED,
                    BootsJumpBoost.DEFAULT_ENABLED,
                    false,
                    path);
            }
            FlightGravitySettings parsed = parse(new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8));
            return new FlightGravitySettings(
                parsed.masterEnabled,
                parsed.gravityCancelEnabled,
                parsed.bootsSuppressEnabled,
                true,
                path);
        } catch (IOException | RuntimeException unreadable) {
            return new FlightGravitySettings(
                true,
                FlightGravity.DEFAULT_ENABLED,
                BootsJumpBoost.DEFAULT_ENABLED,
                false,
                path);
        }
    }

    /** Parse config text. Unknown keys and comments are ignored. */
    public static FlightGravitySettings parse(String configText) {
        boolean master = true;
        boolean gravity = FlightGravity.DEFAULT_ENABLED;
        boolean boots = BootsJumpBoost.DEFAULT_ENABLED;
        if (configText != null) {
            for (String raw : configText.split("\r?\n")) {
                int comment = raw.indexOf('#');
                String line = (comment < 0 ? raw : raw.substring(0, comment)).trim();
                int equals = line.indexOf('=');
                if (equals < 0) {
                    continue;
                }
                String key = stripTypePrefix(
                    line.substring(0, equals)
                        .trim());
                String value = line.substring(equals + 1)
                    .trim();
                if ("enabled".equals(key)) {
                    master = Boolean.parseBoolean(value);
                } else if (FlightGravity.KEY.equals(key)) {
                    gravity = Boolean.parseBoolean(value);
                } else if (BootsJumpBoost.KEY.equals(key)) {
                    boots = Boolean.parseBoolean(value);
                }
            }
        }
        return new FlightGravitySettings(master, gravity, boots, false, "");
    }

    /** Forge writes the type in front of the key, e.g. {@code B:} or {@code I:}. */
    private static String stripTypePrefix(String key) {
        if (key.length() > 2 && key.charAt(1) == ':') {
            return key.substring(2)
                .trim();
        }
        return key;
    }

    public boolean masterEnabled() {
        return masterEnabled;
    }

    /** Whether Galacticraft's planet pull may be dropped during engaged flight. */
    public boolean gravityCancelEnabled() {
        return gravityCancelEnabled;
    }

    /** Whether Thaumcraft's jump impulse may be dropped while hover mode is on. */
    public boolean bootsSuppressEnabled() {
        return bootsSuppressEnabled;
    }

    /** True when the values came from the file rather than from the defaults. */
    public boolean fromFile() {
        return fromFile;
    }

    /** The path the values were read from, for the log line. */
    public String path() {
        return path;
    }
}
