package com.jointspaceforce.patchee.features;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * The flight ladder, pinned as an ordered ladder rather than as loose numbers.
 *
 * <p>
 * Three vertical speeds, lowest first: GraviSuite's Advanced Nano at its own
 * stock 0.2, IC2's Quantum at the midpoint 0.2875, and vanilla creative flight
 * at 0.375. The Quantum rung is written as the midpoint of the other two, so it
 * cannot drift: if either end moves, the middle follows.
 *
 * <p>
 * Horizontal speeds are a separate axis and stay exactly where each mod put them.
 */
class FlightTiersTest {

    @Test
    void theAdvancedNanoRungIsGravSuitesStockTwoTenths() {
        assertEquals(0.2f, FlightTiers.ADVANCED_NANO_HOVER_ASCENT);
        assertEquals(0.2d, GraviSuiteFlightPatch.HOVER_JUMP_CLAMP, "GraviSuite's own stock climb");
        assertEquals(0.2d, Math.abs(GraviSuiteFlightPatch.SNEAK_CLAMP), "GraviSuite's own stock sink");
    }

    @Test
    void creativeFlightClimbsThreeEighthsOfABlock() {
        assertEquals(0.375f, FlightTiers.CREATIVE_FLIGHT_CLIMB, "creative's terminal climb");
        // The derivation, spelled out: flySpeed 0.05 x 3.0 added per tick on top of
        // motionY damped x0.6 gives 0.15 / (1 - 0.6) = 0.375. Done in double and
        // narrowed once, because the same steps in float round to 0.37500003.
        assertEquals(0.375f, (float) (0.05d * 3.0d / (1.0d - 0.6d)));
        assertEquals(7.5f, FlightTiers.CREATIVE_FLIGHT_CLIMB * 20.0f, "7.5 blocks a second");
    }

    @Test
    void theQuantumRungIsTheMidpointOfAdvancedNanoAndCreative() {
        assertEquals(0.2875f, FlightTiers.QUANTUM_HOVER_ASCENT, "the Quantum climbs at 0.2875 a tick");
        assertEquals(
            0.2875f,
            (0.2f + 0.375f) / 2.0f,
            "the midpoint arithmetic itself: nobody may drift this back to a free literal");
        assertEquals(
            (FlightTiers.ADVANCED_NANO_HOVER_ASCENT + FlightTiers.CREATIVE_FLIGHT_CLIMB) / 2.0f,
            FlightTiers.QUANTUM_HOVER_ASCENT,
            "the rung must be computed from the two ends, not typed in");
        assertEquals(5.75f, FlightTiers.QUANTUM_HOVER_ASCENT * 20.0f, "5.75 blocks a second");
        assertEquals(
            5.75f,
            (FlightTiers.ADVANCED_NANO_HOVER_ASCENT * 20.0f + FlightTiers.CREATIVE_FLIGHT_CLIMB * 20.0f) / 2.0f,
            "5.75 a second is the midpoint of 4 and 7.5");
        assertEquals(
            (float) (0.5d * (GraviSuiteFlightPatch.HOVER_JUMP_CLAMP + FlightTiers.CREATIVE_FLIGHT_CLIMB)),
            ChestplateFlight.hoverAscentTarget(),
            "the shipped target must be the midpoint");
    }

    @Test
    void theLadderAscends() {
        assertTrue(
            FlightTiers.QUANTUM_HOVER_ASCENT > FlightTiers.ADVANCED_NANO_HOVER_ASCENT,
            "above the Advanced Nano");
        assertTrue(FlightTiers.QUANTUM_HOVER_ASCENT < FlightTiers.CREATIVE_FLIGHT_CLIMB, "below creative flight");
        assertTrue(GraviSuiteFlightPatch.HOVER_JUMP_CLAMP < ChestplateFlight.hoverAscentTarget());
    }

    @Test
    void theQuantumTargetsAreTheLadderRungAndItsNegation() {
        assertEquals(FlightTiers.QUANTUM_HOVER_ASCENT, ChestplateFlight.hoverAscentTarget());
        assertEquals(-0.2875f, ChestplateFlight.hoverDescentTarget(), "the sink is the climb with the sign flipped");
        assertEquals(0, Float.compare(ChestplateFlight.hoverAscentTarget(), -ChestplateFlight.hoverDescentTarget()));
    }

    @Test
    void theHorizontalSpeedsAreNotOnTheLadder() {
        assertEquals(0.08888892f, ChestplateFlight.HOVER_HORIZONTAL_SPEED, "IC2's sideways hover speed");
        assertTrue(
            ChestplateFlight.HOVER_HORIZONTAL_SPEED != ChestplateFlight.hoverAscentTarget(),
            "the sideways speed must not be reused as the vertical target");
    }
}
