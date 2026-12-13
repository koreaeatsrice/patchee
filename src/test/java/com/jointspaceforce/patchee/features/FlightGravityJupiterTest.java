package com.jointspaceforce.patchee.features;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * Jupiter's gravity, and the hold target it forces.
 *
 * <p>
 * GalaxySpace's {@code WorldProviderJupiter.getGravity()} is
 * {@code fconst_0 / freturn}: it declares {@code 0.0f}. Galacticraft's
 * {@code WorldUtil.getGravityForEntity} only takes the two percentage branches
 * when the declared gravity is above zero ({@code getGravity}, {@code fconst_0},
 * {@code fcmpl}, {@code ifle} at offsets 184-192), so a zero declaration falls
 * through to {@code 0.08 - gravity} at offsets 232-243 and gets the full
 * {@value FlightGravity#STOCK_GRAVITY} pull. The planet pull on Jupiter is
 * therefore the Overworld pull, which is why the hold target must be the pull and
 * not {@code 0.0}.
 *
 * <p>
 * The numbers are pinned here so the constant and the guard can never drift
 * apart: the Moon is {@code 0.062f} -> {@code 0.018}, orbit {@code 0.075f} ->
 * {@code 0.005}, Jupiter and any negative declaration -> {@code 0.08}.
 */
class FlightGravityJupiterTest {

    /** Float-to-double widening of 0.062f, 0.075f and friends is not exact. */
    private static final double EPSILON = 1.0e-6;

    @Test
    void aZeroGravityProviderGetsTheFullStockPull() {
        // Jupiter: fconst_0 / freturn. The guard at offsets 184-192 sends it to
        // 0.08 - 0.0, so the pull equals the Overworld's.
        assertEquals(0.08d, FlightGravity.effectivePullFor(0.0f), EPSILON, "Jupiter must get the full pull");
        assertEquals(
            FlightGravity.STOCK_GRAVITY,
            FlightGravity.effectivePullFor(0.0f),
            0.0d,
            "a zero declaration must be served the stock pull exactly");
    }

    @Test
    void aPositiveGravityProviderGetsStockMinusItsGravity() {
        // The Moon ships 0.062f, orbit 0.075f: two percentage branches, then 0.08 - gravity.
        assertEquals(0.018d, FlightGravity.effectivePullFor(0.062f), EPSILON, "the Moon's pull");
        assertEquals(0.005d, FlightGravity.effectivePullFor(0.075f), EPSILON, "the orbit's pull");
    }

    @Test
    void aNegativeDeclarationIsServedStockMinusItsGravity() {
        // The formula is unconditional: 0.08 - gravity for every declaration, so a
        // provider that declares a negative number is served a pull larger than 0.08.
        assertEquals(0.58d, FlightGravity.effectivePullFor(-0.5f), EPSILON);
        assertEquals(0.08d, FlightGravity.effectivePullFor(-0.0f), EPSILON);
    }

    /**
     * The hold is a store of zero, not a value copied from the pull: one tick moves
     * the player by {@code motionY} and only then subtracts the pull, so zero is the
     * one written value that holds altitude. The old edit wrote the pull at the clamp,
     * which climbs, and the clamp could only lower the motion, so a leftover pull
     * could still sink the player.
     */
    @Test
    void theHoldIsZeroOnEveryPlanet() {
        assertEquals(0.0f, ChestplateFlight.hoverVerticalTarget(true, true, true), "the IC2 hold value");
        assertEquals(0.0f, ChestplateFlight.HOLD_ALTITUDE_TARGET, "the IC2 patch writes this field");
        assertEquals(0.0d, GraviSuiteFlightPatch.HOLD_ALTITUDE_TARGET, 0.0d, "the GraviSuite patch writes its own field");
        // The hold does not depend on the pull, so it is the same on Jupiter as anywhere:
        // the pull is what the patch cancels, and it is still 0.08 there.
        assertEquals(FlightGravity.STOCK_GRAVITY, FlightGravity.effectivePullFor(0.0f), 0.0d);
    }

    @Test
    void replacesOnlyAirborneWithFlightEngaged() {
        assertTrue(FlightGravity.replaces(true, true), "airborne with flight engaged must replace the pull");
        assertFalse(FlightGravity.replaces(false, true), "on the ground the pull stays");
        assertFalse(FlightGravity.replaces(true, false), "airborne without flight keeps the pull");
        assertFalse(FlightGravity.replaces(false, false));
        assertTrue(FlightGravity.replacesFor(false, true, false), "airborne + hover");
        assertFalse(FlightGravity.replacesFor(true, true, false), "ground + hover");
        assertTrue(FlightGravity.replacesFor(false, false, true), "airborne + creative flight");
        assertFalse(FlightGravity.replacesFor(true, false, true), "ground + creative flight");
    }
}
