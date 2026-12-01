package com.jointspaceforce.patchee.features;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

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

    @Test
    void replacesOnlyOffTheGroundWithFlightEngaged() {
        assertTrue(FlightGravity.replaces(true, true), "airborne with a hover on must replace the planet pull");
        assertFalse(FlightGravity.replaces(true, false), "airborne without flight keeps the planet pull");
        assertFalse(FlightGravity.replaces(false, true), "on the ground the planet pull is never replaced");
        assertFalse(FlightGravity.replaces(false, false));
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
}
