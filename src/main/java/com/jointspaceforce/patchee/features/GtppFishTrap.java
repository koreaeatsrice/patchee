package com.jointspaceforce.patchee.features;

/**
 * The GT++ fish-trap switches: the small static holder the class-load hook and
 * the transformer read.
 *
 * <p>
 * GT++'s {@code gtPlusPlus.core.container.ContainerFishTrap} is loaded by the
 * class loader at whatever moment the game first needs it, and the class-load
 * patch runs at that moment, before Forge's config system is guaranteed to
 * exist. So the patch reads its switches from this holder rather than from
 * Forge. The holder is written twice, exactly like {@link FinalCastleBreak}:
 * seeded from {@code config/patchee.cfg} while the container class loads, then
 * replaced by the authoritative {@code Toggles} snapshot when Patchee's own
 * pipeline runs {@link GtppFishTrapFeature} at postInit.
 *
 * <p>
 * The key names live here and are reused by {@link com.jointspaceforce.patchee.Config},
 * so the early reader and the normal config can never drift apart. No Minecraft
 * types, so this holder is unit-testable.
 */
public final class GtppFishTrap {

    /** Log id and lookup key, e.g. {@code [GtppFishTrap]} in the boot banner. */
    public static final String ID = "GtppFishTrap";

    /** The feature switch Forge writes, e.g. {@code B:enableGtppFishTrap=true}. */
    public static final String ENABLE_KEY = "enableGtppFishTrap";

    /** Used when the config file or the key is not there yet. */
    public static final boolean DEFAULT_ENABLED = true;

    /** The GT++ container whose broken shift-click is rewritten. */
    public static final String TARGET_CLASS = "gtPlusPlus.core.container.ContainerFishTrap";

    private static volatile boolean master = true;
    private static volatile boolean enabled = DEFAULT_ENABLED;

    private GtppFishTrap() {}

    /**
     * Seed the holder from {@code config/patchee.cfg} while the container class
     * loads; Patchee's own pipeline publishes the authoritative values a moment
     * later through {@link #configure(boolean, boolean)}.
     */
    public static void seed(boolean masterEnabled, boolean featureEnabled) {
        apply(masterEnabled, featureEnabled);
    }

    /**
     * Publish the authoritative config values. Called by the feature's report
     * step with the {@code Toggles} snapshot, so a feature (and a master switch)
     * that is off in the file is off here too.
     */
    public static void configure(boolean masterEnabled, boolean featureEnabled) {
        apply(masterEnabled, featureEnabled);
    }

    private static void apply(boolean masterEnabled, boolean featureEnabled) {
        master = masterEnabled;
        enabled = featureEnabled;
    }

    /**
     * Whether the fish-trap fix may act right now: both the master switch and
     * the feature switch are on. A switched-off feature leaves GT++'s fish trap
     * exactly as it ships.
     */
    public static boolean active() {
        return master && enabled;
    }
}
