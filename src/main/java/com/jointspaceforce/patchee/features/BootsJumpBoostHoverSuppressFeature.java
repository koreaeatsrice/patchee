package com.jointspaceforce.patchee.features;

import java.util.Collections;
import java.util.List;

import com.jointspaceforce.patchee.core.Feature;
import com.jointspaceforce.patchee.core.Outcome;
import com.jointspaceforce.patchee.core.Step;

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
        return "Feature: Thaumcraft's Boots of the Traveler add 0.275 to the player's vertical motion on every jump. "
            + "While a hover mode is on, that jump impulse is 0.0, so jumping does not lift a held hover. true = "
            + "the impulse is 0.0 during hover mode and unchanged otherwise. Step height, forward push, jump factor "
            + "and fall-distance trim are untouched either way. false = Thaumcraft's own impulse (the stock "
            + "behaviour). Walking, plain jetpack flight with hover off and non-hover GraviSuite flight keep the "
            + "boost. Applied while the class loads, on both sides.";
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
     * One loud boot line, and only when the transformer really rewrote the handler this
     * boot — a class whose shape was refused must not report "armed".
     */
    private Step armedStep() {
        return ctx -> {
            if (!BootsJumpBoost.patched()) {
                ctx.log()
                    .info(
                        "[BootsJumpBoostHoverSuppress] Thaumcraft's EventHandlerEntity class was not patched this boot "
                            + "(Thaumcraft absent, or its playerJumps has a shape this patch does not know — see the "
                            + "[BootsJumpBoostHoverSuppress] line above); the jump impulse is unchanged");
                return Outcome.SKIPPED;
            }
            ctx.log()
                .info(
                    "[BootsJumpBoostHoverSuppress] armed — the Boots of the Traveler jump impulse (0.275) is 0.0 while "
                        + "hover mode is on; step height, forward push, jump factor and fall-distance trim are "
                        + "untouched");
            return Outcome.APPLIED;
        };
    }
}
