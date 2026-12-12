package com.jointspaceforce.patchee.features;

import com.jointspaceforce.patchee.core.FeatureRegistry;

/**
 * The single registration point: every feature Patchee ships is listed here and
 * nowhere else. The config options, the boot banner fields and the patch
 * pipeline are all derived from this registry, so adding a feature means adding
 * one class and one line below.
 */
public final class PatcheeFeatures {

    private PatcheeFeatures() {}

    /** The registry, in run order. */
    public static FeatureRegistry standard() {
        FeatureRegistry registry = new FeatureRegistry();
        registry.register(new DollyFeature())
            .register(new MattockFeature())
            .register(new SuperTankFeature())
            .register(new GlassBreakFeature())
            .register(new VeinConfigFeature())
            .register(new PollutionConfigFeature())
            .register(new LightOverlayFeature())
            .register(new AuroraBreakFeature())
            .register(new GreenscreenHammerFeature())
            .register(new ArcticFurBreakFeature())
            .register(new TeamChunkCapFeature())
            .register(new PollutionVisualsFeature())
            .register(new FinalCastleBreakFeature())
            .register(new EnrichedFertilizerRecipeFeature())
            .register(new FlintBlockCompressorRecipeFeature())
            .register(new PrimordialPearlSeedRecipeFeature())
            .register(new FishTrapMovesFeature())
            .register(new GtppFishTrapFeature())
            .register(new ChestplateHoverLiftFeature())
            .register(new ChestplateHoldAltitudeFeature())
            .register(new ChestplateGroundGuardFeature())
            .register(new FlightGravityCancelFeature())
            .register(new BootsJumpBoostHoverSuppressFeature())
            .register(new PickRankFeature())
            .register(new EndFightResetFeature());
        registry.freeze();
        return registry;
    }
}
