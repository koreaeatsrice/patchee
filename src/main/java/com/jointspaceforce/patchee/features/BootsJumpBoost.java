package com.jointspaceforce.patchee.features;

/**
 * The Boots of the Traveler jump rule, plus the small holder the transformer writes
 * into.
 *
 * <p>
 * Thaumcraft adds its jump boost in
 * {@code thaumcraft.common.lib.events.EventHandlerEntity.playerJumps}, which runs on
 * Forge's {@code LivingJumpEvent} for every player wearing
 * {@code thaumcraft.common.items.armor.ItemBootsTraveller} in the boot slot:
 *
 * <pre>
 * player.motionY += 0.2750000059604645d; // offsets 55-62
 * </pre>
 *
 * <p>
 * The impulse only ever lands on a ground jump: {@code jump()} is called only from the
 * {@code onGround && jumpTicks == 0} branch, so nothing here adds it while hover mode holds
 * the player off the ground, and the water branch adds {@code 0.04} without calling
 * {@code jump()} at all. The rule here is one line: while hover mode is on, the impulse is
 * {@code 0.0}. Whether that rule is in force is answered by the transformer's flag,
 * {@link #patched()} or {@link #refused()}, not by a jump: a jump off the ground can never
 * prove the patch, and a hover never fires one.
 *
 * <p>
 * Only that one impulse is gated. The boots keep their step height, their forward
 * push, their jump factor and their fall-distance trim: each of those lives in
 * another class and this patch never touches it.
 *
 * <p>
 * Both decisions are pure — a boolean in, a double out — so the contract is pinned
 * by unit tests with no game on the classpath.
 */
public final class BootsJumpBoost {

    /** Log id. */
    public static final String ID = "BootsJumpBoostHoverSuppress";

    /** The switch Forge writes, e.g. {@code B:enableBootsJumpBoostHoverSuppress=true}. */
    public static final String KEY = "enableBootsJumpBoostHoverSuppress";

    /** Used when the config file or the key is not there yet. */
    public static final boolean DEFAULT_ENABLED = true;

    /**
     * Thaumcraft's own jump impulse, as the class stores it. The literal in
     * {@code EventHandlerEntity.playerJumps} is the float {@code 0.275f} widened to a
     * double: {@code 0.2750000059604645}, not {@code 0.275d}. Written here as the float
     * literal widened, so the hover-off path returns the exact double Thaumcraft adds and
     * the patch is bit-identical to stock.
     */
    public static final double STOCK_BOOST = (double) 0.275f;

    private static volatile boolean patched;

    private static volatile boolean refused;

    private BootsJumpBoost() {}

    /**
     * The impulse to add to {@code motionY}: {@code 0.0} while hover mode is on, the
     * stock {@value #STOCK_BOOST} otherwise. Pure.
     */
    public static double boost(boolean hoverActive) {
        return hoverActive ? 0.0d : STOCK_BOOST;
    }

    /** The transformer publishes a real site rewrite here; the boot line reads it. */
    public static void markPatched() {
        patched = true;
    }

    /** True when Thaumcraft's jump impulse was really rewritten this boot. */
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

    /** True when Thaumcraft's jump handler was seen this boot and its shape was refused. */
    public static boolean refused() {
        return refused;
    }

    /** Test seam: forget what this JVM has patched or refused so far. */
    static void resetForTest() {
        patched = false;
        refused = false;
    }
}
