package com.jointspaceforce.patchee.features;

import java.util.Collections;
import java.util.List;

import org.apache.logging.log4j.Logger;

import com.jointspaceforce.patchee.core.Feature;
import com.jointspaceforce.patchee.core.Outcome;
import com.jointspaceforce.patchee.core.Step;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.event.FMLServerStartingEvent;
import cpw.mods.fml.relauncher.Side;

/**
 * Operator-only {@code /resetendfight}: puts Hardcore Ender Expansion's dragon
 * fight back into a fresh state in the End, in place.
 *
 * <p>
 * The command clears the old exit portal and egg, rebuilds the healing crystals
 * on their leftover bedrock anchors, spawns a fresh dragon at 0 128 0, resets
 * HEE's {@code DragonSavefile} fight state and forces that save to disk. It
 * refuses while a dragon is still alive, and a non-operator learns nothing
 * about the world at all. No chunk, region file or dimension is ever wiped.
 *
 * <p>
 * It needs HEE: without it the command is registered but only says so, and the
 * pipeline's target gate logs the missing class once. Server-side only; a
 * client does nothing.
 */
public final class EndFightResetFeature implements Feature {

    public static final String ID = "EndFightReset";

    @Override
    public String id() {
        return ID;
    }

    @Override
    public String configKey() {
        return "enableEndFightResetCommand";
    }

    @Override
    public boolean defaultEnabled() {
        return true;
    }

    @Override
    public String description() {
        return "Server operators only: /resetendfight puts Hardcore Ender Expansion's dragon fight back in the End "
            + "without wiping the dimension. It clears the old exit portal and egg, rebuilds the healing crystals on "
            + "their bedrock anchors, spawns a fresh dragon at 0 128 0, and resets HEE's fight save state. It refuses "
            + "while a dragon is still alive, and a destroyed crystal's cosmetic break type cannot be recovered, so "
            + "rebuilt crystals use BLAST (or BARS where the iron-bar rim survived). Needs Hardcore Ender Expansion.";
    }

    @Override
    public String disabledMessage() {
        return "[EndFightReset] switched off in config/patchee.cfg — /resetendfight is not registered";
    }

    @Override
    public String failureMessage() {
        return "[EndFightReset] boot check failed — the command is still registered at server start";
    }

    @Override
    public String targetClass() {
        return EndFightReset.TARGET_CLASS;
    }

    @Override
    public String missingTargetMessage() {
        return "[EndFightReset] Hardcore Ender Expansion is not installed — /resetendfight cannot reset the fight";
    }

    @Override
    public List<Step> steps() {
        // The command itself is registered at FMLServerStartingEvent, when the
        // server exists. This step only proves the feature was reached by the
        // pipeline. On a client the step must skip: DIM1 lives on the server.
        return Collections.singletonList(ctx -> {
            if (FMLCommonHandler.instance()
                .getSide() != Side.SERVER) {
                ctx.log()
                    .info("[EndFightReset] client - the End fight is server-side; nothing to do here");
                return Outcome.SKIPPED;
            }
            ctx.log()
                .info(
                    "[EndFightReset] Hardcore Ender Expansion found — /resetendfight registers when the server starts");
            return Outcome.APPLIED;
        });
    }

    /** True when HEE's dragon class can be loaded, without initialising it. */
    public static boolean heePresent() {
        try {
            Class.forName(EndFightReset.TARGET_CLASS, false, EndFightResetFeature.class.getClassLoader());
            return true;
        } catch (ClassNotFoundException | LinkageError absent) {
            return false;
        }
    }

    /**
     * The one-line reason registration is skipped, or {@code null} when it
     * should go ahead. Order matters: the master switch explains everything.
     */
    public static String skipReason(boolean masterEnabled, boolean featureEnabled) {
        if (!masterEnabled) {
            return "master switch is off";
        }
        if (!featureEnabled) {
            return "feature is switched off in config/patchee.cfg";
        }
        return null;
    }

    /**
     * Registers the command with the server and logs the ARMED line. It is
     * registered even when HEE is absent, so an operator gets the plain
     * "requires HEE" chat line instead of a silent unknown command.
     */
    public static void register(FMLServerStartingEvent event, Logger log) {
        event.registerServerCommand(new EndFightResetCommand(new HeeEndFightBackend(), log));
        log.info("[EndFightReset] ARMED — /resetendfight registered for server operators only");
    }
}
