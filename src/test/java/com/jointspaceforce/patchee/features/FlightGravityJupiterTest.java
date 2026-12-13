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
    void aNegativeDeclarationIsServedTheFullPull() {
        // fcmpl/ifle sends anything not above zero down the same branch.
        assertEquals(0.08d, FlightGravity.effectivePullFor(-0.5f), EPSILON);
        assertEquals(0.08d, FlightGravity.effectivePullFor(-0.0f), EPSILON);
    }

    @Test
    void theHoldTargetIsTheStockPull() {
        assertEquals(0.08d, FlightGravity.HOLD_TARGET, 0.0d);
        assertEquals(
            FlightGravity.STOCK_GRAVITY,
            FlightGravity.HOLD_TARGET,
            0.0d,
            "the hold target must be the pull itself, so one tick nets zero");
    }

    @Test
    void theHoldTargetMatchesAZeroGravityProvider() {
        // Jupiter: what the hold writes is exactly what the tick subtracts.
        assertEquals(
            FlightGravity.HOLD_TARGET,
            FlightGravity.effectivePullFor(0.0f),
            0.0d,
            "on a 0.0f provider the hold must cancel the pull exactly");
        assertEquals(
            (float) FlightGravity.HOLD_TARGET,
            ChestplateFlight.hoverVerticalTarget(true, true, true),
            "the chestplate hold must read the same constant");
        assertEquals(
            (float) FlightGravity.HOLD_TARGET,
            ChestplateFlight.HOLD_ALTITUDE_TARGET,
            "the IC2 patch writes this field");
        assertEquals(
            FlightGravity.HOLD_TARGET,
            GraviSuiteFlightPatch.HOLD_ALTITUDE_TARGET,
            0.0d,
            "the GraviSuite patch writes its own field, from the same constant");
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
