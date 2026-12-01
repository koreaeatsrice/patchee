package com.jointspaceforce.patchee.features;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.Arrays;
import java.util.Collections;

import org.junit.jupiter.api.Test;

/**
 * The hover table: which chestplate class stores a hover flag, and under which NBT key.
 *
 * <p>
 * Five items can hold a player in the air and each records its state under its own key:
 * the three IC2 suits in {@code hoverMode}, GraviSuite's GraviChestPlate in
 * {@code isLevitationActive} and its Advanced Jetpack in {@code isHoverActive}. The
 * table is exact: an item class not in it answers {@code null}, which the caller reads
 * as "not hovering", and that is the safe direction.
 *
 * <p>
 * The hierarchy lookup is what the hook uses: an item's own class first, then its
 * superclasses. An unknown subclass of the Quantum suit must still answer
 * {@code hoverMode}, because IC2's own subclasses run the inherited armor tick.
 */
class HoverStateTest {

    private static final String HOVER_MODE = "hoverMode";
    private static final String LEVITATION = "isLevitationActive";
    private static final String ADVANCED_HOVER = "isHoverActive";

    @Test
    void theFiveHoverItemsMapToTheirOwnKeys() {
        assertEquals(HOVER_MODE, HoverState.hoverKeyFor("ic2.core.item.armor.ItemArmorQuantumSuit"));
        assertEquals(HOVER_MODE, HoverState.hoverKeyFor("ic2.core.item.armor.ItemArmorJetpack"));
        assertEquals(HOVER_MODE, HoverState.hoverKeyFor("ic2.core.item.armor.ItemArmorJetpackElectric"));
        assertEquals(LEVITATION, HoverState.hoverKeyFor("gravisuite.ItemGraviChestPlate"));
        assertEquals(ADVANCED_HOVER, HoverState.hoverKeyFor("gravisuite.ItemAdvancedJetPack"));
    }

    @Test
    void theFiveNamesAreTheOnesTheClassesShip() {
        assertEquals("ic2.core.item.armor.ItemArmorQuantumSuit", HoverState.IC2_QUANTUM_SUIT);
        assertEquals("ic2.core.item.armor.ItemArmorJetpack", HoverState.IC2_JETPACK);
        assertEquals("ic2.core.item.armor.ItemArmorJetpackElectric", HoverState.IC2_JETPACK_ELECTRIC);
        assertEquals("gravisuite.ItemGraviChestPlate", HoverState.GRAVI_CHESTPLATE);
        assertEquals("gravisuite.ItemAdvancedJetPack", HoverState.GRAVI_ADVANCED_JETPACK);

        assertEquals(HOVER_MODE, HoverState.IC2_HOVER_KEY);
        assertEquals(LEVITATION, HoverState.GRAVI_LEVITATION_KEY);
        assertEquals(ADVANCED_HOVER, HoverState.GRAVI_ADVANCED_HOVER_KEY);

        // The three IC2 suits share one key; the two GraviSuite keys are different keys.
        assertEquals(
            HoverState.hoverKeyFor(HoverState.IC2_JETPACK),
            HoverState.hoverKeyFor(HoverState.IC2_QUANTUM_SUIT));
        assertEquals(
            HoverState.hoverKeyFor(HoverState.IC2_JETPACK_ELECTRIC),
            HoverState.hoverKeyFor(HoverState.IC2_QUANTUM_SUIT));
        assertNotEquals(
            HoverState.hoverKeyFor(HoverState.GRAVI_CHESTPLATE),
            HoverState.hoverKeyFor(HoverState.GRAVI_ADVANCED_JETPACK));
        assertNotEquals(
            HoverState.hoverKeyFor(HoverState.GRAVI_CHESTPLATE),
            HoverState.hoverKeyFor(HoverState.IC2_QUANTUM_SUIT));
    }

    @Test
    void theNanoSuitIsNotAHoverItem() {
        // The Nano suit has no hover mode and no useJetpack, so it is deliberately absent.
        assertNull(HoverState.hoverKeyFor("ic2.core.item.armor.ItemArmorNanoSuit"));
        assertNull(HoverState.hoverKeyFor("ic2.core.item.armor.ItemArmorAdvancedNanoSuit"));
    }

    @Test
    void anUnknownNameAnswersNull() {
        assertNull(HoverState.hoverKeyFor("com.example.SomeChestplate"));
        assertNull(
            HoverState.hoverKeyFor("ic2.core.item.armor.ItemArmorQuantumSuit "),
            "trailing space is a different name");
        assertNull(HoverState.hoverKeyFor(""));
        assertNull(HoverState.hoverKeyFor(null));
    }

    @Test
    void theHierarchyTakesTheFirstMatchInOrder() {
        // The item's own class is unknown, its superclass is the Quantum suit.
        assertEquals(
            HOVER_MODE,
            HoverState.hoverKeyForHierarchy(
                Arrays.asList("com.example.MyQuantumSuit", "ic2.core.item.armor.ItemArmorQuantumSuit")));
        // Walking order decides: the first known name wins, even if a later one is known too.
        assertEquals(
            LEVITATION,
            HoverState.hoverKeyForHierarchy(
                Arrays.asList("gravisuite.ItemGraviChestPlate", "ic2.core.item.armor.ItemArmorQuantumSuit")));
        assertEquals(
            HOVER_MODE,
            HoverState.hoverKeyForHierarchy(
                Arrays.asList("ic2.core.item.armor.ItemArmorQuantumSuit", "gravisuite.ItemGraviChestPlate")));
        assertEquals(
            ADVANCED_HOVER,
            HoverState.hoverKeyForHierarchy(
                Arrays.asList("gravisuite.ItemAdvancedJetPackSubclass", "gravisuite.ItemAdvancedJetPack")));
    }

    @Test
    void aHierarchyWithNoKnownNameAnswersNull() {
        assertNull(HoverState.hoverKeyForHierarchy(Arrays.asList("com.example.A", "com.example.B")));
        assertNull(HoverState.hoverKeyForHierarchy(Collections.<String>emptyList()));
        assertNull(HoverState.hoverKeyForHierarchy(null));
    }
}
