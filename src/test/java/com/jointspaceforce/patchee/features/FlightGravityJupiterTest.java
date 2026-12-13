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
 * {@code WorldUtil.getGravityForEntity} tests the declared gravity against zero
 * on the player path ({@code getGravity}, {@code fconst_0}, {@code fcmpl},
 * {@code ifle} at offsets 184-192). A value of zero or below takes the branch at
 * offsets 213-231, which returns {@code 0.08 - gravity * high / 100}, where
 * {@code high} is the high-gravity armour factor (100 with no overrides). A zero
 * declaration is therefore {@code 0.08 - 0.0}: the full
 * {@value FlightGravity#STOCK_GRAVITY} pull, the same as the Overworld, and a
 * negative declaration gets more than 0.08. A positive declaration takes the
 * other branch, offsets 195-212, {@code 0.08 - gravity * low / 100}. Offsets
 * 232-243 are a third path: the one for entities that are not players (or whose
 * player has no inventory), and it is not the path a player on Jupiter takes.
 *
 * <p>
 * The numbers are pinned here so the constant and the guard can never drift
 * apart: the Moon is {@code 0.062f} -> {@code 0.018}, orbit {@code 0.075f} ->
 * {@code 0.005}, Jupiter (zero) and any negative declaration -> 0.08 or more.
 */
class FlightGravityJupiterTest {

    /** Float-to-double widening of 0.062f, 0.075f and friends is not exact. */
    private static final double EPSILON = 1.0e-6;

    @Test
    void aZeroGravityProviderGetsTheFullStockPull() {
        // Jupiter: fconst_0 / freturn. The guard at offsets 184-192 sends it to
        // the 213-231 branch, 0.08 - 0.0 * high / 100 = 0.08, so the pull equals
        // the Overworld's.
        assertEquals(0.08d, FlightGravity.effectivePullFor(0.0f), EPSILON, "Jupiter must get the full pull");
        assertEquals(
            FlightGravity.STOCK_GRAVITY,
            FlightGravity.effectivePullFor(0.0f),
            0.0d,
            "a zero declaration must be served the stock pull exactly");
    }

    @Test
    void aPositiveGravityProviderGetsStockMinusItsGravity() {
        // The Moon ships 0.062f, orbit 0.075f: both are above zero, so they take the
        // 195-212 branch, 0.08 - gravity * low / 100 (low is 100 with no overrides).
        assertEquals(0.018d, FlightGravity.effectivePullFor(0.062f), EPSILON, "the Moon's pull");
        assertEquals(0.005d, FlightGravity.effectivePullFor(0.075f), EPSILON, "the orbit's pull");
    }

    /**
     * The self test's pull line must PASS on a correct build. Its window was 1e-9,
     * which the Moon's widened float misses: {@code 0.08 - (double) 0.062f} is
     * {@code 0.018000001013278963}, just over that window. The check now uses 1e-6, and
     * this asserts the exact predicate the boot line runs, with that float input.
     */
    @Test
    void theSelfTestPullCheckPassesForTheMoonsFloat() {
        assertEquals(
            0.018000001013278963d,
            FlightGravity.effectivePullFor(0.062f),
            0.0d,
            "the widened Moon pull, exactly");
        assertTrue(
            Math.abs(FlightGravity.effectivePullFor(0.062f) - 0.018d) > 1.0e-9,
            "the old 1e-9 window would have missed this value");
        assertTrue(
            com.jointspaceforce.patchee.SelfTest.flightPullCheckPasses(),
            "the self test must not log FAIL on a correct build");
    }

    @Test
    void aNegativeDeclarationIsServedStockMinusItsGravity() {
        // A negative declaration takes the same zero-or-below branch at 213-231, with
        // the high factor 100, so the pull is 0.08 - gravity: larger than 0.08.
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
        assertEquals(
            0.0d,
            GraviSuiteFlightPatch.HOLD_ALTITUDE_TARGET,
            0.0d,
            "the GraviSuite patch writes its own field");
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
