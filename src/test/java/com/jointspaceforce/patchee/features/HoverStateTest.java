package com.jointspaceforce.patchee.features;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.function.Predicate;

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
        // A plainly fake name: no jar ships this class, so the test cannot imply one exists.
        assertNull(HoverState.hoverKeyFor("com.example.CustomChestplate"));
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
        // The Advanced Nano Chestplate is a real gravisuite.ItemAdvancedJetPack subclass, so the
        // hierarchy walk hits the superclass's hover key.
        assertEquals(
            ADVANCED_HOVER,
            HoverState.hoverKeyForHierarchy(
                Arrays.asList("gravisuite.ItemAdvancedNanoChestPlate", "gravisuite.ItemAdvancedJetPack")));
    }

    @Test
    void aHierarchyWithNoKnownNameAnswersNull() {
        assertNull(HoverState.hoverKeyForHierarchy(Arrays.asList("com.example.A", "com.example.B")));
        assertNull(HoverState.hoverKeyForHierarchy(Collections.<String>emptyList()));
        assertNull(HoverState.hoverKeyForHierarchy(null));
    }

    // ---- the whole decision, with the NBT read replaced by a recorder -------

    @Test
    void activeAsksForTheKeyOfAKnownClassAndReturnsItsFlag() {
        Recorder flag = new Recorder(true);
        assertTrue(HoverState.active(Collections.singletonList(HoverState.IC2_JETPACK), flag));
        assertEquals(Collections.singletonList("hoverMode"), flag.asked, "the predicate must see the resolved key");
    }

    @Test
    void activeIsFalseWhenTheFlagIsFalse() {
        Recorder flag = new Recorder(false);
        assertFalse(HoverState.active(Collections.singletonList(HoverState.IC2_JETPACK), flag));
        assertEquals(Collections.singletonList("hoverMode"), flag.asked, "a known class is still asked");
    }

    @Test
    void activeIsFalseForAnUnknownClassAndNeverAsks() {
        Recorder flag = new Recorder(true);
        assertFalse(
            HoverState.active(Collections.singletonList("com.example.SomeChestplate"), flag),
            "an unknown class cannot be hovering");
        assertTrue(flag.asked.isEmpty(), "an unknown class must not be asked: " + flag.asked);
        assertFalse(HoverState.active(Arrays.asList("com.example.A", "com.example.B"), flag));
        assertTrue(flag.asked.isEmpty(), "no unknown class may be asked: " + flag.asked);
    }

    @Test
    void activeIsFalseForAnEmptyHierarchy() {
        Recorder flag = new Recorder(true);
        assertFalse(HoverState.active(Collections.<String>emptyList(), flag));
        assertFalse(HoverState.active(null, flag), "a null hierarchy is not hovering");
        assertTrue(flag.asked.isEmpty(), "an empty hierarchy must not be asked: " + flag.asked);
    }

    @Test
    void activeWalksToASuperclassHit() {
        Recorder flag = new Recorder(true);
        assertTrue(
            HoverState.active(Arrays.asList("com.example.CustomChest", HoverState.IC2_JETPACK), flag),
            "the superclass key decides when the item class itself is unknown");
        assertEquals(
            Collections.singletonList("hoverMode"),
            flag.asked,
            "a superclass hit must ask the same key the record reads");
    }

    @Test
    void theChestSlotIsTheChestplateSlot() {
        // 1.7.10 getCurrentArmor(2) reads inventory.armorInventory[2]: 0 boots, 1 leggings, 2 chest.
        assertEquals(2, HoverStateHooks.CHEST_SLOT);
    }

    /** Answers the flag and records every key it was asked for. */
    private static final class Recorder implements Predicate<String> {

        private final List<String> asked = new ArrayList<String>();
        private final boolean answer;

        Recorder(boolean answer) {
            this.answer = answer;
        }

        @Override
        public boolean test(String key) {
            asked.add(key);
            return answer;
        }
    }
}
