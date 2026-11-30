package com.jointspaceforce.patchee.features;

import java.util.function.Supplier;

/**
 * TEST ONLY — not shipped code.
 *
 * <p>
 * {@link GtppFishTrapSettings#injectForTest(GtppFishTrapSettings)} is
 * package-private, so a test outside {@code features} cannot pin the class-load
 * switches. This bridge does it for them: the production code stays untouched,
 * and a test runs exactly as it would on a server whose config says the switch
 * is on, instead of depending on whatever {@code config/patchee.cfg} happens to
 * sit in the working directory.
 */
public final class GtppFishTrapTestSwitches {

    private GtppFishTrapTestSwitches() {}

    /** Returns the hook to the state a fresh boot has, as the transformer tests do. */
    public static void resetHook() {
        FishTrapShiftClick.resetForTest();
    }

    /** Runs {@code body} with the GT++ fish-trap patch switched on, then clears the switches. */
    public static <T> T enabled(Supplier<T> body) {
        GtppFishTrapSettings.injectForTest(GtppFishTrapSettings.parse("B:enabled=true\nB:enableGtppFishTrap=true"));
        try {
            return body.get();
        } finally {
            GtppFishTrapSettings.clearInjectedForTest();
        }
    }
}
