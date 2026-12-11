package com.jointspaceforce.patchee.features;

import java.util.Collection;

import net.minecraft.block.Block;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;

import com.jointspaceforce.patchee.core.Outcome;
import com.jointspaceforce.patchee.core.PatchContext;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Loader;
import cpw.mods.fml.common.registry.GameRegistry;
import cpw.mods.fml.relauncher.Side;
import gregtech.api.enums.GTValues;
import gregtech.api.recipe.RecipeMaps;
import gregtech.api.util.GTRecipe;

/**
 * Adds the GregTech Compressor recipe that turns nine vanilla flint into one
 * Chisel Block of Flint.
 *
 * <p>
 * Chisel registers the block ({@code chisel:flintBlock}) with five metadata
 * variants but no recipe, so on GT:NH the Block of Flint (metadata 0) could not
 * be made. This class adds a Compressor recipe with the pack's usual
 * nine-items-into-one-block numbers: 9 flint in, 1 block out, 2 EU/t, 300
 * ticks.
 *
 * <p>
 * This is one of two Patchee classes that link against GregTech (the other is
 * {@link EnrichedFertilizerRecipe}). The feature that owns this work reaches it
 * only when the step actually runs (see
 * {@link FlintBlockCompressorRecipeFeature}), so the class is never loaded on a
 * server without GregTech. The pure shape decisions live in
 * {@link FlintBlockCompressorRecipeShape}, which links nothing, so they can be
 * unit-tested without GregTech. Chisel is optional too: absent, the recipe is
 * one INFO skip. A loaded Chisel that no longer registers {@code flintBlock} is
 * an ERROR and leaves the recipe out - never an exception.
 *
 * <p>
 * The recipe is added at most once: the Compressor map is read first, and a
 * recipe with the same inputs and output is left alone, whatever its EU/t or
 * duration, so a duplicate is never added next to another mod's copy. On a
 * physical client the same recipe is registered locally so NEI can show it, and
 * GregTech's NEI cache is dropped exactly the way
 * {@link EnrichedFertilizerRecipe} does it.
 */
public final class FlintBlockCompressorRecipe {

    private FlintBlockCompressorRecipe() {}

    /**
     * Adds the flint block recipe to the Compressor. A missing Chisel is a quiet
     * skip; a loaded Chisel whose block is gone is an ERROR; an already-present
     * recipe is a skip, so a second copy is never added.
     */
    public static Outcome apply(PatchContext ctx) {
        if (!Loader.isModLoaded(FlintBlockCompressorRecipeShape.CHISEL_MODID)) {
            ctx.log()
                .info("[FlintBlockCompressorRecipe] Chisel is not installed - flint block recipe skipped");
            return Outcome.SKIPPED;
        }
        Block flintBlock = GameRegistry
            .findBlock(FlintBlockCompressorRecipeShape.CHISEL_MODID, FlintBlockCompressorRecipeShape.FLINT_BLOCK_NAME);
        if (flintBlock == null) {
            ctx.log()
                .error(
                    "[FlintBlockCompressorRecipe] cannot add the recipe: chisel:flintBlock is missing (Chisel is loaded but no longer registers the block)");
            return Outcome.FAILED;
        }
        ItemStack expectedOutput = new ItemStack(flintBlock, 1, FlintBlockCompressorRecipeShape.FLINT_BLOCK_META);
        Collection<GTRecipe> existing = RecipeMaps.compressorRecipes.getAllRecipes();
        if (countMatches(existing, expectedOutput) > 0) {
            ctx.log()
                .info("[FlintBlockCompressorRecipe] recipe is already present - nothing to add");
            return Outcome.SKIPPED;
        }
        Collection<GTRecipe> added = GTValues.RA.stdBuilder()
            .itemInputs(new ItemStack(Items.flint, FlintBlockCompressorRecipeShape.FLINT_PER_BLOCK))
            .itemOutputs(expectedOutput)
            .duration(FlintBlockCompressorRecipeShape.DURATION_TICKS)
            .eut(FlintBlockCompressorRecipeShape.EUT)
            .addTo(RecipeMaps.compressorRecipes);
        boolean addedEntries = added != null && !added.isEmpty();
        if (!addedEntries) {
            ctx.log()
                .error("[FlintBlockCompressorRecipe] the recipe produced no entries - flint block recipe NOT added");
            return Outcome.FAILED;
        }
        boolean clientSide = FMLCommonHandler.instance()
            .getSide() == Side.CLIENT;
        ctx.log()
            .info(
                "[FlintBlockCompressorRecipe] armed - recipe added: 9 flint -> 1 Chisel Block of Flint (Compressor, 2 EU/t, 300 ticks) "
                    + FlintBlockCompressorRecipeShape.sideLabel(clientSide));
        if (FlintBlockCompressorRecipeShape.shouldRequestNeiReload(clientSide, addedEntries)) {
            requestNeiCacheReload(ctx);
        }
        return Outcome.APPLIED;
    }

    /**
     * Asks GregTech to drop its NEI recipe cache so the pages it already built
     * are rebuilt and pick the flint block recipe up.
     *
     * <p>
     * Done reflectively on purpose, to keep Patchee's no-compile-linkage
     * discipline: no GregTech type appears in a field, a parameter or a return
     * value here. {@code gregtech.GTMod.proxy} is the running side's proxy and
     * {@code reloadNEICache()} is the counter bump GT's handlers watch. Never
     * throws: any failure logs one INFO line and the recipe step still succeeds.
     */
    private static void requestNeiCacheReload(PatchContext ctx) {
        try {
            Class<?> gtMod = ctx.reflect()
                .find("gregtech.GTMod");
            if (gtMod == null) {
                ctx.log()
                    .info(
                        "[FlintBlockCompressorRecipe] could not ask GregTech to reload its NEI recipe cache: gregtech.GTMod is absent");
                return;
            }
            Object proxy = ctx.reflect()
                .staticValue(
                    ctx.reflect()
                        .staticField(gtMod, "proxy"));
            if (proxy == null) {
                ctx.log()
                    .info(
                        "[FlintBlockCompressorRecipe] could not ask GregTech to reload its NEI recipe cache: gregtech.GTMod.proxy is not set yet");
                return;
            }
            proxy.getClass()
                .getMethod("reloadNEICache")
                .invoke(proxy);
            ctx.log()
                .info("[FlintBlockCompressorRecipe] NEI cache reload requested so the page picks the recipe up");
        } catch (Throwable failure) {
            ctx.log()
                .info(
                    "[FlintBlockCompressorRecipe] could not ask GregTech to reload its NEI recipe cache: {}",
                    failure.toString());
        }
    }

    /**
     * The post-boot self-check: read the Compressor recipe map back, prove a
     * 9-flint -> Block of Flint recipe is there, and report the EU/t and
     * duration that recipe actually carries. Returns {@code null} when Chisel is
     * absent (nothing to check); otherwise a one-line string starting with
     * {@code "PASS "} or {@code "FAIL "}. Never throws - a self-check that
     * crashes the server would be worse than the problem it reports.
     */
    public static String selfTest() {
        try {
            if (!Loader.isModLoaded(FlintBlockCompressorRecipeShape.CHISEL_MODID)) {
                return null;
            }
            Block flintBlock = GameRegistry.findBlock(
                FlintBlockCompressorRecipeShape.CHISEL_MODID,
                FlintBlockCompressorRecipeShape.FLINT_BLOCK_NAME);
            if (flintBlock == null) {
                return "FAIL the flint block compressor recipe cannot be checked: chisel:flintBlock is missing";
            }
            ItemStack expectedOutput = new ItemStack(flintBlock, 1, FlintBlockCompressorRecipeShape.FLINT_BLOCK_META);
            Collection<GTRecipe> recipes = RecipeMaps.compressorRecipes.getAllRecipes();
            int matches = countMatches(recipes, expectedOutput);
            if (matches == 0) {
                return "FAIL the flint block compressor recipe was not found in compressorRecipes";
            }
            GTRecipe first = firstMatch(recipes, expectedOutput);
            String tuning = FlintBlockCompressorRecipeShape.hasExpectedTuning(first.mEUt, first.mDuration)
                ? "at 2 EU/t, 300 ticks"
                : "at " + first.mEUt + " EU/t, " + first.mDuration + " ticks (the feature asks for 2 EU/t, 300 ticks)";
            return "PASS the flint block compressor recipe is present in compressorRecipes (" + matches
                + " match(es)): 9 flint -> 1 Chisel Block of Flint "
                + tuning;
        } catch (Exception | LinkageError failure) {
            return "FAIL the flint block compressor recipe check crashed: " + failure;
        }
    }

    /** How many recipes in the map have the flint block recipe's inputs and output. */
    private static int countMatches(Collection<GTRecipe> recipes, ItemStack expectedOutput) {
        int count = 0;
        for (GTRecipe recipe : recipes) {
            if (FlintBlockCompressorRecipeShape
                .isTargetRecipe(recipe.mInputs, recipe.mOutputs, Items.flint, expectedOutput)) {
                count++;
            }
        }
        return count;
    }

    /** The first recipe in the map with the flint block recipe's inputs and output, or {@code null}. */
    private static GTRecipe firstMatch(Collection<GTRecipe> recipes, ItemStack expectedOutput) {
        for (GTRecipe recipe : recipes) {
            if (FlintBlockCompressorRecipeShape
                .isTargetRecipe(recipe.mInputs, recipe.mOutputs, Items.flint, expectedOutput)) {
                return recipe;
            }
        }
        return null;
    }
}
