package com.jointspaceforce.patchee.features;

/**
 * The flight-gravity rule, plus the small holder the transformer writes into.
 *
 * <p>
 * Galacticraft replaces vanilla's {@code motionY -= 0.08} inside
 * {@code EntityLivingBase.moveEntityWithHeading} with
 * {@code motionY -= WorldUtil.getGravityForEntity(this)}. Outside a Galacticraft
 * dimension that helper returns the stock {@value #STOCK_GRAVITY}; inside one it
 * returns {@code STOCK_GRAVITY - provider.getGravity()}. So a planet's pull is
 * subtracted from {@code motionY} after the armor tick has already written the
 * hover motion, and a hover that is meant to hold a height drifts down every
 * tick instead.
 *
 * <p>
 * The rule is one line: while the player is off the ground and flight is engaged,
 * the planet pull is replaced by the Overworld pull, so one tick of engaged flight
 * evolves exactly as it does at home — the same clamp, the same post-thrust decay,
 * the same {@code -0.03} hover re-trigger. On the ground the planet pull stays, so
 * walking and jumping are unchanged. Flight is engaged when hover mode is on in the
 * chest slot or the player is in creative flight.
 *
 * <p>
 * Replacing the pull with {@code 0.0} was rejected: it removes the pull instead of
 * restoring the one the suit was tuned against, so after a hover climb the stored
 * {@code motionY} decays only by vanilla's {@code 0.98} factor and the player floats
 * upward for about thirty ticks — a new drift the Overworld does not have.
 *
 * <p>
 * Both decisions are pure — booleans in, booleans or a double out — so the
 * contract is pinned by unit tests with no game on the classpath.
 */
public final class FlightGravity {

    /** Log id and config lookup key. */
    public static final String ID = "FlightGravityCancel";

    /** The switch Forge writes, e.g. {@code B:enableFlightGravityCancel=true}. */
    public static final String KEY = "enableFlightGravityCancel";

    /** Used when the config file or the key is not there yet. */
    public static final boolean DEFAULT_ENABLED = true;

    /** Vanilla's own per-tick pull, the value the non-Galacticraft path returns. */
    public static final double STOCK_GRAVITY = 0.08d;

    private static volatile boolean patched;

    private FlightGravity() {}

    /**
     * True when the planet pull is replaced by the Overworld pull: the player is off
     * the ground and flight is engaged. Pure.
     *
     * @param airborne      {@code !player.onGround}
     * @param flightEngaged hover mode is on in the chest slot, or the player is in
     *                      creative flight
     */
    public static boolean replaces(boolean airborne, boolean flightEngaged) {
        return airborne && flightEngaged;
    }

    /**
     * The pull to subtract. Returns the Overworld pull {@value #STOCK_GRAVITY} when the
     * flight replaces the planet pull, and the argument unchanged when it does not.
     * Pure, so the untouched path keeps the exact double the provider computed.
     */
    public static double gravityFor(double gravity, boolean replaces) {
        return replaces ? STOCK_GRAVITY : gravity;
    }

    /** The transformer publishes a real site rewrite here; the boot line reads it. */
    public static void markPatched() {
        patched = true;
    }

    /** True when the Galacticraft helper was really rewritten this boot. */
    public static boolean patched() {
        return patched;
    }

    /** Test seam: forget what this JVM has patched so far. */
    static void resetForTest() {
        patched = false;
    }
}
