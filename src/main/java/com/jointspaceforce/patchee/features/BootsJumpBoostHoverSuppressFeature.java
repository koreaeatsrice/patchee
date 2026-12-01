package com.jointspaceforce.patchee.features;

import java.util.Collections;
import java.util.List;

import com.jointspaceforce.patchee.core.Feature;
import com.jointspaceforce.patchee.core.Outcome;
import com.jointspaceforce.patchee.core.Step;

import cpw.mods.fml.common.Loader;

/**
 * Drops Thaumcraft's Boots of the Traveler jump impulse while hover mode is on.
 *
 * <p>
 * {@code EventHandlerEntity.playerJumps} adds {@value BootsJumpBoost#STOCK_BOOST} to
 * {@code motionY} on every jump while the boots are worn. That impulse is additive, so
 * it also fires during a held hover and lifts it. This patch replaces the literal with
 * a call to {@code BootsJumpBoostHooks.jumpBoost(player)}, which answers {@code 0.0}
 * while hover mode is on and the stock impulse otherwise.
 * {@link com.jointspaceforce.patchee.asm.BootsJumpBoostTransformer} does it while the
 * class loads; this feature owns the config switch
 * ({@code enableBootsJumpBoostHoverSuppress}) and the boot line.
 *
 * <p>
 * Only the jump impulse is gated. Step height, forward push, jump factor and
 * fall-distance trim are not touched.
 *
 * <p>
 * Thaumcraft's handler is loaded on both sides, so the patch is applied on both sides.
 * Put the same jar on both sides so the two agree.
 */
public final class BootsJumpBoostHoverSuppressFeature implements Feature {

    public static final String ID = BootsJumpBoost.ID;

    @Override
    public String id() {
        return ID;
    }

    @Override
    public String configKey() {
        return BootsJumpBoost.KEY;
    }

    @Override
    public boolean defaultEnabled() {
        return BootsJumpBoost.DEFAULT_ENABLED;
    }

    @Override
    public String description() {
        return "Feature: Thaumcraft's Boots of the Traveler add 0.275 to motionY on a jump "
            + "(EventHandlerEntity.playerJumps), and jump() only runs while the player is on the ground, so while "
            + "hover mode is on every ground jump loses that impulse. With hover off — plain jetpack flight with "
            + "hover off, non-hover GraviSuite flight and walking with hover off included — the value stays "
            + "0.2750000059604645, bit-identical. Step height, the forward push (0.055 on the ground, 0.01375 in "
            + "water), the jump factors 0.05 and 0.03 and the fall-distance trim of 0.25 are untouched either way. "
            + "LivingJumpEvent is raised on both sides and the client runs it for the local player too, so the "
            + "handler is patched on both sides. true = the impulse is 0.0 during hover mode. false = Thaumcraft's "
            + "own impulse (the stock behaviour). Hover state is read from the chestplate's own NBT key, so an item "
            + "that stores its mode under another key is not covered.";
    }

    @Override
    public String disabledMessage() {
        return "[BootsJumpBoostHoverSuppress] disabled in config — Thaumcraft's jump impulse left as stock";
    }

    @Override
    public String failureMessage() {
        return "[BootsJumpBoostHoverSuppress] failed — Thaumcraft's jump impulse left as stock";
    }

    /** The transformer handles a missing Thaumcraft by itself, so there is no boot-time target gate here. */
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
     * One loud boot line, with three outcomes. It stays quiet about success until the transformer
     * really rewrote the handler this boot, tells the truth when the shape was refused, and
     * tells a missing Thaumcraft apart from a class that has simply not loaded yet. The mod id
     * check does not load {@code EventHandlerEntity}; it only answers whether the jar is there.
     */
    private Step armedStep() {
        return ctx -> {
            if (BootsJumpBoost.patched()) {
                ctx.log()
                    .info(
                        "[BootsJumpBoostHoverSuppress] armed — the Boots of the Traveler 0.275 jump impulse is 0.0 while "
                            + "hover mode is on (jump() only runs on the ground, so every ground jump loses it); step "
                            + "height, forward push, jump factors and the fall-distance trim are untouched, and with "
                            + "hover off the impulse stays 0.2750000059604645");
                return Outcome.APPLIED;
            }
            if (BootsJumpBoost.refused()) {
                ctx.log()
                    .info(
                        "[BootsJumpBoostHoverSuppress] failed — EventHandlerEntity was seen this boot and its playerJumps "
                            + "is not the shape this patch knows (the shape dump is the "
                            + "[BootsJumpBoostHoverSuppress] ERROR line above); the jump impulse is unchanged");
                return Outcome.FAILED;
            }
            if (!Loader.isModLoaded("Thaumcraft")) {
                ctx.log()
                    .info(
                        "[BootsJumpBoostHoverSuppress] Thaumcraft is not installed — EventHandlerEntity was never seen, so "
                            + "the patch did not apply and the jump impulse stays stock");
                return Outcome.SKIPPED;
            }
            ctx.log()
                .info(
                    "[BootsJumpBoostHoverSuppress] EventHandlerEntity has not loaded yet this boot — the transformer "
                        + "logs when it lands, and until then the jump impulse is unchanged");
            return Outcome.SKIPPED;
        };
    }
}
