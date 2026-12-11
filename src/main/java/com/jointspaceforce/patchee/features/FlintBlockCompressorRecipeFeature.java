package com.jointspaceforce.patchee.features;

import java.util.Collections;
import java.util.List;

import com.jointspaceforce.patchee.core.Feature;
import com.jointspaceforce.patchee.core.Outcome;
import com.jointspaceforce.patchee.core.Step;

/**
 * Adds the GregTech Compressor recipe that turns nine vanilla flint into one
 * Chisel Block of Flint (metadata 0).
 *
 * <p>
 * The work lives in {@link FlintBlockCompressorRecipe}, one of the two Patchee
 * classes that touch GregTech. This feature never holds a GregTech type in a
 * field, a parameter or a return value: the step is a lambda that calls the
 * holder, and the holder class is loaded only when the step actually runs.
 * GregTech's absence is handled twice over - by the factory's missing-target
 * gate ({@link #targetClass()}) and again inside the holder - so a server
 * without GT simply logs the skip and carries on. Chisel is optional too: its
 * absence is one INFO skip inside the holder.
 *
 * <p>
 * The feature is config-gated ({@code enableFlintBlockCompressorRecipe}):
 * switched on (the default) the recipe exists in the Compressor; switched off
 * the block is left exactly as Chisel ships it, uncraftable.
 */
public final class FlintBlockCompressorRecipeFeature implements Feature {

    public static final String ID = "FlintBlockCompressorRecipe";

    @Override
    public String id() {
        return ID;
    }

    @Override
    public String configKey() {
        return "enableFlintBlockCompressorRecipe";
    }

    @Override
    public boolean defaultEnabled() {
        return true;
    }

    @Override
    public String description() {
        return "Feature: adds the GregTech Compressor recipe for Chisel's Block of Flint - 9 flint -> 1 "
            + "chisel:flintBlock (metadata 0) at 2 EU/t for 300 ticks, the same 9-items-into-one-block recipe "
            + "the pack uses for metal blocks. Chisel ships the block but no recipe. Needs GregTech and Chisel "
            + "(both ship with GT:NH). true = the recipe works. false = no recipe is added.";
    }

    @Override
    public String disabledMessage() {
        return "[FlintBlockCompressorRecipe] disabled in config - no flint block recipe added";
    }

    @Override
    public String failureMessage() {
        return "[FlintBlockCompressorRecipe] failed - flint block recipe NOT added";
    }

    @Override
    public String targetClass() {
        return "gregtech.api.recipe.RecipeMaps";
    }

    @Override
    public String missingTargetMessage() {
        return "[FlintBlockCompressorRecipe] GregTech is not installed - flint block recipe skipped";
    }

    @Override
    public List<Step> steps() {
        return Collections.singletonList(ctx -> {
            try {
                return FlintBlockCompressorRecipe.apply(ctx);
            } catch (Exception | LinkageError failure) {
                ctx.log()
                    .error("{}", failureMessage(), failure);
                return Outcome.FAILED;
            }
        });
    }
}
