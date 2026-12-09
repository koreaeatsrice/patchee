package com.jointspaceforce.patchee.features;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

/**
 * The master switch, read straight from {@code config/patchee.cfg}.
 *
 * <p>
 * BogoSorter's class is loaded before Forge's config system exists, so the
 * transformer cannot ask Forge whether Patchee is switched on: it parses the
 * file itself. Only the master {@code enabled} key is read; this hotfix adds no
 * key of its own, so there is nothing else to look for. The format understood
 * is the one Forge writes ({@code B:enabled=true} inside a {@code general { ... }}
 * block); comments, unknown keys and typos are ignored and the documented
 * default is used for a missing file, a missing key or an unreadable value.
 *
 * <p>
 * Pure text in, a plain value out: no Minecraft, no Forge, no file system in the
 * parsing path, so it is unit-testable.
 */
public final class BogoSorterTeamWalletSettings {

    /** The master switch Forge writes, e.g. {@code B:enabled=true}. */
    public static final String MASTER_KEY = "enabled";

    /** Used when the config file or the key is not there yet. */
    public static final boolean DEFAULT_ENABLED = true;

    private final boolean masterEnabled;
    private final boolean fromFile;
    private final String path;

    private BogoSorterTeamWalletSettings(boolean masterEnabled, boolean fromFile, String path) {
        this.masterEnabled = masterEnabled;
        this.fromFile = fromFile;
        this.path = path;
    }

    /** Read {@code config/patchee.cfg} relative to the game directory, or the defaults. */
    public static BogoSorterTeamWalletSettings read() {
        File file = new File(new File(System.getProperty("user.dir", "."), "config"), "patchee.cfg");
        return read(file);
    }

    /** Read the given config file, or the defaults when it is absent or unreadable. */
    static BogoSorterTeamWalletSettings read(File file) {
        String path = file == null ? "" : file.getPath();
        try {
            if (file == null || !file.isFile()) {
                return new BogoSorterTeamWalletSettings(DEFAULT_ENABLED, false, path);
            }
            BogoSorterTeamWalletSettings parsed = parse(
                new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8));
            return new BogoSorterTeamWalletSettings(parsed.masterEnabled, true, path);
        } catch (IOException | RuntimeException unreadable) {
            return new BogoSorterTeamWalletSettings(DEFAULT_ENABLED, false, path);
        }
    }

    /** Parse config text. Unknown keys and comments are ignored. */
    public static BogoSorterTeamWalletSettings parse(String configText) {
        boolean master = DEFAULT_ENABLED;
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
                if (MASTER_KEY.equals(key)) {
                    master = Boolean.parseBoolean(value);
                }
            }
        }
        return new BogoSorterTeamWalletSettings(master, false, "");
    }

    /** Forge writes the type in front of the key, e.g. {@code B:} or {@code I:}. */
    private static String stripTypePrefix(String key) {
        if (key.length() > 2 && key.charAt(1) == ':') {
            return key.substring(2)
                .trim();
        }
        return key;
    }

    /** Whether the master switch is on. */
    public boolean masterEnabled() {
        return masterEnabled;
    }

    /** True when the value came from the file rather than from the defaults. */
    public boolean fromFile() {
        return fromFile;
    }

    /** The path the value was read from, for the log line. */
    public String path() {
        return path;
    }
}
