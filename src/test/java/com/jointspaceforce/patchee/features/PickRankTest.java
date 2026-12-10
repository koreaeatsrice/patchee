package com.jointspaceforce.patchee.features;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import org.junit.jupiter.api.Test;

/**
 * The {@code /pickrank} rules, without a game: only the player's own earned
 * ranks, highest priority first, case-insensitive matching, the reset words,
 * tab completion, the preview and the registration gate.
 */
class PickRankTest {

    private static PickRank.RankChoice rank(String id, int priority, String format) {
        return new PickRank.RankChoice(id, priority, format);
    }

    private static List<PickRank.RankChoice> earned() {
        return PickRank.earned(
            Arrays.asList(
                rank("member", 100, "&7{name}"),
                rank("vip", 200, "&e[VIP] {name}"),
                rank("noTag", 500, ""),
                rank("blankTag", 500, "   "),
                rank("vip", 200, "&e[VIP] {name}")));
    }

    @Test
    void listsOnlyEarnedRanksThatCarryATagHighestPriorityFirst() {
        List<PickRank.RankChoice> choices = earned();
        assertEquals(2, choices.size());
        assertEquals("vip", choices.get(0).id);
        assertEquals("member", choices.get(1).id);
    }

    @Test
    void ranksWithoutTheirOwnLocalFormatAreNotOffered() {
        List<PickRank.RankChoice> choices = PickRank
            .earned(Arrays.asList(rank("novice", 100, ""), rank("vip", 200, "&e[VIP] {name}")));

        assertEquals(1, choices.size());
        assertEquals("vip", choices.get(0).id);
    }

    @Test
    void anEmptyListSaysSo() {
        List<String> lines = PickRank.listLines("Steve", Collections.<PickRank.RankChoice>emptyList(), "");
        assertTrue(
            lines.get(0)
                .contains("no earned ranks"));
    }

    @Test
    void pickingAnEarnedRankSavesItsFormatCaseInsensitively() {
        PickRank.Result result = PickRank.select("Steve", earned(), "vIp", "");
        assertTrue(result.ok);
        assertEquals("&e[VIP] {name}", result.newFormat);
        assertTrue(
            result.messages.get(0)
                .contains("vip"));
    }

    @Test
    void refusesARankThePlayerHasNotEarned() {
        PickRank.Result result = PickRank.select("Steve", earned(), "admin", "");
        assertFalse(result.ok);
        assertNull(result.newFormat);
        assertTrue(
            result.messages.get(0)
                .contains("not earned"));
    }

    @Test
    void refusesAnUnearnedTagEvenWhenTheNameIsClose() {
        PickRank.Result result = PickRank.select("Steve", earned(), "vip2", "");
        assertFalse(result.ok);
        assertNull(result.newFormat);
    }

    @Test
    void autoResetAndClearReturnToAutomatic() {
        for (String word : Arrays.asList("auto", "reset", "clear", "AUTO")) {
            PickRank.Result result = PickRank.select("Steve", earned(), word, "&e[VIP] {name}");
            assertTrue(result.ok, word);
            assertEquals("", result.newFormat, word);
        }
    }

    @Test
    void emptyInputIsRefusedRatherThanTreatedAsAuto() {
        PickRank.Result result = PickRank.select("Steve", earned(), "   ", "");
        assertFalse(result.ok);
        assertNull(result.newFormat);
    }

    @Test
    void previewFillsTheNameAndColourCodes() {
        assertEquals("§e[VIP] Steve", PickRank.preview("&e[VIP] {name}", "Steve"));
    }

    @Test
    void thePickedRankAndTheAutomaticRankAreMarked() {
        List<String> automatic = PickRank.listLines("Steve", earned(), "");
        assertTrue(
            automatic.get(1)
                .contains("automatic"));

        List<String> picked = PickRank.listLines("Steve", earned(), "&7{name}");
        assertTrue(
            picked.stream()
                .anyMatch(line -> line.contains("member") && line.contains("picked")));
        assertTrue(
            picked.stream()
                .anyMatch(line -> line.contains("Current:") && line.contains("custom")));

        List<String> autoLine = PickRank.listLines("Steve", earned(), "");
        assertTrue(
            autoLine.stream()
                .anyMatch(line -> line.contains("Current:") && line.contains("automatic")));
    }

    @Test
    void tabCompletionOffersListAutoAndOnlyOwnEarnedRanks() {
        List<String> all = PickRank.completions(earned(), new String[] { "" });
        assertEquals(Arrays.asList("list", "auto", "vip", "member"), all);
        assertFalse(all.contains("admin"));

        assertEquals(Collections.singletonList("vip"), PickRank.completions(earned(), new String[] { "v" }));
        assertEquals(Collections.singletonList("auto"), PickRank.completions(earned(), new String[] { "au" }));
        assertTrue(
            PickRank.completions(earned(), new String[] { "list" })
                .contains("list"));
    }

    @Test
    void tabCompletionDoesNotLookPastTheFirstArgument() {
        assertTrue(
            PickRank.completions(earned(), new String[] { "vip", "x" })
                .isEmpty());
        assertTrue(
            PickRank.completions(earned(), new String[0])
                .isEmpty());
        assertTrue(
            PickRank.completions(earned(), null)
                .isEmpty());
    }

    @Test
    void theRegistrationGateExplainsEverySkipReason() {
        assertNull(PickRankFeature.skipReason(true, true, true));
        assertEquals("master switch is off", PickRankFeature.skipReason(false, true, true));
        assertEquals("feature is switched off in config/patchee.cfg", PickRankFeature.skipReason(true, false, true));
        assertEquals("ServerUtilities is not installed", PickRankFeature.skipReason(true, true, false));
    }

    @Test
    void theFeatureDeclaresItsOwnConfigSwitchAndTarget() {
        PickRankFeature feature = new PickRankFeature();
        assertEquals("PickRank", feature.id());
        assertEquals("enablePickRank", feature.configKey());
        assertTrue(feature.defaultEnabled());
        assertEquals("serverutils.ranks.Ranks", feature.targetClass());
        assertFalse(feature.early());
        assertEquals(
            1,
            feature.steps()
                .size());
    }
}
