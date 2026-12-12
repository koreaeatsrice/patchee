package com.jointspaceforce.patchee.features;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.server.MinecraftServer;

/**
 * The one server-operator answer both operator-gated commands use, so
 * {@code /resetendfight} and the operator half of {@code /pickrank} cannot
 * drift apart.
 *
 * <p>
 * {@link #isOperator(EntityPlayerMP)} is the vanilla ops-list check
 * ({@code ServerConfigurationManager.func_152596_g}). A level-2 command gets
 * the same answer from {@code CommandBase.canCommandSenderUseCommand}; a
 * command that is open to every player, like {@code /pickrank}, asks
 * {@link #mayUseLevelTwo(EntityPlayerMP, String)} instead, which is the ops
 * list AND vanilla's own permission-level-2 answer.
 */
final class ServerOperator {

    /** Vanilla's operator permission level. */
    static final int OPERATOR_LEVEL = 2;

    private ServerOperator() {}

    /** True when the server's ops list contains this player; a null player or server answers false. */
    static boolean isOperator(EntityPlayerMP player) {
        if (player == null) {
            return false;
        }
        MinecraftServer server = MinecraftServer.getServer();
        return server != null && server.getConfigurationManager()
            .func_152596_g(player.getGameProfile());
    }

    /** The ops list AND vanilla's level-2 answer for {@code command}; both must agree. */
    static boolean mayUseLevelTwo(EntityPlayerMP player, String command) {
        return isOperator(player) && player.canCommandSenderUseCommand(OPERATOR_LEVEL, command);
    }
}
