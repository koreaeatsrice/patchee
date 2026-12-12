package com.jointspaceforce.patchee.features;

import java.util.Collections;
import java.util.List;

import net.minecraft.entity.player.EntityPlayerMP;

import org.apache.logging.log4j.Logger;

import com.jointspaceforce.patchee.core.Feature;
import com.jointspaceforce.patchee.core.Outcome;
import com.jointspaceforce.patchee.core.Step;
import com.jointspaceforce.patchee.core.reflect.Reflective;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.event.FMLServerStartingEvent;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.PlayerEvent.PlayerLoggedInEvent;
import cpw.mods.fml.relauncher.Side;

/**
 * Self-service display-rank picker for ServerUtilities.
 *
 * <p>
 * ServerUtilities has admin {@code /ranks} commands but no player command to
 * choose which of their own earned rank tags is shown in chat. This feature
 * adds {@code /pickrank} (aliases {@code /title}, {@code /ranktag}) for every
 * player: it lists the ranks the caller has actually earned and saves the
 * chosen rank's {@code serverutilities.chat.name_format} as the player's local
 * override. Because the list comes straight from
 * {@code PlayerRank.getActualParents()}, a player can never pick a rank they do
 * not have — the admin and staff tags are not choices for an ordinary player.
 * {@code /pickrank auto} removes the override and returns the player to the
 * automatic highest-priority tag.
 *
 * <p>
 * The Novice rung (rank id {@code player}) is the one earned tag a player who
 * is not an operator may not show, because it hides the playtime rank the
 * ladder has really given them; it is left out of their list, refused by name,
 * and cleared by {@link LoginGuard} if it was saved before this rule existed.
 * An operator may pick any rank this command can set, Novice included.
 *
 * <p>
 * Server-side only and soft on ServerUtilities: the command is registered at
 * {@code FMLServerStartingEvent} only when the master switch and this feature
 * are on and the ServerUtilities classes are present. A missing mod logs one
 * INFO skip and nothing else. There is no network channel and no client code;
 * a stock client sees the new chat tag because ServerUtilities formats chat on
 * the server.
 */
public final class PickRankFeature implements Feature {

    public static final String ID = "PickRank";

    /** ServerUtilities' ranks registry; its presence is the feature's target check. */
    public static final String TARGET_CLASS = "serverutils.ranks.Ranks";

    @Override
    public String id() {
        return ID;
    }

    @Override
    public String configKey() {
        return "enablePickRank";
    }

    @Override
    public boolean defaultEnabled() {
        return true;
    }

    @Override
    public String description() {
        return "Lets every player choose which of their OWN earned ServerUtilities rank tags is shown in chat: "
            + "/pickrank lists them, /pickrank <rank> picks one, /pickrank auto goes back to automatic. "
            + "Aliases: /title and /ranktag. A player can never pick a rank they have not earned, so the admin "
            + "and staff tags stay out of reach. Novice is not a choice for a player without operator rights — it "
            + "would hide their real playtime rank — and a saved tag that is still the Novice one is cleared on "
            + "login; an operator may pick any rank /pickrank can set. Needs ServerUtilities. Server-side only; "
            + "clients need nothing.";
    }

    @Override
    public String disabledMessage() {
        return "[PickRank] switched off in config/patchee.cfg — /pickrank is not registered";
    }

    @Override
    public String failureMessage() {
        return "[PickRank] failed — /pickrank was not registered; players' rank tags were left unchanged";
    }

    @Override
    public String targetClass() {
        return TARGET_CLASS;
    }

    @Override
    public String missingTargetMessage() {
        return "[PickRank] ServerUtilities is not installed — /pickrank not available";
    }

    @Override
    public List<Step> steps() {
        // The command itself is registered at FMLServerStartingEvent, when the
        // server exists. This step proves at postInit that the target mod is
        // present and that the feature was reached by the pipeline. On a client
        // the step must skip: the server owns chat formatting and registration.
        return Collections.singletonList(ctx -> {
            if (FMLCommonHandler.instance()
                .getSide() != Side.SERVER) {
                ctx.log()
                    .info(
                        "[PickRank] client - ServerUtilities rank tags are a server-side chat feature; nothing to do here");
                return Outcome.SKIPPED;
            }
            ctx.log()
                .info("[PickRank] ServerUtilities ranks API found — /pickrank registers when the server starts");
            return Outcome.APPLIED;
        });
    }

    /**
     * The one-line reason registration is skipped, or {@code null} when it
     * should go ahead. Order matters: the master switch explains everything.
     */
    public static String skipReason(boolean masterEnabled, boolean featureEnabled, boolean serverUtilitiesPresent) {
        if (!masterEnabled) {
            return "master switch is off";
        }
        if (!featureEnabled) {
            return "feature is switched off in config/patchee.cfg";
        }
        if (!serverUtilitiesPresent) {
            return "ServerUtilities is not installed";
        }
        return null;
    }

    /** True when ServerUtilities' ranks class can be loaded, without initialising it. */
    public static boolean serverUtilitiesPresent() {
        try {
            Class.forName(TARGET_CLASS, false, PickRankFeature.class.getClassLoader());
            return true;
        } catch (ClassNotFoundException | LinkageError absent) {
            return false;
        }
    }

    /**
     * Registers the command with the server, arms the login check and logs the
     * ARMED line. The active flag is checked on every command use instead of at
     * registration.
     */
    public static void register(FMLServerStartingEvent event, Logger log) {
        if (!serverUtilitiesPresent()) {
            log.info("[PickRank] ServerUtilities is not installed — /pickrank not registered");
            return;
        }
        ServerUtilitiesRankBackend backend = new ServerUtilitiesRankBackend(new Reflective());
        event.registerServerCommand(new PickRankCommand(backend, log));
        // These three lines need a running FML, so no unit test covers them: the
        // listener's shape is pinned in PickRankCommandTest and the smoke job
        // runs this registration on every build.
        FMLCommonHandler.instance()
            .bus()
            .register(new LoginGuard(backend, log));
        log.info(
            "[PickRank] ARMED — /pickrank (aliases /title, /ranktag) registered for every player; only their own earned ranks can be picked");
    }

    /**
     * Clears a stored Novice pick held by a player who is not an operator, on the
     * login where ServerUtilities would apply it. Removing the saved format sends
     * chat back to the player's own playtime rank. An operator keeps theirs.
     *
     * <p>
     * Registered on FML's event bus when the command is registered, and inert
     * while ServerUtilities' ranks are not usable. A broken read is one warning
     * line, never a failed login.
     */
    public static final class LoginGuard {

        private final PickRankBackend backend;
        private final Logger log;

        LoginGuard(PickRankBackend backend, Logger log) {
            this.backend = backend;
            this.log = log;
        }

        @SubscribeEvent
        public void onPlayerLogin(PlayerLoggedInEvent event) {
            if (!(event.player instanceof EntityPlayerMP)) {
                return;
            }
            EntityPlayerMP player = (EntityPlayerMP) event.player;
            String name = player.getCommandSenderName();
            try {
                if (check(name, PickRankCommand.isOperator(player))) {
                    log.info(
                        "[PickRank] cleared a stored Novice tag for non-operator {} — chat shows their own rank again",
                        name);
                }
            } catch (Exception | LinkageError broken) {
                log.warn("[PickRank] could not check the stored rank tag for {} on login", name, broken);
            }
        }

        /**
         * The check without a Minecraft sender, so the apply-time rule is
         * unit-tested with a fake backend.
         *
         * @return true when a stored Novice pick was cleared
         */
        boolean check(String name, boolean operator) throws Exception {
            if (!backend.available()) {
                return false;
            }
            if (!PickRank.dropStoredNovicePick(operator, backend.currentFormat(name), backend.noviceFormat(name))) {
                return false;
            }
            backend.reset(name);
            return true;
        }
    }
}
