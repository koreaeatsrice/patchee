package com.jointspaceforce.patchee.features;

/**
 * The flight-gravity rule, plus the small holder the transformer writes into.
 *
 * <p>
 * Galacticraft replaces vanilla's {@code motionY -= 0.08} inside
 * {@code EntityLivingBase.moveEntityWithHeading} with
 * {@code motionY -= WorldUtil.getGravityForEntity(this)}. Outside a Galacticraft dimension
 * that helper returns the stock {@value #STOCK_GRAVITY}; inside one it returns
 * {@code 0.08 - provider.getGravity()}. The Moon provider's gravity is {@code 0.062} and the
 * orbit provider's is {@code 0.075}, so the pull subtracted there is {@code 0.018} on the Moon
 * and {@code 0.005} in orbit, against {@value #STOCK_GRAVITY} in the Overworld.
 *
 * <p>
 * Measured order inside one tick: the chestplate writes {@code motionY} from its armor tick,
 * {@code moveEntity} moves the player by the written value, then the pull is subtracted and
 * {@code motionY} is scaled by {@code 0.98}. A tick in which the hover clamp fires therefore
 * moves the player the same distance in both worlds; what differs is the value stored at the
 * end of the tick, which is the value the next tick reads.
 *
 * <p>
 * With the pack's Hodgepodge hover fix (the no-key hover target in {@code useJetpack} is
 * {@code 0.0}) the Overworld moves {@code 0.0} every tick and stores {@code -0.0784}, the
 * {@code (0 - 0.08) * 0.98} of that tick. The Moon alternates: the moved value is {@code 0.0}
 * on one tick and {@code -0.0176} on the next, an average sink of {@code 0.0088} per tick,
 * and the stored value on the odd ticks is {@code -0.0176} = {@code (0 - 0.018) * 0.98}. After
 * the patch the Moon moves {@code 0.0} every tick and stores {@code -0.0784}, the same as the
 * Overworld. The sneak ramp out of an idle hover to the {@code -0.2875} sink reaches the
 * target in 5 ticks in the Overworld, about 20 ticks on the Moon, and 5 after the patch.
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
 * opens, {@code motionY} then decays only by the {@code 0.98} factor from the {@code 0.2875}
 * climb, so the player coasts {@code 0.2875 / (1 - 0.98)} = about 14.4 blocks and holds that
 * altitude.
 *
 * <p>
 * <b>Jupiter.</b> GalaxySpace's
 * {@code galaxyspace.SolarSystem.planets.jupiter.dimension.WorldProviderJupiter.getGravity()}
 * is {@code fconst_0 / freturn} — it declares {@code 0.0f}. In
 * {@code WorldUtil.getGravityForEntity} the three provider branches sit behind
 * {@code getGravity()}, {@code fconst_0}, {@code fcmpl}, {@code ifle} at offsets
 * 184-192: a provider whose gravity is not above zero skips the percentage
 * branches at 195-212 and 213-231 and falls through to offsets 232-243, which
 * return {@code 0.08 - gravity}. With {@code gravity = 0.0f} that is the full
 * {@value #STOCK_GRAVITY}, so on Jupiter the planet pull equals the Overworld
 * pull. The transformer still installs there and the replacement is
 * value-identical, which is exactly why the hold target below has to be the pull
 * and nothing smaller. {@link #effectivePullFor(float)} is the reading of that
 * guard, and it is the only gravity path in play: GalaxySpace ships no coremod,
 * mixin or tick handler that writes the player's {@code motionY}; Hodgepodge's
 * {@code MixinEntityLivingBase_GravityFix} bails for {@code EntityPlayer};
 * {@code GCPlayerBaseSP.afterMoveEntityWithHeading} is SmartMoving-gated and
 * SmartMoving is absent; and {@code FreefallHandler} applies only inside an
 * {@code IZeroGDimension}.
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

    /**
     * The value shift + space writes to hold altitude: the pull itself,
     * {@value #STOCK_GRAVITY}.
     *
     * <p>
     * One tick runs in this order: the suit's armour tick writes {@code motionY},
     * {@code moveEntityWithHeading} moves the player by the written value, then
     * subtracts the pull and multiplies {@code motionY} by {@code 0.98}. A hold
     * that wrote {@code 0.0} therefore nets {@code 0.0 - 0.08 = -0.08} before the
     * drag — the player sinks, and how far depends on the suit's own per-tick
     * thrust because the clamp can only reduce a larger motion. Writing the pull
     * instead makes the tick net {@code 0.08 - 0.08 = 0.0}, which holds altitude
     * in every dimension, Jupiter included, since a provider declaring
     * {@code 0.0f} is still served the full {@value #STOCK_GRAVITY}.
     */
    public static final double HOLD_TARGET = STOCK_GRAVITY;

    private static volatile boolean patched;

    private static volatile boolean refused;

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

    /**
     * The pull Galacticraft subtracts for a provider that declares
     * {@code declaredGravity}, read straight off
     * {@code WorldUtil.getGravityForEntity}. Pure.
     *
     * <p>
     * Offsets 184-192 are {@code getGravity()}, {@code fconst_0}, {@code fcmpl},
     * {@code ifle 213}; only a gravity above zero reaches the two percentage
     * branches at 195-212 and 213-231. Everything else falls through to offsets
     * 232-243, {@code 0.08 - gravity}. So {@code 0.062f} (the Moon) gives
     * {@code 0.018}, {@code 0.075f} (orbit) gives {@code 0.005}, and GalaxySpace's
     * Jupiter provider — {@code fconst_0 / freturn}, {@code 0.0f} — gives the full
     * {@value #STOCK_GRAVITY}. A negative declaration lands on the same branch.
     *
     * @param declaredGravity {@code IGalacticraftWorldProvider.getGravity()}
     */
    public static double effectivePullFor(float declaredGravity) {
        return declaredGravity > 0.0f ? STOCK_GRAVITY - declaredGravity : STOCK_GRAVITY;
    }

    /** The transformer publishes a real site rewrite here; the boot line reads it. */
    public static void markPatched() {
        patched = true;
    }

    /** True when the Galacticraft helper was really rewritten this boot. */
    public static boolean patched() {
        return patched;
    }

    /**
     * The transformer publishes a refused site rewrite here. Refused means the target class
     * was seen this boot and its shape was not the one this patch knows, so the bytes went
     * back untouched and the boot line must say so instead of "not loaded yet".
     */
    public static void markRefused() {
        refused = true;
    }

    /** True when the Galacticraft helper was seen this boot and its shape was refused. */
    public static boolean refused() {
        return refused;
    }

    /** Test seam: forget what this JVM has patched or refused so far. */
    static void resetForTest() {
        patched = false;
        refused = false;
    }
}
