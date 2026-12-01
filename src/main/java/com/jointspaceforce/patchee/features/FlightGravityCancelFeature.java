package com.jointspaceforce.patchee.features;

import java.util.Collections;
import java.util.List;

import com.jointspaceforce.patchee.core.Feature;
import com.jointspaceforce.patchee.core.Outcome;
import com.jointspaceforce.patchee.core.Step;

import cpw.mods.fml.common.Loader;

/**
 * Replaces Galacticraft's planet pull with the Overworld's while the player is holding a hover flight.
 *
 * <p>
 * Galacticraft applies a planet's gravity by calling
 * {@code WorldUtil.getGravityForEntity(entity)} in place of vanilla's
 * {@code motionY -= 0.08}. The suit writes {@code motionY} from its armor tick, {@code moveEntity}
 * consumes it, then the pull is subtracted and {@code motionY} is scaled by {@code 0.98}. A tick in
 * which the hover clamp fires therefore moves the player the same distance in both worlds; only the
 * value stored for the next tick differs, and that stored value is what the suit's tuned damping
 * was written against. This patch inserts a check inside the helper's Galacticraft branch: while the
 * player is off the ground with hover mode on in the chest slot or creative flight engaged, the
 * Galacticraft pull is replaced by the Overworld's {@code 0.08}.
 * {@link com.jointspaceforce.patchee.asm.FlightGravityTransformer} does it while the
 * class loads; this feature owns the config switch
 * ({@code enableFlightGravityCancel}) and the boot line.
 *
 * <p>
 * Galacticraft returns {@code 0.08 - provider.getGravity()} in a Galacticraft dimension, so the
 * pull subtracted there is {@code 0.018} on the Moon (provider gravity {@code 0.062}) and
 * {@code 0.005} in orbit (provider gravity {@code 0.075}).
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
            + "motionY -= WorldUtil.getGravityForEntity(this), and that helper returns 0.08 - provider.getGravity() "
            + "in a Galacticraft dimension, so the pull subtracted is 0.018 on the Moon (provider gravity 0.062), "
            + "0.005 in orbit (provider gravity 0.075) and "
            + FlightGravity.STOCK_GRAVITY
            + " in the Overworld (unchanged). While the player is off the ground with a hover-mode chestplate (IC2 "
            + "Quantum or Jetpack, GraviSuite GraviChestPlate levitation or Advanced Jetpack hover) or creative "
            + "flight on, the pull is replaced by the Overworld's "
            + FlightGravity.STOCK_GRAVITY
            + " and the IArmorGravity armor loop is skipped. The suit writes motionY, moveEntity consumes it, then "
            + "the pull is subtracted and motionY is scaled by 0.98, so a clamped tick moves the player the same "
            + "distance in both worlds and only the stored next-tick value differs: idle hover moves 0.0 / -0.0176 "
            + "on alternate Moon ticks (average sink 0.0088, stored -0.0176 = (0 - 0.018) * 0.98) while the "
            + "Overworld moves 0.0 every tick and stores -0.0784, the sneak ramp from idle hover to the -0.2875 "
            + "sink takes about 20 ticks on the Moon against 5 in the Overworld, and after the patch the Moon "
            + "moves 0.0 every tick, stores -0.0784 and ramps in 5. The hover flag is the only signal every suit "
            + "shares, so "
            + "a flat suit or a switched-off jetpack keeps the replacement and falls at the Overworld pull, 0.08, "
            + "instead of the planet's 0.018 on the Moon and 0.005 in orbit. Replacing the pull with 0.0 was "
            + "rejected: motionY would then decay only by 0.98 from the 0.2875 climb, about 14.4 blocks of coast, "
            + "and the player would hold that altitude. Creative flight and levitation already restore "
            + "motionY*0.6, so that clause is defensive. The Overworld, the Nether, the End, walking and falling "
            + "without hover are untouched: the check sits inside Galacticraft's provider branch. true = the pull "
            + "is replaced during engaged flight; on the ground it is unchanged. false = Galacticraft's own pull "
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
     * One loud boot line, with three outcomes. It stays quiet about success until the transformer
     * really rewrote the helper this boot, tells the truth when the shape was refused, and tells
     * a missing Galacticraft apart from a class that has simply not loaded yet — Galacticraft
     * loads {@code WorldUtil} when the world or the server starts, which on a multiplayer client
     * is not this step and is never {@code serverStarting} (a client never fires that event).
     * The mod id check does not load {@code WorldUtil}; it only answers whether the jar is there.
     */
    private Step armedStep() {
        return ctx -> {
            if (FlightGravity.patched()) {
                ctx.log()
                    .info(
                        "[FlightGravityCancel] armed — in a Galacticraft dimension the pull is replaced by the "
                            + "Overworld's 0.08 while the player is off the ground with a hover-mode chestplate or "
                            + "creative flight on, and the IArmorGravity armor loop is skipped; without flight the "
                            + "Moon (pull 0.018) and the orbit (pull 0.005) are left as stock");
                return Outcome.APPLIED;
            }
            if (FlightGravity.refused()) {
                ctx.log()
                    .info(
                        "[FlightGravityCancel] failed — Galacticraft's WorldUtil was seen this boot and its "
                            + "getGravityForEntity is not the shape this patch knows (the shape dump is the "
                            + "[FlightGravityCancel] ERROR line above); the planet pull stays stock");
                return Outcome.FAILED;
            }
            if (!Loader.isModLoaded("GalacticraftCore")) {
                ctx.log()
                    .info(
                        "[FlightGravityCancel] Galacticraft is not installed — WorldUtil was never seen, so the patch "
                            + "did not apply and the planet pull stays stock");
                return Outcome.SKIPPED;
            }
            ctx.log()
                .info(
                    "[FlightGravityCancel] WorldUtil has not loaded yet this boot — it loads when the world or the "
                        + "server starts (a multiplayer client never fires serverStarting), which can be after this "
                        + "step; the transformer logs when it lands, and until then the planet pull is unchanged");
            return Outcome.SKIPPED;
        };
    }
}
