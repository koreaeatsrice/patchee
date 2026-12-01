package com.jointspaceforce.patchee.features;

/**
 * The flight-gravity rule, plus the small holder the transformer writes into.
 *
 * <p>
 * Galacticraft replaces vanilla's {@code motionY -= 0.08} inside
 * {@code EntityLivingBase.moveEntityWithHeading} with
 * {@code motionY -= WorldUtil.getGravityForEntity(this)}. Outside a Galacticraft dimension
 * that helper returns the stock {@value #STOCK_GRAVITY}; inside one it returns
 * {@code STOCK_GRAVITY - provider.getGravity()}.
 *
 * <p>
 * Measured order inside one tick: the chestplate writes {@code motionY} from its armor tick,
 * {@code moveEntity} moves the player by that value, then the pull is subtracted and
 * {@code motionY} is scaled by {@code 0.98}. A tick in which the hover clamp fires therefore
 * displaces the player by the same amount in both worlds; what differs is the value stored at
 * the end of the tick, which is the value the next tick reads.
 *
 * <p>
 * With the pack's Hodgepodge hover fix (the no-key hover target in {@code useJetpack} is
 * {@code 0.0}) the Overworld holds {@code 0.0} at the end of every tick while the Moon
 * alternates {@code 0.0} / {@code -0.0176}. That alternation is the sink the owner reports.
 * With stock IC2 ({@code -0.025}) both worlds end at {@code -0.025}, and the difference shows
 * in the sneak ramp and in the release decay.
 *
 * <p>
 * The rule is one line: while the player is off the ground and flight is engaged, the planet
 * pull is replaced by the Overworld pull, so the stored value the next tick reads is the one
 * the suit was tuned against. On the ground the planet pull stays, so walking and jumping are
 * unchanged. Flight is engaged when hover mode is on in the chest slot or the player is in
 * creative flight.
 *
 * <p>
 * Creative flight is already immune: {@code EntityPlayer.moveEntityWithHeading} saves
 * {@code motionY}, calls super and restores {@code saved * 0.6}, so the {@code isFlying}
 * clause is defensive.
 *
 * <p>
 * The injected return skips the {@code IArmorGravity} armor loop of
 * {@code getGravityForEntity} while the replacement is in force.
 *
 * <p>
 * Replacing the pull with {@code 0.0} was rejected: the {@code -0.03} hover re-trigger never
 * opens, {@code motionY} then decays only by the {@code 0.98} factor, and the player rises
 * about five blocks and holds that altitude.
 *
 * <p>
 * Both decisions are pure — booleans in, booleans or a double out — so the contract is pinned
 * by unit tests with no game on the classpath.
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
     * True when the planet pull is replaced by the Overworld pull, from the three booleans the
     * entity carries. This is the whole decision; {@link FlightGravityHooks} only reads
     * {@code onGround}, the chest-slot hover flag and {@code capabilities.isFlying}. Pure.
     *
     * @param onGround    {@code player.onGround}
     * @param hoverActive hover mode is on in the chest slot
     * @param flying      {@code player.capabilities.isFlying}
     */
    public static boolean replacesFor(boolean onGround, boolean hoverActive, boolean flying) {
        return replaces(!onGround, hoverActive || flying);
    }

    /**
     * True when the planet pull is replaced by the Overworld pull: the player is off the ground
     * and flight is engaged. Pure.
     *
     * @param airborne      {@code !player.onGround}
     * @param flightEngaged hover mode is on in the chest slot, or the player is in creative
     *                      flight
     */
    public static boolean replaces(boolean airborne, boolean flightEngaged) {
        return airborne && flightEngaged;
    }

    /**
     * The pull to subtract. Returns the Overworld pull {@value #STOCK_GRAVITY} when the flight
     * replaces the planet pull, and the argument unchanged when it does not. Pure, so the
     * untouched path keeps the exact double the provider computed.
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
