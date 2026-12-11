package com.jointspaceforce.patchee.features;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import org.junit.jupiter.api.Test;

/**
 * The pure decisions behind the flint block Compressor recipe: the exact recipe
 * shape (9 flint in, 1 Block of Flint out, no other inputs or outputs), the
 * expected EU/t and duration, and the client-only NEI reload gate. These need no
 * live game and no GregTech jar; the GregTech holder is never loaded here.
 */
class FlintBlockCompressorRecipeTest {

    /** Stands in for vanilla flint; {@code Items.flint} is null without Bootstrap. */
    private static final Item FLINT = new Item();

    /** A distinct item for the block, so input and output roles cannot pass by accident. */
    private static final Item BLOCK_ITEM = new Item();

    /** Another item, used as the forbidden extra input and the wrong output. */
    private static final Item OTHER = new Item();

    private static ItemStack flint(int count) {
        return new ItemStack(FLINT, count);
    }

    private static ItemStack block(int count, int meta) {
        return new ItemStack(BLOCK_ITEM, count, meta);
    }

    @Test
    void constantsMatchTheGtnhNineItemBlockCompressorRecipe() {
        assertEquals("chisel", FlintBlockCompressorRecipeShape.CHISEL_MODID);
        assertEquals("flintBlock", FlintBlockCompressorRecipeShape.FLINT_BLOCK_NAME);
        assertEquals(0, FlintBlockCompressorRecipeShape.FLINT_BLOCK_META);
        assertEquals(9, FlintBlockCompressorRecipeShape.FLINT_PER_BLOCK);
        assertEquals(300, FlintBlockCompressorRecipeShape.DURATION_TICKS);
        assertEquals(2, FlintBlockCompressorRecipeShape.EUT);
    }

    @Test
    void acceptsNineFlintInOneStackIntoOneBlock() {
        assertTrue(
            FlintBlockCompressorRecipeShape
                .isTargetRecipe(new ItemStack[] { flint(9) }, new ItemStack[] { block(1, 0) }, FLINT, block(1, 0)));
    }

    @Test
    void acceptsNineFlintSplitOverSeveralStacks() {
        assertTrue(
            FlintBlockCompressorRecipeShape.isTargetRecipe(
                new ItemStack[] { flint(4), flint(5) },
                new ItemStack[] { block(1, 0) },
                FLINT,
                block(1, 0)));
    }

    @Test
    void rejectsTheWrongNumberOfFlint() {
        assertFalse(
            FlintBlockCompressorRecipeShape
                .isTargetRecipe(new ItemStack[] { flint(8) }, new ItemStack[] { block(1, 0) }, FLINT, block(1, 0)));
        assertFalse(
            FlintBlockCompressorRecipeShape
                .isTargetRecipe(new ItemStack[] { flint(10) }, new ItemStack[] { block(1, 0) }, FLINT, block(1, 0)));
        assertFalse(
            FlintBlockCompressorRecipeShape.isTargetRecipe(
                new ItemStack[] { flint(4), flint(4) },
                new ItemStack[] { block(1, 0) },
                FLINT,
                block(1, 0)));
        assertFalse(
            FlintBlockCompressorRecipeShape.isTargetRecipe(
                new ItemStack[] { flint(9), flint(1) },
                new ItemStack[] { block(1, 0) },
                FLINT,
                block(1, 0)));
    }

    @Test
    void rejectsAnExtraOrForeignInput() {
        assertFalse(
            FlintBlockCompressorRecipeShape.isTargetRecipe(
                new ItemStack[] { flint(9), new ItemStack(OTHER, 1) },
                new ItemStack[] { block(1, 0) },
                FLINT,
                block(1, 0)));
        assertFalse(
            FlintBlockCompressorRecipeShape.isTargetRecipe(
                new ItemStack[] { new ItemStack(OTHER, 9) },
                new ItemStack[] { block(1, 0) },
                FLINT,
                block(1, 0)));
        assertFalse(
            FlintBlockCompressorRecipeShape.isTargetRecipe(null, new ItemStack[] { block(1, 0) }, FLINT, block(1, 0)));
        assertFalse(
            FlintBlockCompressorRecipeShape
                .isTargetRecipe(new ItemStack[0], new ItemStack[] { block(1, 0) }, FLINT, block(1, 0)));
    }

    @Test
    void rejectsTheWrongOutput() {
        // wrong metadata (Chiseled Flint is 1, not the Block of Flint)
        assertFalse(
            FlintBlockCompressorRecipeShape
                .isTargetRecipe(new ItemStack[] { flint(9) }, new ItemStack[] { block(1, 1) }, FLINT, block(1, 0)));
        // wrong stack size
        assertFalse(
            FlintBlockCompressorRecipeShape
                .isTargetRecipe(new ItemStack[] { flint(9) }, new ItemStack[] { block(2, 0) }, FLINT, block(1, 0)));
        // wrong item
        assertFalse(
            FlintBlockCompressorRecipeShape.isTargetRecipe(
                new ItemStack[] { flint(9) },
                new ItemStack[] { new ItemStack(OTHER, 1) },
                FLINT,
                block(1, 0)));
        // a second output
        assertFalse(
            FlintBlockCompressorRecipeShape.isTargetRecipe(
                new ItemStack[] { flint(9) },
                new ItemStack[] { block(1, 0), new ItemStack(OTHER, 1) },
                FLINT,
                block(1, 0)));
        // two identical valid outputs: only the one-output rule can reject this
        assertFalse(
            FlintBlockCompressorRecipeShape.isTargetRecipe(
                new ItemStack[] { flint(9) },
                new ItemStack[] { block(1, 0), block(1, 0) },
                FLINT,
                block(1, 0)));
        // no output at all
        assertFalse(
            FlintBlockCompressorRecipeShape.isTargetRecipe(new ItemStack[] { flint(9) }, null, FLINT, block(1, 0)));
        assertFalse(
            FlintBlockCompressorRecipeShape
                .isTargetRecipe(new ItemStack[] { flint(9) }, new ItemStack[0], FLINT, block(1, 0)));
    }

    @Test
    void nullExpectationsNeverMatch() {
        assertFalse(
            FlintBlockCompressorRecipeShape
                .isTargetRecipe(new ItemStack[] { flint(9) }, new ItemStack[] { block(1, 0) }, null, block(1, 0)));
        assertFalse(
            FlintBlockCompressorRecipeShape
                .isTargetRecipe(new ItemStack[] { flint(9) }, new ItemStack[] { block(1, 0) }, FLINT, null));
    }

    @Test
    void tuningIsExactlyTwoEuAndThreeHundredTicks() {
        assertTrue(FlintBlockCompressorRecipeShape.hasExpectedTuning(2, 300));
        assertFalse(FlintBlockCompressorRecipeShape.hasExpectedTuning(1, 300));
        assertFalse(FlintBlockCompressorRecipeShape.hasExpectedTuning(2, 299));
        assertFalse(FlintBlockCompressorRecipeShape.hasExpectedTuning(8, 300));
        assertFalse(FlintBlockCompressorRecipeShape.hasExpectedTuning(2, 200));
    }

    @Test
    void sideLabelNamesTheSide() {
        assertEquals("(client)", FlintBlockCompressorRecipeShape.sideLabel(true));
        assertEquals("(server)", FlintBlockCompressorRecipeShape.sideLabel(false));
    }

    @Test
    void neiReloadOnlyOnAClientWithAnAddedRecipe() {
        assertTrue(FlintBlockCompressorRecipeShape.shouldRequestNeiReload(true, true));
        assertFalse(FlintBlockCompressorRecipeShape.shouldRequestNeiReload(false, true));
        assertFalse(FlintBlockCompressorRecipeShape.shouldRequestNeiReload(true, false));
        assertFalse(FlintBlockCompressorRecipeShape.shouldRequestNeiReload(false, false));
    }

    @Test
    void featureIsConfigGatedAndOnByDefault() {
        FlintBlockCompressorRecipeFeature feature = new FlintBlockCompressorRecipeFeature();
        assertEquals("FlintBlockCompressorRecipe", feature.id());
        assertEquals("enableFlintBlockCompressorRecipe", feature.configKey());
        assertTrue(feature.defaultEnabled());
        assertEquals("gregtech.api.recipe.RecipeMaps", feature.targetClass());
        assertEquals(
            1,
            feature.steps()
                .size());
        assertTrue(
            feature.disabledMessage()
                .startsWith("[FlintBlockCompressorRecipe]"));
        assertTrue(
            feature.failureMessage()
                .startsWith("[FlintBlockCompressorRecipe]"));
        assertTrue(
            feature.missingTargetMessage()
                .startsWith("[FlintBlockCompressorRecipe]"));
        assertTrue(
            feature.description()
                .contains("2 EU/t"));
    }
}
