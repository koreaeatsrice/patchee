package com.jointspaceforce.patchee.asm;

import net.minecraft.launchwrapper.IClassTransformer;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import com.jointspaceforce.patchee.features.BootsJumpBoost;
import com.jointspaceforce.patchee.features.BootsJumpBoostPatch;
import com.jointspaceforce.patchee.features.FlightGravitySettings;

/**
 * Applies the BootsJumpBoost patch to Thaumcraft's jump handler as its class loads.
 *
 * <p>
 * One edit lives inside {@code EventHandlerEntity.playerJumps(LivingJumpEvent)}: the
 * {@code ldc2_w 0.2750000059604645d} that Boots of the Traveler add to
 * {@code motionY} becomes a call to {@code BootsJumpBoostHooks.jumpBoost(player)}, so
 * the impulse is {@code 0.0} while hover mode is on. The boots keep their step height,
 * their forward push, their jump factor and their fall-distance trim. See
 * {@link BootsJumpBoostPatch} for the byte-level detail.
 *
 * <p>
 * The switches are read while the class loads, which happens before Forge's config
 * system exists, so {@link FlightGravitySettings} parses {@code config/patchee.cfg}
 * itself. Thaumcraft's class is loaded on both sides, so the patch is applied on both
 * sides.
 *
 * <p>
 * Every failure mode is soft and loud: a class that is not Thaumcraft's is skipped
 * immediately, a Thaumcraft whose shape is not recognised is reported at ERROR with
 * the instruction dump, marked refused through {@link BootsJumpBoost#markRefused()} so
 * the boot line can tell a refusal from a class that has not loaded yet, and handed back
 * untouched, and any unexpected {@link Throwable} returns the original bytes and is not
 * counted as a refusal. This runs inside the class loader, where throwing would
 * take the game down, so it never throws.
 */
public class BootsJumpBoostTransformer implements IClassTransformer {

    private static final Logger LOG = LogManager.getLogger("patchee");

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        // Runs for every class the loader sees: the name check comes first.
        if (basicClass == null) {
            return null;
        }
        if (!BootsJumpBoostPatch.TARGET_CLASS.equals(transformedName)
            && !BootsJumpBoostPatch.TARGET_CLASS.equals(name)) {
            return basicClass;
        }
        try {
            return patch(transformedName != null ? transformedName : name, basicClass);
        } catch (Throwable unexpected) {
            try {
                LOG.error(
                    "[BootsJumpBoostHoverSuppress] unexpected failure while patching "
                        + BootsJumpBoostPatch.TARGET_CLASS
                        + " — Thaumcraft's jump handler left exactly as it ships",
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
                "[BootsJumpBoostHoverSuppress] the master switch is off in {} — Thaumcraft's jump handler left exactly "
                    + "as it ships",
                source);
            return original;
        }
        if (!settings.bootsSuppressEnabled()) {
            LOG.info(
                "[BootsJumpBoostHoverSuppress] the switch is off in {} — Thaumcraft's jump handler left exactly as it "
                    + "ships",
                source);
            return original;
        }

        BootsJumpBoostPatch.Result result = BootsJumpBoostPatch.apply(original);
        switch (result.state()) {
            case PATCHED:
                // Publish the real outcome before the boot line, so a refusal can
                // never be reported as "armed".
                BootsJumpBoost.markPatched();
                LOG.info(
                    "[BootsJumpBoostHoverSuppress] patched {} — the Boots of the Traveler jump impulse ({}) is zero "
                        + "while hover mode is on, so a jump no longer lifts a held hover. Step height, forward push, "
                        + "jump factor and fall-distance trim are untouched. Switch from {}",
                    className,
                    BootsJumpBoostPatch.BOOST_CONSTANT,
                    source);
                return result.bytes();
            case ALREADY_PATCHED:
                // The hook is already in the class, so the impulse is gated: publish that,
                // or the boot line would say "not patched this boot" while the hook is in.
                BootsJumpBoost.markPatched();
                LOG.info("[BootsJumpBoostHoverSuppress] {} already carries the hook — bytes unchanged", className);
                return original;
            default:
                // The class was seen and its shape is not the one this patch knows: publish
                // that so the boot line says "refused" instead of "not loaded yet". A
                // Throwable is not a refusal — it is already soft and logged above.
                BootsJumpBoost.markRefused();
                LOG.error(
                    "[BootsJumpBoostHoverSuppress] {} does not have the shape this patch knows — Thaumcraft's jump "
                        + "handler left exactly as it ships ({}). Expected one {} method with one {} literal preceded "
                        + "by getfield {} on an aload.",
                    className,
                    result.detail(),
                    BootsJumpBoostPatch.METHOD_NAME + BootsJumpBoostPatch.METHOD_DESC,
                    BootsJumpBoostPatch.BOOST_CONSTANT,
                    BootsJumpBoostPatch.MOTION_Y_FIELD);
                LOG.error("[BootsJumpBoostHoverSuppress] observed shape: {}", BootsJumpBoostPatch.dump(original));
                return original;
        }
    }
}
