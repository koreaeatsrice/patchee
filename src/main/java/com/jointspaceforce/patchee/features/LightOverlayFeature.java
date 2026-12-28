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
 * NEI's overlay marks blocks whose block light is below a hardcoded threshold
 * (comparison constant {@code 8}: block light 0-7 is marked, block light 8 or
 * more is not). The owner wants marks only on blocks with no block light
 * (block light 0). The value is a literal inside one private method of
 * {@code codechicken.nei.moboverlay.MobOverlayScan$Column}
 * (2.8.176-GTNH {@code getSpawnMode(int)}, 2.8.178-GTNH
 * {@code computeSpawnMode(int)}; located by bytecode shape) with no config key,
 * no server sync and no hook, so the only way to change it is to change that
 * literal.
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
 * The threshold applies to every NEI overlay style: X, CONNECTED, SQUARE and
 * PUFFERFISH. Which one NEI uses is its own style option; this feature does not
 * choose one and adds no second style switch. The look's colours stay NEI's:
 * yellow and red on X, CONNECTED and SQUARE; white and pink on PUFFERFISH.
 *
 * <p>
 * Consequence, stated plainly: only players who have Patchee installed on their
 * client get this. A player without it sees NEI's stock overlay. The server jar
 * is not involved: on a dedicated server the step logs one line and returns.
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
        return "Feature: make NEI's F7 light overlay mark only blocks with no block light (block light 0 by default), "
            + "instead of NEI's fixed levels. Only block light is gated: a torch stops a mark, a block under open "
            + "sky is still marked. true = on a client that has Patchee installed the overlay marks a block only "
            + "when its block light is lightOverlay.maxLightNormal (default "
            + LightOverlaySettings.DEFAULT_MAX_LIGHT
            + ") or lower; false = NEI's overlay is left exactly as it ships. The overlay's look is NEI's own "
            + "style option: X, CONNECTED, SQUARE or PUFFERFISH, with its yellow and red marks on the first "
            + "three and its white and pink marks on PUFFERFISH. Client-side only: players without Patchee never "
            + "see a change.";
    }

    @Override
    public String disabledMessage() {
        return "[LightOverlay] disabled in config — NEI's F7 overlay left as stock";
    }

    @Override
    public String failureMessage() {
        return "[LightOverlay] failed — NEI's F7 overlay left as stock";
    }

    /**
     * Stays null: the transformer skips a class it never sees, and {@link #armedStep()}
     * logs the one "not installed" line when the class is absent, so there is no separate
     * boot-time target gate wired here.
     */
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
     * One line per side. On a client: one loud boot line with the effective
     * light level. On a dedicated server: one INFO line saying the feature is
     * client-only, then {@code SKIPPED} — the side the patch can act on is the
     * only one that arms. The transformer reports the patch itself.
     *
     * <p>
     * The presence check reads this class's class loader for NEI's target class, so
     * the "armed" line only ever appears when the class this patch edits is really
     * there. If this NEI does not define that class — or NEI is not loaded at all — the
     * step logs one "not installed" line instead and never says "armed".
     *
     * <p>
     * The step proves the class exists and the level requested; the transformer
     * owns the patch outcome, so a shape mismatch shows up as its ERROR line, not
     * as a silent "armed".
     */
    private Step armedStep() {
        return ctx -> {
            if (FMLCommonHandler.instance()
                .getSide() != Side.CLIENT) {
                ctx.log()
                    .info("[LightOverlay] client-only — this server never loads NEI's overlay, nothing to do");
                return Outcome.SKIPPED;
            }
            if (!targetClassPresent(LightOverlayFeature.class.getClassLoader())) {
                ctx.log()
                    .info("[LightOverlay] MobOverlayScan$Column is not present — F7 overlay left as stock");
                return Outcome.SKIPPED;
            }
            Toggles toggles = ctx.toggles();
            ctx.log()
                .info(
                    "[LightOverlay] armed — F7 overlay threshold asked for light <= {} (every dimension); "
                        + "NEI's class is present, the transformer logs the patch result when it loads. "
                        + "Client-side: only clients running Patchee see it",
                    LightOverlayThreshold.clampMaxLight(toggles.lightOverlayMaxNormal()));
            return Outcome.APPLIED;
        };
    }

    /**
     * True when {@code loader} can resolve NEI's target class, the same lookup
     * the transformer does at load time. A missing class, a broken link or a
     * loader that refuses the name all mean the patch has nothing to edit.
     */
    static boolean targetClassPresent(ClassLoader loader) {
        try {
            Class.forName(LightOverlayPatch.TARGET_CLASS, false, loader);
            return true;
        } catch (ClassNotFoundException | LinkageError missing) {
            return false;
        }
    }
}
