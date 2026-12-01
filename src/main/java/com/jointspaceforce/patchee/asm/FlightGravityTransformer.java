package com.jointspaceforce.patchee.asm;

import net.minecraft.launchwrapper.IClassTransformer;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import com.jointspaceforce.patchee.features.FlightGravity;
import com.jointspaceforce.patchee.features.FlightGravityPatch;
import com.jointspaceforce.patchee.features.FlightGravitySettings;

/**
 * Applies the FlightGravity patch to Galacticraft's gravity helper as its class loads.
 *
 * <p>
 * One edit lives inside {@code WorldUtil.getGravityForEntity(Entity)}: right after the
 * {@code instanceof IGalacticraftWorldProvider} branch, a call to
 * {@code FlightGravityHooks.overworldPull(entity)} returns {@code 0.08} while the
 * player is off the ground with hover flight engaged, so the Galacticraft pull is
 * replaced by the Overworld's. The Overworld, the Nether and the End take that
 * branch's {@code ifeq} and return the stock {@code 0.08} without reaching the check.
 * See {@link FlightGravityPatch} for the byte-level detail.
 *
 * <p>
 * The switches are read while the class loads, which happens before Forge's config
 * system exists, so {@link FlightGravitySettings} parses {@code config/patchee.cfg}
 * itself. Galacticraft's class is loaded on both sides, so the patch is applied on
 * both sides.
 *
 * <p>
 * Every failure mode is soft and loud: a class that is not Galacticraft's is skipped
 * immediately, a Galacticraft whose shape is not recognised is reported at ERROR with
 * the instruction dump, marked refused through {@link FlightGravity#markRefused()} so the
 * boot line can tell a refusal from a class that has not loaded yet, and handed back
 * untouched, and any unexpected {@link Throwable} returns the original bytes and is not
 * counted as a refusal. This runs inside the class loader, where throwing would
 * take the game down, so it never throws.
 */
public class FlightGravityTransformer implements IClassTransformer {

    private static final Logger LOG = LogManager.getLogger("patchee");

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        // Runs for every class the loader sees: the name check comes first.
        if (basicClass == null) {
            return null;
        }
        if (!FlightGravityPatch.TARGET_CLASS.equals(transformedName) && !FlightGravityPatch.TARGET_CLASS.equals(name)) {
            return basicClass;
        }
        try {
            return patch(transformedName != null ? transformedName : name, basicClass);
        } catch (Throwable unexpected) {
            try {
                LOG.error(
                    "[FlightGravityCancel] unexpected failure while patching " + FlightGravityPatch.TARGET_CLASS
                        + " — Galacticraft's gravity helper left exactly as it ships",
                    unexpected);
            } catch (Throwable ignored) {
                // logging must not be the reason a class fails to load
            }
            return basicClass;
        }
    }

    private byte[] patch(String className, byte[] original) {
        FlightGravitySettings settings = FlightGravitySettings.current();
        String source = settings.fromFile() ? settings.path()
            : "the built-in defaults (" + settings.path() + " not read)";
        if (!settings.masterEnabled()) {
            LOG.info(
                "[FlightGravityCancel] the master switch is off in {} — Galacticraft's gravity helper left exactly as "
                    + "it ships",
                source);
            return original;
        }
        if (!settings.gravityCancelEnabled()) {
            LOG.info(
                "[FlightGravityCancel] the switch is off in {} — Galacticraft's gravity helper left exactly as it ships",
                source);
            return original;
        }

        FlightGravityPatch.Result result = FlightGravityPatch.apply(original);
        switch (result.state()) {
            case PATCHED:
                // Publish the real outcome before the boot line, so a refusal can
                // never be reported as "armed".
                FlightGravity.markPatched();
                LOG.info(
                    "[FlightGravityCancel] patched {} — in a Galacticraft dimension the planet pull is replaced by the "
                        + "Overworld pull (0.08) while the player is off the ground with hover mode or creative "
                        + "flight engaged. The Overworld, Nether and End take the provider ifeq and never reach the "
                        + "check. Switch from {}",
                    className,
                    source);
                return result.bytes();
            case ALREADY_PATCHED:
                // The hook is in the class, so the replacement is in force: say so.
                FlightGravity.markPatched();
                LOG.info("[FlightGravityCancel] {} already carries the hook — bytes unchanged", className);
                return original;
            default:
                // The class was seen and its shape is not the one this patch knows: publish
                // that so the boot line says "refused" instead of "not loaded yet". A
                // Throwable is not a refusal — it is already soft and logged above.
                FlightGravity.markRefused();
                LOG.error(
                    "[FlightGravityCancel] {} does not have the shape this patch knows — Galacticraft's gravity helper "
                        + "left exactly as it ships ({}). Expected one static {} method with one instanceof {} test "
                        + "followed by an IFEQ.",
                    className,
                    result.detail(),
                    FlightGravityPatch.METHOD_NAME + FlightGravityPatch.METHOD_DESC,
                    FlightGravityPatch.PROVIDER_INTERFACE);
                LOG.error("[FlightGravityCancel] observed shape: {}", FlightGravityPatch.dump(original));
                return original;
        }
    }
}
