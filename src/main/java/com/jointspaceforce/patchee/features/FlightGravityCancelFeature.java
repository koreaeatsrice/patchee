package com.jointspaceforce.patchee.features;

import java.util.Collections;
import java.util.List;

import com.jointspaceforce.patchee.core.Feature;
import com.jointspaceforce.patchee.core.Outcome;
import com.jointspaceforce.patchee.core.Step;

/**
 * Replaces Galacticraft's planet pull with the Overworld's while the player is holding a hover flight.
 *
 * <p>
 * Galacticraft applies a planet's gravity by calling
 * {@code WorldUtil.getGravityForEntity(entity)} in place of vanilla's
 * {@code motionY -= 0.08}. Hover mode writes its own vertical motion every armor tick,
 * and the pull is subtracted afterwards, so a held hover sinks. This patch inserts a
 * check inside the helper's Galacticraft branch: while the player is off the ground
 * with hover mode on in the chest slot or creative flight engaged, the Galacticraft
 * pull is replaced by the Overworld's {@code 0.08}.
 * {@link com.jointspaceforce.patchee.asm.FlightGravityTransformer} does it while the
 * class loads; this feature owns the config switch
 * ({@code enableFlightGravityCancel}) and the boot line.
 *
 * <p>
 * The Overworld, the Nether and the End are not affected: the check sits after the
 * provider test's {@code ifeq}, and those three dimensions take that branch.
 *
 * <p>
 * Galacticraft's helper is loaded on both sides, so the patch is applied on both
 * sides. Put the same jar on both sides so the two agree.
 */
public final class FlightGravityCancelFeature implements Feature {

    public static final String ID = FlightGravity.ID;

    @Override
    public String id() {
        return ID;
    }

    @Override
    public String configKey() {
        return FlightGravity.KEY;
    }

    @Override
    public boolean defaultEnabled() {
        return FlightGravity.DEFAULT_ENABLED;
    }

    @Override
    public String description() {
        return "Feature: Galacticraft's mixin replaces vanilla's motionY -= 0.08 in moveEntityWithHeading with "
            + "motionY -= WorldUtil.getGravityForEntity(this), so the pull is 0.062 on the Moon (0.018 taken off), "
            + "0.075 in orbit (0.005) and the Overworld's "
            + FlightGravity.STOCK_GRAVITY
            + " in the Overworld (unchanged). While the player is off the ground with a hover-mode chestplate (IC2 "
            + "Quantum or Jetpack, GraviSuite GraviChestPlate levitation or Advanced Jetpack hover) or creative "
            + "flight on, the pull is replaced by the Overworld's "
            + FlightGravity.STOCK_GRAVITY
            + " and the IArmorGravity armor loop is skipped, so the stored motionY the next tick reads matches the "
            + "Overworld's; 0.0 was rejected because motionY would then decay only by 0.98 and the player would "
            + "rise about five blocks and hold altitude. Creative flight and levitation already restore motionY*0.6, "
            + "so that clause is defensive. The Overworld, the Nether, the End, walking and falling without hover "
            + "are untouched: the check sits inside Galacticraft's provider branch. true = the pull is replaced "
            + "during engaged flight; on the ground it is unchanged. false = Galacticraft's own pull "
            + "(the stock behaviour). Applied while the class loads, on both sides.";
    }

    @Override
    public String disabledMessage() {
        return "[FlightGravityCancel] disabled in config — Galacticraft's planet pull left as stock";
    }

    @Override
    public String failureMessage() {
        return "[FlightGravityCancel] failed — Galacticraft's planet pull left as stock";
    }

    /** The transformer handles a missing Galacticraft by itself, so there is no boot-time target gate here. */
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
     * One loud boot line, and only when the transformer really rewrote the helper this
     * boot — a class whose shape was refused must not report "armed".
     */
    private Step armedStep() {
        return ctx -> {
            if (!FlightGravity.patched()) {
                ctx.log()
                    .info(
                        "[FlightGravityCancel] Galacticraft's WorldUtil class was not patched this boot (Galacticraft "
                            + "absent, or its getGravityForEntity has a shape this patch does not know — see the "
                            + "[FlightGravityCancel] line above); the planet pull is unchanged");
                return Outcome.SKIPPED;
            }
            ctx.log()
                .info(
                    "[FlightGravityCancel] armed — in a Galacticraft dimension the pull is replaced by the "
                        + "Overworld's 0.08 while the player is off the ground with a hover-mode chestplate or "
                        + "creative flight on, and the IArmorGravity armor loop is skipped; the Moon pull (0.062, "
                        + "0.018 taken off) and the orbit pull (0.075, 0.005) are left as stock on the ground");
            return Outcome.APPLIED;
        };
    }
}
