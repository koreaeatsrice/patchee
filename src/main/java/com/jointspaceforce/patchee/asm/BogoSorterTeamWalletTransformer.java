package com.jointspaceforce.patchee.asm;

import net.minecraft.launchwrapper.IClassTransformer;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import com.jointspaceforce.patchee.features.BogoSorterTeamWalletPatch;
import com.jointspaceforce.patchee.features.BogoSorterTeamWalletSettings;

/**
 * Remaps BogoSorter's team-wallet field read as the class loads.
 *
 * <p>
 * On GT:NH 2.9.2, coin drop-off crashes with {@link NoSuchFieldError}:
 * BogoSorter 1.3.55-GTNH reads {@code VMConfig$TeamSettings.soloTeam}, but
 * Vending Machine 0.4.105 renamed that field to {@code allowSoloTeamWallet}.
 * The patch renames only that one {@code GETFIELD}, after checking the shipped
 * field declaration, so the class's stack map frames stay valid — see
 * {@link BogoSorterTeamWalletPatch} for the byte-level detail.
 *
 * <p>
 * The hotfix is self-disabling. When BogoSorter already reads the new name it
 * logs that upstream fixed it and hands the bytes back untouched. When the
 * shipped TeamSettings still declares the old field, or does not declare the
 * new one, it logs that the hotfix is not needed and hands the bytes back
 * untouched. Only the master switch is read, from {@code config/patchee.cfg},
 * because Forge's config does not exist while the class loads.
 *
 * <p>
 * A failure that reaches the transformer is reported and the class is left as
 * BogoSorter ships it. This runs inside the class loader, where throwing would
 * take the game down, so it never throws and never initializes a target class.
 */
public class BogoSorterTeamWalletTransformer implements IClassTransformer {

    private static final String TARGET_CLASS = BogoSorterTeamWalletPatch.TARGET_CLASS;

    private static final Logger LOG = LogManager.getLogger("patchee");

    private final BogoSorterTeamWalletSettings settingsOverride;

    private final ClassLoader resourceLoader;

    /** Reads the master switch from the game directory's config file on each class load. */
    public BogoSorterTeamWalletTransformer() {
        this(null, null);
    }

    /**
     * Builds a transformer over the given settings and class loader instead of the working directory and the mod's
     * own loader; the no-arg constructor is what Forge uses.
     */
    public BogoSorterTeamWalletTransformer(BogoSorterTeamWalletSettings settings, ClassLoader resourceLoader) {
        this.settingsOverride = settings;
        this.resourceLoader = resourceLoader;
    }

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        // Runs for every class the loader sees: the name check comes first.
        if (basicClass == null) {
            return null;
        }
        if (!TARGET_CLASS.equals(transformedName) && !TARGET_CLASS.equals(name)) {
            return basicClass;
        }
        try {
            return patch(basicClass);
        } catch (Throwable unexpected) {
            try {
                LOG.error(
                    "[BogoSorterTeamWallet] unexpected failure while patching " + TARGET_CLASS
                        + " - BogoSorter's vending-machine compat left exactly as it ships",
                    unexpected);
            } catch (Throwable ignored) {
                // logging must not be the reason a class fails to load
            }
            return basicClass;
        }
    }

    private byte[] patch(byte[] original) {
        BogoSorterTeamWalletSettings settings = settingsOverride != null ? settingsOverride
            : BogoSorterTeamWalletSettings.read();
        String source = settings.fromFile() ? settings.path()
            : "the built-in defaults (" + settings.path() + " not read)";
        if (!settings.masterEnabled()) {
            LOG.info(
                "[BogoSorterTeamWallet] the master switch is off in {} - BogoSorter's vending-machine compat left "
                    + "exactly as it ships",
                source);
            return original;
        }
        ClassLoader loader = resourceLoader != null ? resourceLoader : getClass().getClassLoader();
        BogoSorterTeamWalletPatch.Result result = BogoSorterTeamWalletPatch.apply(original, loader);
        switch (result.state()) {
            case PATCHED:
                LOG.info(
                    "[BogoSorterTeamWallet] patched {} - renamed {} to {} so coin drop-off does not crash (master "
                        + "switch from {})",
                    TARGET_CLASS,
                    BogoSorterTeamWalletPatch.OLD_FIELD,
                    BogoSorterTeamWalletPatch.NEW_FIELD,
                    source);
                return result.bytes();
            case ALREADY_FIXED:
                LOG.info(
                    "[BogoSorterTeamWallet] {} - upstream already fixed this; the hotfix is inactive",
                    result.detail());
                return original;
            case NOT_NEEDED:
                LOG.info("[BogoSorterTeamWallet] the hotfix is not needed: {} - nothing changed", result.detail());
                return original;
            default:
                LOG.warn(
                    "[BogoSorterTeamWallet] {} does not have the shape this patch knows ({}) - BogoSorter's "
                        + "vending-machine compat left exactly as it ships",
                    TARGET_CLASS,
                    result.detail());
                return original;
        }
    }
}
