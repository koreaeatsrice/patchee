package com.jointspaceforce.patchee.features;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Collections;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.ShapelessRecipes;
import net.minecraft.nbt.NBTTagCompound;

import org.junit.jupiter.api.Test;

/**
 * The pure stack-shape decisions behind the Primordial Pearl seed recipe: the
 * NBT CropsNH reads, the exact pearl metadata, and the seed matcher. These need
 * no live game and no mod jar.
 */
class PrimordialPearlSeedRecipeTest {

    /**
     * A plain {@link Item} rather than {@code Items.apple}: vanilla's item
     * registry is only filled by {@code Bootstrap}, which needs the
     * launchwrapper and cannot run in a plain unit test, so {@code Items.apple}
     * is null here. A bare item still behaves like one.
     */
    private static final Item ITEM = new Item();

    /** A second, distinct item so the seed and pearl roles cannot pass by accident. */
    private static final Item SEED = new Item();

    @Test
    void seedTagCarriesTheCropAndAllThreeStatsAndScan() {
        NBTTagCompound tag = PrimordialPearlSeedRecipe.seedTag();
        assertEquals("cropsnh:primordialBerry", tag.getString("crop"));
        assertEquals((byte) 1, tag.getByte("gr"));
        assertEquals((byte) 1, tag.getByte("ga"));
        assertEquals((byte) 1, tag.getByte("re"));
        assertTrue(tag.getBoolean("scan"));
    }

    @Test
    void seedTagIsFreshOnEveryCall() {
        NBTTagCompound first = PrimordialPearlSeedRecipe.seedTag();
        first.setString("crop", "someone-else");
        assertNotSame(first, PrimordialPearlSeedRecipe.seedTag());
        assertEquals(
            "cropsnh:primordialBerry",
            PrimordialPearlSeedRecipe.seedTag()
                .getString("crop"));
    }

    @Test
    void seedStackIsOneMetadataZeroStackWithTheTag() {
        ItemStack stack = PrimordialPearlSeedRecipe.seedStack(ITEM);
        assertEquals(ITEM, stack.getItem());
        assertEquals(1, stack.stackSize);
        assertEquals(0, stack.getItemDamage());
        assertTrue(PrimordialPearlSeedRecipe.hasSeedTag(stack));
    }

    @Test
    void hasSeedTagAcceptsOnlyTheExactTag() {
        assertFalse(PrimordialPearlSeedRecipe.hasSeedTag(null));
        assertFalse(PrimordialPearlSeedRecipe.hasSeedTag(new ItemStack(ITEM)));

        ItemStack wrongCrop = tagged(ITEM);
        wrongCrop.getTagCompound()
            .setString("crop", "cropsnh:somethingElse");
        assertFalse(PrimordialPearlSeedRecipe.hasSeedTag(wrongCrop));

        ItemStack zeroGain = tagged(ITEM);
        zeroGain.getTagCompound()
            .setByte("gr", (byte) 0);
        assertFalse(PrimordialPearlSeedRecipe.hasSeedTag(zeroGain));

        ItemStack zeroGrowth = tagged(ITEM);
        zeroGrowth.getTagCompound()
            .setByte("ga", (byte) 0);
        assertFalse(PrimordialPearlSeedRecipe.hasSeedTag(zeroGrowth));

        ItemStack zeroResistance = tagged(ITEM);
        zeroResistance.getTagCompound()
            .setByte("re", (byte) 0);
        assertFalse(PrimordialPearlSeedRecipe.hasSeedTag(zeroResistance));

        ItemStack unscanned = tagged(ITEM);
        unscanned.getTagCompound()
            .setBoolean("scan", false);
        assertFalse(PrimordialPearlSeedRecipe.hasSeedTag(unscanned));

        ItemStack wrongMeta = tagged(ITEM);
        wrongMeta.setItemDamage(1);
        assertFalse(PrimordialPearlSeedRecipe.hasSeedTag(wrongMeta));

        ItemStack twoOfThem = tagged(ITEM);
        twoOfThem.stackSize = 2;
        assertFalse(PrimordialPearlSeedRecipe.hasSeedTag(twoOfThem));
    }

    @Test
    void pearlMatchesOnlyMetadataThreeAndSizeOne() {
        assertTrue(PrimordialPearlSeedRecipe.isPearl(new ItemStack(ITEM, 1, 3), ITEM));
        for (int meta : new int[] { 0, 1, 2, 4 }) {
            assertFalse(PrimordialPearlSeedRecipe.isPearl(new ItemStack(ITEM, 1, meta), ITEM));
        }
        assertFalse(PrimordialPearlSeedRecipe.isPearl(new ItemStack(ITEM, 2, 3), ITEM));
        assertFalse(PrimordialPearlSeedRecipe.isPearl(new ItemStack(new Item(), 1, 3), ITEM));
        assertFalse(PrimordialPearlSeedRecipe.isPearl(null, ITEM));
        assertFalse(PrimordialPearlSeedRecipe.isPearl(new ItemStack(ITEM, 1, 3), null));
    }

    @Test
    void matchesRecipeAcceptsOnlyOneExactPearlIntoOneExactSeed() {
        ItemStack pearl = new ItemStack(ITEM, 1, 3);
        ShapelessRecipes exact = new ShapelessRecipes(
            PrimordialPearlSeedRecipe.seedStack(SEED),
            Collections.singletonList(pearl));
        assertTrue(PrimordialPearlSeedRecipe.matchesRecipe(exact, ITEM, SEED));
        assertFalse(PrimordialPearlSeedRecipe.matchesRecipe(exact, SEED, ITEM));

        ShapelessRecipes wrongMeta = new ShapelessRecipes(
            PrimordialPearlSeedRecipe.seedStack(SEED),
            Collections.singletonList(new ItemStack(ITEM, 1, 4)));
        assertFalse(PrimordialPearlSeedRecipe.matchesRecipe(wrongMeta, ITEM, SEED));

        ShapelessRecipes wildcardMeta = new ShapelessRecipes(
            PrimordialPearlSeedRecipe.seedStack(SEED),
            Collections.singletonList(new ItemStack(ITEM, 1, 32767)));
        assertFalse(PrimordialPearlSeedRecipe.matchesRecipe(wildcardMeta, ITEM, SEED));

        ShapelessRecipes twoInputs = new ShapelessRecipes(
            PrimordialPearlSeedRecipe.seedStack(SEED),
            java.util.Arrays.asList(pearl, pearl));
        assertFalse(PrimordialPearlSeedRecipe.matchesRecipe(twoInputs, ITEM, SEED));

        ItemStack untaggedSeed = new ItemStack(SEED, 1, 0);
        ShapelessRecipes untagged = new ShapelessRecipes(untaggedSeed, Collections.singletonList(pearl));
        assertFalse(PrimordialPearlSeedRecipe.matchesRecipe(untagged, ITEM, SEED));
        assertFalse(PrimordialPearlSeedRecipe.matchesRecipe(null, ITEM, SEED));

        assertFalse(
            PrimordialPearlSeedRecipe.matchesRecipe(
                new ShapelessRecipes(
                    PrimordialPearlSeedRecipe.seedStack(ITEM),
                    Collections.singletonList(new ItemStack(ITEM, 1, 3))),
                ITEM,
                SEED));
    }

    @Test
    void vanillaCraftingResultCopiesTheSeedAndKeepsTheTag() {
        ItemStack seed = PrimordialPearlSeedRecipe.seedStack(SEED);
        ShapelessRecipes recipe = new ShapelessRecipes(seed, Collections.singletonList(new ItemStack(ITEM, 1, 3)));
        ItemStack result = recipe.getCraftingResult(null);
        assertNotSame(seed, result);
        assertTrue(PrimordialPearlSeedRecipe.hasSeedTag(result));
    }

    @Test
    void buildRecipeConsumesOnePearlAtMetadataThreeAndOutputsTheTaggedSeed() {
        ShapelessRecipes recipe = PrimordialPearlSeedRecipe.buildRecipe(ITEM, SEED);

        assertEquals(1, recipe.recipeItems.size());
        ItemStack input = (ItemStack) recipe.recipeItems.get(0);
        assertEquals(ITEM, input.getItem());
        assertEquals(3, input.getItemDamage());
        assertEquals(1, input.stackSize);

        ItemStack output = recipe.getRecipeOutput();
        assertEquals(SEED, output.getItem());
        assertEquals(0, output.getItemDamage());
        assertEquals(1, output.stackSize);
        NBTTagCompound tag = output.getTagCompound();
        assertEquals("cropsnh:primordialBerry", tag.getString("crop"));
        assertEquals(1, tag.getByte("gr"));
        assertEquals(1, tag.getByte("ga"));
        assertEquals(1, tag.getByte("re"));
        assertTrue(tag.getBoolean("scan"));
    }

    private static ItemStack tagged(Item item) {
        ItemStack stack = new ItemStack(item, 1, 0);
        stack.setTagCompound(PrimordialPearlSeedRecipe.seedTag());
        return stack;
    }
}
