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
        return "Feature: in a Galacticraft dimension Galacticraft subtracts its own planet pull after the suit has "
            + "written motionY, so a held hover sinks: the Moon pulls 0.018, the orbit 0.005, the Overworld pulls "
            + FlightGravity.STOCK_GRAVITY
            + ". While the player is off the ground with a hover-mode chestplate (IC2 Quantum or Jetpack, GraviSuite "
            + "GraviChestPlate levitation or Advanced Jetpack hover) or with creative flight on, the planet pull is "
            + "replaced by the Overworld pull, "
            + FlightGravity.STOCK_GRAVITY
            + ", so the suit flies exactly as it does in the Overworld. The Overworld, the Nether, the End, walking "
            + "and falling without hover are untouched: the check sits inside Galacticraft's provider branch. true = "
            + "the planet pull is replaced during engaged flight; on the ground it is unchanged, so walking and "
            + "jumping are the same. false = Galacticraft's own pull (the stock behaviour). Applied while the class "
            + "loads, on both sides.";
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
                    "[FlightGravityCancel] armed — in a Galacticraft dimension the planet pull is replaced by the "
                        + "Overworld pull (0.08) while the player is off the ground with a hover-mode chestplate or "
                        + "creative flight on; the Moon pulls 0.018 and the orbit 0.005; the Overworld, Nether and "
                        + "End are untouched");
            return Outcome.APPLIED;
        };
    }
}
