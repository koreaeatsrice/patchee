package com.jointspaceforce.patchee.features;

import java.util.Collections;
import java.util.List;

import com.jointspaceforce.patchee.core.Feature;
import com.jointspaceforce.patchee.core.Outcome;
import com.jointspaceforce.patchee.core.Step;
import com.jointspaceforce.patchee.core.Toggles;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.relauncher.Side;

/**
 * Overrides NEI's F7 light/mob-spawn overlay threshold, on the client.
 *
 * <p>
 * NEI's overlay marks blocks whose light is below a hardcoded threshold
 * (comparison constant {@code 8}: light 0-7 is marked, 8 or more is not). The
 * owner wants marks only in pitch darkness. The value is a literal inside a
 * private method
 * ({@code codechicken.nei.moboverlay.MobOverlayScan$Column#getSpawnMode(int)},
 * NEI 2.8.176+) with no config key, no server sync and no hook, so the only way
 * to change it is to change that literal.
 *
 * <p>
 * That is done by {@link com.jointspaceforce.patchee.asm.LightOverlayTransformer},
 * a coremod that rewrites the two comparison constants while NEI's class loads —
 * the same two-operand change a person makes by hand with a hex editor, with no
 * call injected and no method added. This feature exists to own the config
 * switch ({@code enableLightOverlayTweak}) and the boot line; it contributes no
 * pipeline work of its own.
 *
 * <p>
 * The threshold gates the overlay NEI draws by default (a colour grid) as well
 * as the X style. Which look NEI uses is its own style option; this feature does
 * not choose one and adds no second style switch.
 *
 * <p>
 * Consequence, stated plainly: only players who have Patchee installed on their
 * client get this. A player without it sees NEI's stock overlay. The server jar
 * is not involved.
 */
public final class LightOverlayFeature implements Feature {

    public static final String ID = "LightOverlay";

    @Override
    public String id() {
        return ID;
    }

    @Override
    public String configKey() {
        return LightOverlaySettings.MASTER_KEY;
    }

    @Override
    public boolean defaultEnabled() {
        return LightOverlaySettings.DEFAULT_ENABLED;
    }

    @Override
    public String description() {
        return "Feature: make NEI's F7 light overlay mark only pitch-dark blocks (light level "
            + LightOverlaySettings.DEFAULT_MAX_LIGHT
            + "), instead of NEI's fixed levels. true = on a client that has Patchee installed the overlay marks only "
            + "at light level lightOverlay.maxLightNormal and below; false = NEI's overlay is left exactly as it "
            + "ships. The overlay's look is NEI's own style option (default colour grid, or the X style). "
            + "Client-side only: players without Patchee never see a change.";
    }

    @Override
    public String disabledMessage() {
        return "[LightOverlay] disabled in config — NEI's F7 overlay left as stock";
    }

    @Override
    public String failureMessage() {
        return "[LightOverlay] failed — NEI's F7 overlay left as stock";
    }

    /** The class transformer handles a missing NEI by itself, so there is no boot-time target gate here. */
    @Override
    public String targetClass() {
        return null;
    }

    @Override
    public String missingTargetMessage() {
        return null;
    }

    @Override
    public List<Step> steps() {
        return Collections.singletonList(armedStep());
    }

    /**
     * One loud boot line with the effective light level, on the client only —
     * the side the patch can act on. The transformer reports the patch itself.
     * An older NEI (or no NEI) never defines the class this patch edits, so
     * nothing is patched and this line is the only trace.
     */
    private Step armedStep() {
        return ctx -> {
            if (FMLCommonHandler.instance()
                .getSide() != Side.CLIENT) {
                return Outcome.SKIPPED;
            }
            Toggles toggles = ctx.toggles();
            ctx.log()
                .info(
                    "[LightOverlay] armed — on NEI 2.8.176 or newer, the F7 overlay marks light <= {} (every dimension). "
                        + "Applied while NEI's class loads; client-side, so only clients running Patchee see it",
                    LightOverlayThreshold.clampMaxLight(toggles.lightOverlayMaxNormal()));
            return Outcome.APPLIED;
        };
    }
}
