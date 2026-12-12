package com.jointspaceforce.patchee.features;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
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
import org.apache.logging.log4j.Logger;
import org.junit.jupiter.api.Test;

import com.jointspaceforce.patchee.core.reflect.Reflective;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.PlayerEvent.PlayerLoggedInEvent;

/**
 * The command shell around {@link PickRank}: registry metadata, the non-player
 * refusal, the Novice rules a non-operator lives under, the login check that
 * drops a stored Novice pick, the write wiring and the fail-soft backend. The
 * decision rules themselves live in {@link PickRankTest}.
 */
class PickRankCommandTest {

    private static final Logger LOG = LogManager.getLogger("PickRankTest");

    private static final String NOVICE_FORMAT = "&8[&8Novice&8] {name}";

    @Test
    void theCommandIsAvailableToEveryPlayer() {
        PickRankCommand command = new PickRankCommand(new FakeBackend(), LOG);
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
        PickRankCommand command = new PickRankCommand(new FakeBackend(), LOG);
        CommandException thrown = assertThrows(
            CommandException.class,
            () -> command.processCommand(new FakeSender(), new String[] { "list" }));
        assertTrue(
            thrown.getMessage()
                .contains("Only a player"));
    }

    @Test
    void aNonPlayerSenderGetsNoTabCompletion() {
        PickRankCommand command = new PickRankCommand(new FakeBackend(), LOG);
        assertNull(command.addTabCompletionOptions(new FakeSender(), new String[] { "" }));
    }

    @Test
    void theBackendIsFailSoftWhenServerUtilitiesIsNotActive() {
        // No server is running in a unit test, so Ranks.INSTANCE cannot be live.
        ServerUtilitiesRankBackend backend = new ServerUtilitiesRankBackend(new Reflective());
        assertFalse(backend.available());
    }

    @Test
    void aNonOperatorListOmitsTheNoviceRung() throws Exception {
        List<String> out = new ArrayList<String>();
        new PickRankCommand(new FakeBackend(), LOG).handle("Steve", false, new String[0], out::add);
        assertTrue(
            out.stream()
                .noneMatch(line -> line.contains("Novice") && !line.contains("Novice is not a choice")));
        assertTrue(
            out.stream()
                .anyMatch(line -> line.contains("member")));
    }

    @Test
    void anOperatorListOffersTheNoviceRung() throws Exception {
        List<String> out = new ArrayList<String>();
        new PickRankCommand(new FakeBackend(), LOG).handle("Steve", true, new String[] { "list" }, out::add);
        assertTrue(
            out.stream()
                .anyMatch(line -> line.contains("Novice")));
        assertFalse(
            out.stream()
                .anyMatch(line -> line.contains("Novice is not a choice")));
    }

    @Test
    void aNonOperatorCannotPickNoviceByArgument() throws Exception {
        FakeBackend backend = new FakeBackend();
        List<String> out = new ArrayList<String>();
        new PickRankCommand(backend, LOG).handle("Steve", false, new String[] { "player" }, out::add);
        assertNull(backend.applied);
        assertNull(backend.resetFor);
        assertTrue(
            out.get(0)
                .contains("Novice"));
    }

    @Test
    void anOperatorPicksNoviceByArgument() throws Exception {
        FakeBackend backend = new FakeBackend();
        List<String> out = new ArrayList<String>();
        new PickRankCommand(backend, LOG).handle("Steve", true, new String[] { "player" }, out::add);
        assertEquals(NOVICE_FORMAT, backend.applied);
        assertNull(backend.resetFor);
    }

    @Test
    void aNonOperatorCompletesNoNoviceRung() {
        List<String> completed = new PickRankCommand(new FakeBackend(), LOG)
            .complete("Steve", false, new String[] { "" });
        assertFalse(completed.contains(PickRank.NOVICE_ID));

        List<String> operator = new PickRankCommand(new FakeBackend(), LOG)
            .complete("Steve", true, new String[] { "" });
        assertTrue(operator.contains(PickRank.NOVICE_ID));
    }

    @Test
    void aStoredNovicePickIsDroppedForANonOperatorOnLogin() throws Exception {
        FakeBackend backend = new FakeBackend();
        backend.current = NOVICE_FORMAT;
        PickRankFeature.LoginGuard guard = new PickRankFeature.LoginGuard(backend, LOG);
        assertTrue(guard.check("Steve", false));
        assertEquals("Steve", backend.resetFor);
        assertNull(backend.applied);
    }

    @Test
    void aStoredNovicePickIsKeptForAnOperatorOnLogin() throws Exception {
        FakeBackend backend = new FakeBackend();
        backend.current = NOVICE_FORMAT;
        PickRankFeature.LoginGuard guard = new PickRankFeature.LoginGuard(backend, LOG);
        assertFalse(guard.check("Steve", true));
        assertNull(backend.resetFor);
        assertNull(backend.applied);
    }

    @Test
    void aLoginWithAHigherRankTagChangesNothing() throws Exception {
        FakeBackend backend = new FakeBackend();
        backend.current = "&7{name}";
        PickRankFeature.LoginGuard guard = new PickRankFeature.LoginGuard(backend, LOG);
        assertFalse(guard.check("Steve", false));
        assertNull(backend.resetFor);
    }

    @Test
    void aLoginOnAnInactiveBackendChangesNothing() throws Exception {
        FakeBackend backend = new FakeBackend();
        backend.current = NOVICE_FORMAT;
        backend.up = false;
        PickRankFeature.LoginGuard guard = new PickRankFeature.LoginGuard(backend, LOG);
        assertFalse(guard.check("Steve", false));
        assertNull(backend.resetFor);
    }

    @Test
    void pickingAnEarnedRankWritesItsFormat() throws Exception {
        FakeBackend backend = new FakeBackend();
        List<String> out = new ArrayList<String>();
        new PickRankCommand(backend, LOG).handle("Steve", false, new String[] { "MEMbEr" }, out::add);
        assertEquals("&7{name}", backend.applied);
        assertNull(backend.resetFor);
        assertEquals(1, out.size());
        assertTrue(
            out.get(0)
                .contains("member"));
    }

    @Test
    void autoResetsAndWritesNoFormat() throws Exception {
        FakeBackend backend = new FakeBackend();
        List<String> out = new ArrayList<String>();
        new PickRankCommand(backend, LOG).handle("Steve", false, new String[] { "auto" }, out::add);
        assertNull(backend.applied);
        assertEquals("Steve", backend.resetFor);
        assertEquals(1, out.size());
    }

    @Test
    void aRefusedRankWritesNothing() throws Exception {
        FakeBackend backend = new FakeBackend();
        List<String> out = new ArrayList<String>();
        new PickRankCommand(backend, LOG).handle("Steve", false, new String[] { "admin" }, out::add);
        assertNull(backend.applied);
        assertNull(backend.resetFor);
        assertTrue(
            out.get(0)
                .contains("not earned"));
    }

    @Test
    void listWritesNothing() throws Exception {
        FakeBackend backend = new FakeBackend();
        List<String> out = new ArrayList<String>();
        new PickRankCommand(backend, LOG).handle("Steve", false, new String[0], out::add);
        assertNull(backend.applied);
        assertNull(backend.resetFor);
        assertFalse(out.isEmpty());
    }

    @Test
    void aBrokenBackendGivesEmptyTabCompletion() {
        FakeBackend backend = new FakeBackend();
        backend.throwOnRead = true;
        assertNull(new PickRankCommand(backend, LOG).complete("Steve", false, new String[] { "" }));
    }

    @Test
    void aStoredNoviceTagReadsAsAutomaticInTheList() throws Exception {
        FakeBackend backend = new FakeBackend();
        backend.current = NOVICE_FORMAT;
        List<String> out = new ArrayList<String>();
        new PickRankCommand(backend, LOG).handle("Steve", false, new String[] { "list" }, out::add);
        assertTrue(
            out.stream()
                .anyMatch(line -> line.contains("Current:") && line.contains("automatic")));
        assertFalse(
            out.stream()
                .anyMatch(line -> line.contains("custom")));
    }

    @Test
    void theLoginGuardStaysInvokableByFml() throws Exception {
        Class<?> guard = PickRankFeature.LoginGuard.class;
        assertTrue(Modifier.isPublic(guard.getModifiers()), "FML builds its listener in another package");
        Method login = guard.getMethod("onPlayerLogin", PlayerLoggedInEvent.class);
        assertTrue(Modifier.isPublic(login.getModifiers()));
        assertTrue(login.isAnnotationPresent(SubscribeEvent.class));
    }

    @Test
    void theOperatorCheckRefusesAnAbsentPlayer() {
        assertFalse(ServerOperator.isOperator(null));
        assertFalse(ServerOperator.mayUseLevelTwo(null, PickRank.COMMAND));
    }

    /** A backend with fixed answers; the command never reaches ServerUtilities in these tests. */
    private static final class FakeBackend implements PickRankBackend {

        private final List<PickRank.RankChoice> choices = Arrays.asList(
            new PickRank.RankChoice(PickRank.NOVICE_ID, 0, NOVICE_FORMAT),
            new PickRank.RankChoice("member", 100, "&7{name}"));

        private String applied;
        private String resetFor;
        private String current = "";
        private boolean up = true;
        private boolean throwOnRead;

        @Override
        public boolean available() {
            return up;
        }

        @Override
        public List<PickRank.RankChoice> earnedRanks(String playerName) throws Exception {
            if (throwOnRead) {
                throw new IllegalStateException("broken ranks");
            }
            return choices;
        }

        @Override
        public String currentFormat(String playerName) {
            return current;
        }

        @Override
        public String noviceFormat(String playerName) {
            return NOVICE_FORMAT;
        }

        @Override
        public void apply(String playerName, String format) {
            applied = format;
        }

        @Override
        public void reset(String playerName) {
            resetFor = playerName;
        }
    }

    /** The smallest ICommandSender that is not a player. */
    private static final class FakeSender implements ICommandSender {

        @Override
        public String getCommandSenderName() {
            return "Console";
        }

        @Override
        public IChatComponent func_145748_c_() {
            return new ChatComponentText("Console");
        }

        @Override
        public void addChatMessage(IChatComponent component) {}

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
