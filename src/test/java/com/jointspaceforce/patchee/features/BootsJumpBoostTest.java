package com.jointspaceforce.patchee.features;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * The Boots of the Traveler jump rule: the impulse is zero while hover mode is on, and
 * Thaumcraft's own impulse otherwise.
 *
 * <p>
 * Two doubles are pinned. The literal the patch removes from Thaumcraft's class is
 * {@code (double) 0.275f}, which is {@code 0.2750000059604645} and not {@code 0.275d};
 * that exact value is what the patch matches on, so it is pinned. The value the switch
 * answers when hover is off is {@link BootsJumpBoost#STOCK_BOOST}, and it must be that same
 * double, so the hover-off path is bit-identical to stock.
 */
class BootsJumpBoostTest {

    @Test
    void theImpulseIsZeroOnlyWhileHovering() {
        assertEquals(0.0d, BootsJumpBoost.boost(true));
        assertEquals(0, Double.compare(0.0d, BootsJumpBoost.boost(true)), "exactly 0.0, not -0.0");
        assertEquals(0L, Double.doubleToRawLongBits(BootsJumpBoost.boost(true)));
    }

    @Test
    void theStockImpulseIsTheValueTheSwitchLeavesInPlace() {
        assertEquals(BootsJumpBoost.STOCK_BOOST, BootsJumpBoost.boost(false));
        // Thaumcraft's class stores (double) 0.275f, the value the patch matches on.
        assertEquals((double) 0.275f, BootsJumpBoostPatch.BOOST_CONSTANT);
        assertEquals(0.2750000059604645d, BootsJumpBoostPatch.BOOST_CONSTANT);
        // The hover-off path returns exactly that double: same bits, so it is stock.
        assertEquals(0.2750000059604645d, BootsJumpBoost.boost(false));
        assertEquals(
            Double.doubleToRawLongBits(0.2750000059604645d),
            Double.doubleToRawLongBits(BootsJumpBoost.boost(false)),
            "the hover-off path must be bit-identical to Thaumcraft's own impulse");
        assertEquals(
            Double.doubleToRawLongBits(BootsJumpBoostPatch.BOOST_CONSTANT),
            Double.doubleToRawLongBits(BootsJumpBoost.STOCK_BOOST),
            "STOCK_BOOST must be the same double the patch replaces");
        assertTrue(BootsJumpBoost.STOCK_BOOST > 0.0d);
    }

    @Test
    void theSwitchNameAndDefaultAreTheOnesTheConfigUses() {
        assertEquals("enableBootsJumpBoostHoverSuppress", BootsJumpBoost.KEY);
        assertEquals("BootsJumpBoostHoverSuppress", BootsJumpBoost.ID);
        assertEquals(BootsJumpBoost.KEY, new BootsJumpBoostHoverSuppressFeature().configKey());
        assertEquals(BootsJumpBoost.ID, new BootsJumpBoostHoverSuppressFeature().id());
        assertEquals(BootsJumpBoost.DEFAULT_ENABLED, new BootsJumpBoostHoverSuppressFeature().defaultEnabled());
        assertTrue(BootsJumpBoost.DEFAULT_ENABLED);
    }

    // ---- the boot line's two flags, the same shape as FlightGravity ----------

    @Test
    void aFreshBootAnswersNeitherPatchedNorRefused() {
        BootsJumpBoost.resetForTest();
        assertFalse(BootsJumpBoost.patched(), "a fresh boot must not claim a patch");
        assertFalse(BootsJumpBoost.refused(), "a fresh boot must not claim a refusal");
    }

    @Test
    void resetForTestClearsBothFlags() {
        BootsJumpBoost.markPatched();
        BootsJumpBoost.markRefused();
        assertTrue(BootsJumpBoost.patched());
        assertTrue(BootsJumpBoost.refused());

        BootsJumpBoost.resetForTest();

        assertFalse(BootsJumpBoost.patched(), "resetForTest must clear the patched flag");
        assertFalse(BootsJumpBoost.refused(), "resetForTest must clear the refused flag");
    }

    @Test
    void markRefusedAloneAnswersRefusedAndNotPatched() {
        BootsJumpBoost.resetForTest();
        BootsJumpBoost.markRefused();

        assertTrue(BootsJumpBoost.refused(), "markRefused must answer refused");
        assertFalse(BootsJumpBoost.patched(), "a refused shape must never answer patched");
    }
}
