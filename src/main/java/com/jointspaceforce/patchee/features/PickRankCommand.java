package com.jointspaceforce.patchee.features;

import java.util.List;

import net.minecraft.command.CommandBase;
import net.minecraft.command.CommandException;
import net.minecraft.command.ICommandSender;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.util.ChatComponentText;
import net.minecraft.util.EnumChatFormatting;

import org.apache.logging.log4j.Logger;

/**
 * {@code /pickrank} — a player picks which of their own earned ServerUtilities
 * rank tags is shown in chat.
 *
 * <p>
 * The command is registered at {@code FMLServerStartingEvent}, is usable by
 * every player ({@code getRequiredPermissionLevel() == 0}), and does no work of
 * its own beyond talking to a {@link PickRankBackend} and
 * {@link PickRank}. The only ranks it will accept are the ones the caller's own
 * ServerUtilities {@code PlayerRank.getActualParents()} returns, so an ordinary
 * player can never select the admin or staff tag. An operator keeps that same
 * earned list untouched — the operator flag only stops the Novice removal — so
 * any earned rank, Novice and the admin tag included, can be shown.
 */
public final class PickRankCommand extends CommandBase {

    private final PickRankBackend backend;
    private final Logger log;

    public PickRankCommand(PickRankBackend backend, Logger log) {
        this.backend = backend;
        this.log = log;
    }

    @Override
    public String getCommandName() {
        return PickRank.COMMAND;
    }

    @Override
    public List<String> getCommandAliases() {
        return PickRank.ALIASES;
    }

    @Override
    public String getCommandUsage(ICommandSender sender) {
        return "/pickrank [list|<rank>|auto]";
    }

    /** Every player may use it, including a brand-new non-op player. */
    @Override
    public int getRequiredPermissionLevel() {
        return 0;
    }

    @Override
    public boolean canCommandSenderUseCommand(ICommandSender sender) {
        return true;
    }

    @Override
    public void processCommand(ICommandSender sender, String[] args) throws CommandException {
        if (!(sender instanceof EntityPlayerMP)) {
            throw new CommandException("Only a player can pick a rank tag.");
        }
        EntityPlayerMP player = (EntityPlayerMP) sender;
        if (args != null && args.length > 1) {
            throw new CommandException(getCommandUsage(sender));
        }
        if (!backend.available()) {
            send(
                player,
                EnumChatFormatting.RED
                    + "ServerUtilities ranks are not active right now, so no rank tag can be picked.");
            return;
        }

        String name = player.getCommandSenderName();
        try {
            handle(name, isOperator(player), args, message -> send(player, message));
        } catch (Exception | LinkageError failed) {
            log.error("[PickRank] could not read or save ServerUtilities ranks for {}", name, failed);
            send(
                player,
                EnumChatFormatting.RED
                    + "Could not read or save your rank tags. Nothing was changed; see the server log.");
        }
    }

    /**
     * The command's work without a Minecraft sender, so the list / pick / reset /
     * refusal wiring can be unit-tested with a fake backend. Throws only backend
     * failures; the caller turns those into one red line.
     *
     * @param operator true when the caller is a server operator, whose list keeps
     *                 the Novice rung
     */
    void handle(String name, boolean operator, String[] args, MessageSink out) throws Exception {
        String current = PickRank.effectiveFormat(operator, backend.currentFormat(name), backend.noviceFormat(name));
        List<PickRank.RankChoice> choices = PickRank.pickable(backend.earnedRanks(name), operator);
        String word = "";
        if (args != null && args.length > 0 && args[0] != null) {
            word = args[0].trim();
        }
        if (word.isEmpty() || "list".equalsIgnoreCase(word)) {
            for (String line : PickRank.listLines(name, choices, current, operator)) {
                out.send(line);
            }
            return;
        }
        PickRank.Result result = PickRank.select(name, choices, word, current, operator);
        if (result.ok && result.newFormat != null) {
            if (result.newFormat.isEmpty()) {
                backend.reset(name);
            } else {
                backend.apply(name, result.newFormat);
            }
        }
        String colour = result.ok ? EnumChatFormatting.GREEN.toString() : EnumChatFormatting.RED.toString();
        for (String line : result.messages) {
            out.send(colour + line);
        }
    }

    /** Receives one already-coloured chat line; the command adapter turns it into a chat component. */
    @FunctionalInterface
    interface MessageSink {

        void send(String message);
    }

    /**
     * Completes {@code list}, {@code auto} and only the caller's own earned
     * rank ids. A non-player sender or a rank read failure offers nothing.
     */
    @Override
    public List<String> addTabCompletionOptions(ICommandSender sender, String[] args) {
        if (!(sender instanceof EntityPlayerMP)) {
            return null;
        }
        EntityPlayerMP player = (EntityPlayerMP) sender;
        boolean operator;
        try {
            operator = isOperator(player);
        } catch (Exception | LinkageError unreadable) {
            log.debug("[PickRank] could not answer tab completion", unreadable);
            return null;
        }
        return complete(player.getCommandSenderName(), operator, args);
    }

    /** Tab completion with the failure path isolated, so a broken backend answers null instead of throwing. */
    List<String> complete(String name, boolean operator, String[] args) {
        try {
            return PickRank.completions(PickRank.pickable(backend.earnedRanks(name), operator), args);
        } catch (Exception | LinkageError unreadable) {
            log.debug("[PickRank] could not read ranks for tab completion", unreadable);
            return null;
        }
    }

    /**
     * The server-operator answer for this command: the ops list plus vanilla's
     * level-2 permission, the same pair {@code /resetendfight} gates on. It must
     * never chat — {@code /help} and tab completion call it.
     */
    static boolean isOperator(EntityPlayerMP player) {
        return ServerOperator.mayUseLevelTwo(player, PickRank.COMMAND);
    }

    private static void send(EntityPlayerMP player, String message) {
        player.addChatMessage(new ChatComponentText(message));
    }
}
