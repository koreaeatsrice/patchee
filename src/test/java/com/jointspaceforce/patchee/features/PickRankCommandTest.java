package com.jointspaceforce.patchee.features;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import net.minecraft.command.CommandException;
import net.minecraft.command.ICommandSender;
import net.minecraft.util.ChatComponentText;
import net.minecraft.util.ChunkCoordinates;
import net.minecraft.util.IChatComponent;
import net.minecraft.world.World;

import org.apache.logging.log4j.LogManager;
import org.junit.jupiter.api.Test;

import com.jointspaceforce.patchee.core.reflect.Reflective;

/**
 * The command shell around {@link PickRank}: registry metadata, the non-player
 * refusal and the fail-soft backend. The decision rules themselves live in
 * {@link PickRankTest}.
 */
class PickRankCommandTest {

    @Test
    void theCommandIsAvailableToEveryPlayer() {
        PickRankCommand command = new PickRankCommand(new FakeBackend(), LogManager.getLogger("PickRankTest"));
        assertEquals("pickrank", command.getCommandName());
        assertEquals(0, command.getRequiredPermissionLevel());
        assertTrue(command.canCommandSenderUseCommand(new FakeSender()));
        assertEquals(Arrays.asList("title", "ranktag"), command.getCommandAliases());
        assertTrue(
            command.getCommandUsage(new FakeSender())
                .contains("/pickrank"));
    }

    @Test
    void aNonPlayerSenderIsRefused() {
        PickRankCommand command = new PickRankCommand(new FakeBackend(), LogManager.getLogger("PickRankTest"));
        CommandException thrown = assertThrows(
            CommandException.class,
            () -> command.processCommand(new FakeSender(), new String[] { "list" }));
        assertTrue(
            thrown.getMessage()
                .contains("Only a player"));
    }

    @Test
    void aNonPlayerSenderGetsNoTabCompletion() {
        PickRankCommand command = new PickRankCommand(new FakeBackend(), LogManager.getLogger("PickRankTest"));
        assertNull(command.addTabCompletionOptions(new FakeSender(), new String[] { "" }));
    }

    @Test
    void theBackendIsFailSoftWhenServerUtilitiesIsNotActive() {
        // No server is running in a unit test, so Ranks.INSTANCE cannot be live.
        ServerUtilitiesRankBackend backend = new ServerUtilitiesRankBackend(new Reflective());
        assertFalse(backend.available());
    }

    /** A backend with fixed answers; the command never reaches ServerUtilities in these tests. */
    private static final class FakeBackend implements PickRankBackend {

        private final List<PickRank.RankChoice> choices = Arrays
            .asList(new PickRank.RankChoice("member", 100, "&7{name}"));

        @Override
        public boolean available() {
            return true;
        }

        @Override
        public List<PickRank.RankChoice> earnedRanks(String playerName) {
            return choices;
        }

        @Override
        public String currentFormat(String playerName) {
            return "";
        }

        @Override
        public void apply(String playerName, String format) {}

        @Override
        public void reset(String playerName) {}
    }

    /** The smallest ICommandSender that is not a player. */
    private static final class FakeSender implements ICommandSender {

        private final List<String> messages = new ArrayList<String>();

        @Override
        public String getCommandSenderName() {
            return "Console";
        }

        @Override
        public IChatComponent func_145748_c_() {
            return new ChatComponentText("Console");
        }

        @Override
        public void addChatMessage(IChatComponent component) {
            messages.add(component.getUnformattedText());
        }

        @Override
        public boolean canCommandSenderUseCommand(int level, String command) {
            return true;
        }

        @Override
        public ChunkCoordinates getPlayerCoordinates() {
            return null;
        }

        @Override
        public World getEntityWorld() {
            return null;
        }
    }
}
