package com.jointspaceforce.patchee.features;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.command.ICommandSender;
import net.minecraft.command.WrongUsageException;
import net.minecraft.util.ChatComponentText;
import net.minecraft.util.ChunkCoordinates;
import net.minecraft.util.IChatComponent;
import net.minecraft.world.World;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.junit.jupiter.api.Test;

/**
 * The command shell around {@link EndFightReset}: registry metadata and the
 * console path. The decision rules themselves live in
 * {@link EndFightResetTest}; no {@code EntityPlayerMP} is built here.
 */
class EndFightResetCommandTest {

    private static final Logger LOG = LogManager.getLogger("EndFightResetTest");

    @Test
    void theCommandIsOperatorOnly() {
        EndFightResetCommand command = new EndFightResetCommand(new FakeBackend(), LOG);
        assertEquals("resetendfight", command.getCommandName());
        assertEquals("/resetendfight", command.getCommandUsage(null));
        assertEquals(2, command.getRequiredPermissionLevel());
    }

    @Test
    void theConsoleIsAllowedAndGetsTheSummary() throws Exception {
        EndFightResetCommand command = new EndFightResetCommand(new FakeBackend(), LOG);
        FakeSender console = new FakeSender();

        assertTrue(command.canCommandSenderUseCommand(console));
        // A permission predicate must not chat: vanilla calls it for /help and tab-complete.
        assertTrue(console.lines.isEmpty());
        command.processCommand(console, new String[0]);

        assertEquals(1, console.lines.size());
        assertTrue(
            console.lines.get(0)
                .contains("1 crystal"));
    }

    @Test
    void argumentsAreRejected() {
        EndFightResetCommand command = new EndFightResetCommand(new FakeBackend(), LOG);
        FakeSender console = new FakeSender();

        assertThrows(WrongUsageException.class, () -> command.processCommand(console, new String[] { "x" }));
        assertTrue(console.lines.isEmpty());
    }

    /** Always succeeds with one crystal and no portal blocks. */
    private static final class FakeBackend implements EndFightResetBackend {

        @Override
        public boolean heePresent() {
            return true;
        }

        @Override
        public boolean dragonAlive() {
            return false;
        }

        @Override
        public EndFightReset.Report reset() {
            return new EndFightReset.Report(1, 0, true);
        }
    }

    /** The smallest non-player sender, recording every chat line. */
    private static final class FakeSender implements ICommandSender {

        private final List<String> lines = new ArrayList<String>();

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
            lines.add(component.getUnformattedText());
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
