package com.jointspaceforce.patchee.features;

import net.minecraft.command.CommandBase;
import net.minecraft.command.CommandException;
import net.minecraft.command.ICommandSender;
import net.minecraft.command.WrongUsageException;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.ChatComponentText;

import org.apache.logging.log4j.Logger;

/**
 * {@code /resetendfight} — an operator rebuilds HEE's dragon fight in place.
 *
 * <p>
 * The command only adapts a Minecraft sender to {@link EndFightReset}: the
 * rules and the backend call live there, so the hard non-op gate is unit-tested
 * without a server. Permission level 2 is the vanilla operator level, and a
 * player who is not a server op is refused explicitly on top of it.
 */
public final class EndFightResetCommand extends CommandBase {

    private final EndFightResetBackend backend;
    private final Logger log;

    public EndFightResetCommand(EndFightResetBackend backend, Logger log) {
        this.backend = backend;
        this.log = log;
    }

    @Override
    public String getCommandName() {
        return EndFightReset.COMMAND;
    }

    @Override
    public String getCommandUsage(ICommandSender sender) {
        return "/resetendfight";
    }

    @Override
    public int getRequiredPermissionLevel() {
        return 2;
    }

    /**
     * Vanilla calls this from `/help` and tab-complete, so a permission
     * predicate must never chat: it only answers yes or no. The refusal line
     * lives in {@link #processCommand}.
     */
    @Override
    public boolean canCommandSenderUseCommand(ICommandSender sender) {
        if (sender instanceof EntityPlayerMP) {
            // Both gates: a real server op AND vanilla's own level-2 answer, so a
            // level-1 or de-opped player is refused.
            return isServerOp((EntityPlayerMP) sender) && super.canCommandSenderUseCommand(sender);
        }
        return super.canCommandSenderUseCommand(sender);
    }

    @Override
    public void processCommand(ICommandSender sender, String[] args) throws CommandException {
        if (args.length != 0) {
            throw new WrongUsageException(getCommandUsage(sender));
        }
        boolean player = sender instanceof EntityPlayerMP;
        boolean op = !player || isServerOp((EntityPlayerMP) sender);
        if (!EndFightReset.mayUse(player, op)) {
            reply(sender, EndFightReset.Decision.NOT_OP.message);
            return;
        }
        try {
            EndFightReset.Result result = EndFightReset.execute(op, backend);
            for (String line : result.messages) {
                reply(sender, line);
            }
            if (result.report != null) {
                log.info("[EndFightReset] {} (by {})", result.report.summary(), sender.getCommandSenderName());
            }
        } catch (Exception | LinkageError failure) {
            log.error("[EndFightReset] reset failed", failure);
            reply(sender, "The Ender fight reset failed. See the server log; the world may be partly reset.");
        }
    }

    /** The vanilla "is this player opped" check; console and command blocks never reach it. */
    static boolean isServerOp(EntityPlayerMP player) {
        MinecraftServer server = MinecraftServer.getServer();
        return server != null && server.getConfigurationManager()
            .func_152596_g(player.getGameProfile());
    }

    private static void reply(ICommandSender sender, String text) {
        sender.addChatMessage(new ChatComponentText(text));
    }
}
