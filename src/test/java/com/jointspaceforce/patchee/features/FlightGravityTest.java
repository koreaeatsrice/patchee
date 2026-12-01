package com.jointspaceforce.patchee.features;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * The planet-pull rule: replace it with the Overworld pull only while the player is off the
 * ground with flight engaged.
 *
 * <p>
 * On the ground the planet pull stays, so walking and jumping are unchanged; without flight
 * it stays, so a fall is a fall. When it is not replaced the exact double the provider
 * computed must come back untouched — not a rounded or recomputed value — which is what the
 * {@link Double#compare} assertions pin.
 */
class FlightGravityTest {

    /**
     * The transformer's flags are JVM-wide, so every test here starts from "nothing seen yet".
     * The boot line reads exactly these two booleans.
     */
    @BeforeEach
    void forgetTheLastBoot() {
        FlightGravity.resetForTest();
        BootsJumpBoost.resetForTest();
    }

    @Test
    void replacesOnlyOffTheGroundWithFlightEngaged() {
        assertTrue(FlightGravity.replaces(true, true), "airborne with a hover on must replace the planet pull");
        assertFalse(FlightGravity.replaces(true, false), "airborne without flight keeps the planet pull");
        assertFalse(FlightGravity.replaces(false, true), "on the ground the planet pull is never replaced");
        assertFalse(FlightGravity.replaces(false, false));
    }

    @Test
    void replacesForCoversAllEightInputCombinations() {
        // Airborne: hover, creative flight or both replace the pull; nothing engaged does not.
        assertFalse(FlightGravity.replacesFor(false, false, false), "airborne, no flight");
        assertTrue(FlightGravity.replacesFor(false, true, false), "airborne, hover on");
        assertTrue(FlightGravity.replacesFor(false, false, true), "airborne, creative flight");
        assertTrue(FlightGravity.replacesFor(false, true, true), "airborne, hover and creative flight");
        // Grounded: never, whatever the flight flags say, so walking and jumping are unchanged.
        assertFalse(FlightGravity.replacesFor(true, false, false), "grounded, no flight");
        assertFalse(FlightGravity.replacesFor(true, true, false), "grounded, hover on");
        assertFalse(FlightGravity.replacesFor(true, false, true), "grounded, creative flight");
        assertFalse(FlightGravity.replacesFor(true, true, true), "grounded, hover and creative flight");
    }

    @Test
    void replacesForIsTheSameRuleAsReplaces() {
        for (boolean onGround : new boolean[] { true, false }) {
            for (boolean hover : new boolean[] { true, false }) {
                for (boolean flying : new boolean[] { true, false }) {
                    assertEquals(
                        FlightGravity.replaces(!onGround, hover || flying),
                        FlightGravity.replacesFor(onGround, hover, flying),
                        "the three-boolean form must agree with the two-boolean rule");
                }
            }
        }
    }

    @Test
    void aReplacedPullIsTheOverworldPull() {
        assertEquals(0, Double.compare(0.08d, FlightGravity.gravityFor(0.08d, true)));
        assertEquals(0, Double.compare(0.08d, FlightGravity.gravityFor(0.018d, true)));
        assertEquals(0, Double.compare(0.08d, FlightGravity.gravityFor(0.005d, true)));
        // The Moon's pull is replaced by exactly the stock double, bit for bit.
        assertEquals(
            Double.doubleToRawLongBits(FlightGravity.STOCK_GRAVITY),
            Double.doubleToRawLongBits(FlightGravity.gravityFor(0.018d, true)),
            "the stock double, not a recomputed one");
        // And it is not the removed pull: 0.0 was rejected because it floats after a climb.
        assertNotEquals(0, Double.compare(0.0d, FlightGravity.gravityFor(0.018d, true)), "0.0 is not the rule");
    }

    @Test
    void anUnreplacedPullIsTheExactInputDouble() {
        // 0.08 is vanilla's own pull, the value the non-Galacticraft tail returns.
        assertEquals(0, Double.compare(0.08d, FlightGravity.gravityFor(0.08d, false)));
        // 0.018 is the Moon's pull, the value the Galacticraft branch computes there.
        assertEquals(0, Double.compare(0.018d, FlightGravity.gravityFor(0.018d, false)));
        // 0.005 is the orbit's pull.
        assertEquals(0, Double.compare(0.005d, FlightGravity.gravityFor(0.005d, false)));
        // An arbitrary value survives bit for bit, so nothing is rounded on the way through.
        double odd = 0.0712345678901234d;
        assertEquals(0, Double.compare(odd, FlightGravity.gravityFor(odd, false)));
        assertEquals(Double.doubleToRawLongBits(odd), Double.doubleToRawLongBits(FlightGravity.gravityFor(odd, false)));
        // Zero in, zero out.
        assertEquals(0, Double.compare(0.0d, FlightGravity.gravityFor(0.0d, false)));
    }

    @Test
    void theStockGravityIsVanillasOwn() {
        assertEquals(0.08d, FlightGravity.STOCK_GRAVITY);
        assertEquals(0, Double.compare(0.08d, FlightGravity.STOCK_GRAVITY));
    }

    @Test
    void theSwitchNameAndDefaultAreTheOnesTheConfigUses() {
        assertEquals("enableFlightGravityCancel", FlightGravity.KEY);
        assertEquals("FlightGravityCancel", FlightGravity.ID);
        assertTrue(FlightGravity.DEFAULT_ENABLED);
        assertEquals(FlightGravity.KEY, new FlightGravityCancelFeature().configKey());
        assertEquals(FlightGravity.ID, new FlightGravityCancelFeature().id());
        assertEquals(FlightGravity.DEFAULT_ENABLED, new FlightGravityCancelFeature().defaultEnabled());
    }

    @Test
    void theTwoFlightSwitchesAreDifferentKeys() {
        assertNotEquals(FlightGravity.KEY, BootsJumpBoost.KEY);
    }

    @Test
    void theBootsBoostIsUnchangedByTheFlightRule() {
        // This change moved only the planet pull; the boots rule still zeroes its own impulse
        // while hover mode is on and returns Thaumcraft's exact double when it is off.
        assertEquals(0, Double.compare((double) 0.275f, BootsJumpBoost.STOCK_BOOST));
        assertEquals(0, Double.compare(0.0d, BootsJumpBoost.boost(true)), "hover on must mute the impulse");
        assertEquals(
            0,
            Double.compare(BootsJumpBoost.STOCK_BOOST, BootsJumpBoost.boost(false)),
            "hover off must add Thaumcraft's own double");
        assertNotEquals(
            Double.doubleToRawLongBits(FlightGravity.STOCK_GRAVITY),
            Double.doubleToRawLongBits(BootsJumpBoost.STOCK_BOOST),
            "the planet pull and the boots impulse are different numbers");
    }

    // ---- the boot line's inputs: the two flags the transformer publishes ----

    @Test
    void aFreshBootAnswersNeitherPatchedNorRefused() {
        assertFalse(FlightGravity.patched(), "a fresh boot must not claim a patch");
        assertFalse(FlightGravity.refused(), "a fresh boot must not claim a refusal");
    }

    @Test
    void resetForTestClearsBothFlags() {
        FlightGravity.markPatched();
        FlightGravity.markRefused();
        assertTrue(FlightGravity.patched());
        assertTrue(FlightGravity.refused());

        FlightGravity.resetForTest();

        assertFalse(FlightGravity.patched(), "resetForTest must clear the patched flag");
        assertFalse(FlightGravity.refused(), "resetForTest must clear the refused flag");
    }

    @Test
    void markPatchedAloneAnswersPatchedAndNotRefused() {
        FlightGravity.markPatched();

        assertTrue(FlightGravity.patched(), "markPatched must answer patched");
        // The boot line checks refused() after patched(); a patch must never look like a refusal.
        assertFalse(FlightGravity.refused(), "a patch is not a refusal");
    }

    @Test
    void markRefusedAloneAnswersRefusedAndNotPatched() {
        FlightGravity.markRefused();

        assertTrue(FlightGravity.refused(), "markRefused must answer refused");
        assertFalse(FlightGravity.patched(), "a refused shape must never answer patched");
    }

    @Test
    void theTwoFlagsAreIndependent() {
        // Seen and refused, then patched on a later load: both true, and patched wins the boot
        // line because it is read first.
        FlightGravity.markRefused();
        FlightGravity.markPatched();
        assertTrue(FlightGravity.patched());
        assertTrue(FlightGravity.refused());

        // A reset forgets both, in either order.
        FlightGravity.resetForTest();
        assertFalse(FlightGravity.patched());
        assertFalse(FlightGravity.refused());

        // And a patch alone does not touch the refusal, nor the refusal the patch.
        FlightGravity.markPatched();
        assertFalse(FlightGravity.refused());
        FlightGravity.resetForTest();
        FlightGravity.markRefused();
        assertFalse(FlightGravity.patched());
    }
}
