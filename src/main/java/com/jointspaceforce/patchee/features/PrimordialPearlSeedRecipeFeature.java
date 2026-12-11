package com.jointspaceforce.patchee.features;

import java.util.Collections;
import java.util.List;

import com.jointspaceforce.patchee.core.Feature;
import com.jointspaceforce.patchee.core.Step;

/**
 * Adds the crafting-grid recipe that turns one Thaumcraft Primordial Pearl into
 * one 1/1/1 CropsNH Primordial Berry seed.
 *
 * <p>
 * The work lives in {@link PrimordialPearlSeedRecipe}. Both mods are optional:
 * the holder looks both items up at postInit. A mod that is not installed is one
 * INFO skip; a loaded mod whose item is missing is an ERROR and leaves the
 * recipe out, so a server without Thaumcraft or CropsNH still starts.
 */
public final class PrimordialPearlSeedRecipeFeature implements Feature {

    public static final String ID = "PrimordialPearlSeedRecipe";

    @Override
    public String id() {
        return ID;
    }

    @Override
    public String configKey() {
        return "enablePrimordialPearlSeedRecipe";
    }

    @Override
    public boolean defaultEnabled() {
        return true;
    }

    @Override
    public String description() {
        return "Feature: adds a crafting-grid recipe - 1 Thaumcraft Primordial Pearl (Eldritch Object, metadata 3) "
            + "-> 1 CropsNH Primordial Berry seed with 1/1/1 stats, already scanned. Needs Thaumcraft and CropsNH "
            + "(both ship with GT:NH). true = the recipe works. false = no recipe is added.";
    }

    @Override
    public String disabledMessage() {
        return "[PrimordialPearlSeedRecipe] disabled in config - no seed recipe added";
    }

    @Override
    public String failureMessage() {
        return "[PrimordialPearlSeedRecipe] failed - seed recipe NOT added";
    }

    @Override
    public String targetClass() {
        return null;
    }

    @Override
    public String missingTargetMessage() {
        return "[PrimordialPearlSeedRecipe] Thaumcraft or CropsNH is not installed - recipe skipped";
    }

    @Override
    public List<Step> steps() {
        return Collections.singletonList(PrimordialPearlSeedRecipe::apply);
    }
}
