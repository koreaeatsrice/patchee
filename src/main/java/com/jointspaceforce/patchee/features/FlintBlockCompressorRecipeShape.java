package com.jointspaceforce.patchee.features;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

/**
 * The pure, GregTech-free half of the flint block Compressor recipe: the exact
 * registry names, the recipe shape (nine flint in, one Block of Flint out,
 * nothing else) and the client-only NEI reload gate.
 *
 * <p>
 * Split from {@link FlintBlockCompressorRecipe} so a unit test can prove the
 * shape without GregTech on the test runtime classpath. The holder links
 * GregTech and is loaded only on a server that has it; this class touches no
 * recipe map and no GregTech type at all.
 */
public final class FlintBlockCompressorRecipeShape {

    /** Chisel's mod id. */
    public static final String CHISEL_MODID = "chisel";

    /** Chisel's Block of Flint registry name. */
    public static final String FLINT_BLOCK_NAME = "flintBlock";

    /** The Block of Flint metadata (variation 0). */
    public static final int FLINT_BLOCK_META = 0;

    /** How many flint one block consumes. */
    public static final int FLINT_PER_BLOCK = 9;

    /** How long one craft takes, in ticks (15 seconds, like the pack's block recipes). */
    public static final int DURATION_TICKS = 300;

    /** The recipe's EU/t: 2 EU/t, the ULV/steam Compressor tier the pack's block recipes use. */
    public static final int EUT = 2;

    private FlintBlockCompressorRecipeShape() {}

    /**
     * True when the item arrays are exactly nine of {@code flint} and exactly one
     * {@code expectedOutput} stack, with no other input or output. Pure, so it is
     * unit-testable on its own.
     */
    static boolean isTargetRecipe(ItemStack[] inputs, ItemStack[] outputs, Item flint, ItemStack expectedOutput) {
        if (flint == null || expectedOutput == null) {
            return false;
        }
        int flintCount = 0;
        int inputSlots = 0;
        if (inputs != null) {
            for (ItemStack stack : inputs) {
                if (stack == null) {
                    continue;
                }
                inputSlots++;
                if (stack.getItem() != flint) {
                    return false;
                }
                flintCount += stack.stackSize;
            }
        }
        if (inputSlots == 0 || flintCount != FLINT_PER_BLOCK) {
            return false;
        }
        int outputSlots = 0;
        if (outputs != null) {
            for (ItemStack stack : outputs) {
                if (stack == null) {
                    continue;
                }
                outputSlots++;
                if (stack.getItem() != expectedOutput.getItem()
                    || stack.getItemDamage() != expectedOutput.getItemDamage()
                    || stack.stackSize != expectedOutput.stackSize) {
                    return false;
                }
            }
        }
        return outputSlots == 1;
    }

    /** True when a recipe carries the EU/t and duration this feature adds. */
    static boolean hasExpectedTuning(int eut, int duration) {
        return eut == EUT && duration == DURATION_TICKS;
    }

    /**
     * The side tag the armed line carries, so a client log makes it obvious the
     * feature ran there. Pure, so it is unit-testable.
     */
    static String sideLabel(boolean clientSide) {
        return clientSide ? "(client)" : "(server)";
    }

    /**
     * True when GT's NEI recipe cache must be dropped: only when the recipe was
     * really added and only on the physical client, where NEI builds and caches
     * the Compressor page. On a server NEI is absent, so nothing is asked. Pure,
     * so it is unit-testable.
     */
    static boolean shouldRequestNeiReload(boolean clientSide, boolean addedEntries) {
        return clientSide && addedEntries;
    }
}
