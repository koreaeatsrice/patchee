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
 * ranks, the Novice rung that a non-operator can neither see nor keep, highest
 * priority first, case-insensitive matching, the reset words, tab completion,
 * the preview and the registration gate.
 */
class PickRankTest {

    private static final String NOVICE_FORMAT = "&8[&8Novice&8] {name}";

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

    /** A ladder-shaped list: the Novice rung plus two higher rungs and an admin tag. */
    private static List<PickRank.RankChoice> ladder() {
        return Arrays.asList(
            rank(PickRank.NOVICE_ID, 0, NOVICE_FORMAT),
            rank("apprentice", 10, "&8[&7APPRENTICE&8] {name}"),
            rank("adept", 20, "&0[&8ADEPT&0] {name}"),
            rank("admin", 900, "&4[&cADMIN&4] {name}"));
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
    void anEmptyListSaysWhatTheCallerCanActuallyDo() {
        List<String> operator = PickRank.listLines("Steve", Collections.<PickRank.RankChoice>emptyList(), "", true);
        assertTrue(
            operator.get(0)
                .contains("no earned ranks"));

        List<String> player = PickRank.listLines("Steve", Collections.<PickRank.RankChoice>emptyList(), "", false);
        assertTrue(
            player.get(0)
                .contains("No rank tag you may pick"));
        assertFalse(
            player.get(0)
                .contains("no earned ranks"));
    }

    @Test
    void theNoviceRungIsThePlaytimeLadderBottomRung() {
        assertEquals("player", PickRank.NOVICE_ID);
        assertTrue(PickRank.isNovice("player"));
        assertTrue(PickRank.isNovice("PLAYER"));
        assertTrue(PickRank.isNovice(" player "));
        assertFalse(PickRank.isNovice("apprentice"));
        assertFalse(PickRank.isNovice("players"));
        assertFalse(PickRank.isNovice(""));
        assertFalse(PickRank.isNovice(null));
    }

    @Test
    void aNonOperatorIsNeverOfferedTheNoviceRung() {
        List<PickRank.RankChoice> choices = PickRank.pickable(ladder(), false);
        assertEquals(3, choices.size());
        assertFalse(
            choices.stream()
                .anyMatch(choice -> PickRank.isNovice(choice.id)));
        assertEquals("admin", choices.get(0).id);
    }

    @Test
    void anOperatorIsOfferedEveryRankIncludingNovice() {
        List<PickRank.RankChoice> choices = PickRank.pickable(ladder(), true);
        assertEquals(4, choices.size());
        assertTrue(
            choices.stream()
                .anyMatch(choice -> PickRank.isNovice(choice.id)));
        assertEquals("admin", choices.get(0).id);
        assertEquals(PickRank.NOVICE_ID, choices.get(3).id);
    }

    @Test
    void aNonOperatorCannotNameTheNoviceRungEvenWhenItIsNotListed() {
        List<PickRank.RankChoice> nonOpChoices = PickRank.pickable(ladder(), false);
        PickRank.Result result = PickRank.select("Steve", nonOpChoices, "player", "", false);
        assertFalse(result.ok);
        assertNull(result.newFormat);
        assertTrue(
            result.messages.get(0)
                .contains("Novice cannot be picked"));
    }

    @Test
    void anOperatorCanPickTheNoviceRungByArgument() {
        List<PickRank.RankChoice> opChoices = PickRank.pickable(ladder(), true);
        PickRank.Result result = PickRank.select("Steve", opChoices, "PLAYER", "", true);
        assertTrue(result.ok);
        assertEquals(NOVICE_FORMAT, result.newFormat);
        assertTrue(
            result.messages.get(0)
                .contains("Novice"));
    }

    @Test
    void aNonOperatorCannotPickANoviceRungThatIsNotTheirOwn() {
        // Even with the rung in the list by mistake, the explicit refusal holds.
        PickRank.Result result = PickRank.select("Steve", ladder(), "player", "", false);
        assertFalse(result.ok);
        assertNull(result.newFormat);
    }

    @Test
    void pickingAnEarnedRankSavesItsFormatCaseInsensitively() {
        PickRank.Result result = PickRank.select("Steve", earned(), "vIp", "", false);
        assertTrue(result.ok);
        assertEquals("&e[VIP] {name}", result.newFormat);
        assertTrue(
            result.messages.get(0)
                .contains("vip"));
    }

    @Test
    void refusesARankThePlayerHasNotEarned() {
        PickRank.Result result = PickRank.select("Steve", earned(), "admin", "", false);
        assertFalse(result.ok);
        assertNull(result.newFormat);
        assertTrue(
            result.messages.get(0)
                .contains("not earned"));
    }

    @Test
    void refusesAnUnearnedTagEvenWhenTheNameIsClose() {
        PickRank.Result result = PickRank.select("Steve", earned(), "vip2", "", false);
        assertFalse(result.ok);
        assertNull(result.newFormat);
    }

    @Test
    void autoResetAndClearReturnToAutomatic() {
        for (String word : Arrays.asList("auto", "reset", "clear", "AUTO")) {
            PickRank.Result result = PickRank.select("Steve", earned(), word, "&e[VIP] {name}", false);
            assertTrue(result.ok, word);
            assertEquals("", result.newFormat, word);
        }
    }

    @Test
    void emptyInputIsRefusedRatherThanTreatedAsAuto() {
        PickRank.Result result = PickRank.select("Steve", earned(), "   ", "", false);
        assertFalse(result.ok);
        assertNull(result.newFormat);
    }

    @Test
    void aStoredNoviceTagIsIgnoredForANonOperator() {
        assertEquals("", PickRank.effectiveFormat(false, NOVICE_FORMAT, NOVICE_FORMAT));
        assertTrue(PickRank.dropStoredNovicePick(false, NOVICE_FORMAT, NOVICE_FORMAT));
    }

    @Test
    void aStoredNoviceTagIsKeptForAnOperator() {
        assertEquals(NOVICE_FORMAT, PickRank.effectiveFormat(true, NOVICE_FORMAT, NOVICE_FORMAT));
        assertFalse(PickRank.dropStoredNovicePick(true, NOVICE_FORMAT, NOVICE_FORMAT));
    }

    @Test
    void aStoredHigherRankTagIsKeptForEveryone() {
        assertEquals("&0[&8ADEPT&0] {name}", PickRank.effectiveFormat(false, "&0[&8ADEPT&0] {name}", NOVICE_FORMAT));
        assertFalse(PickRank.dropStoredNovicePick(false, "&0[&8ADEPT&0] {name}", NOVICE_FORMAT));
        assertFalse(PickRank.dropStoredNovicePick(false, "", NOVICE_FORMAT));
        assertFalse(PickRank.dropStoredNovicePick(false, null, NOVICE_FORMAT));
    }

    @Test
    void anUnknownNoviceFormatNeverDropsAStoredTag() {
        assertEquals("&8[&8Novice&8] {name}", PickRank.effectiveFormat(false, NOVICE_FORMAT, ""));
        assertEquals(NOVICE_FORMAT, PickRank.effectiveFormat(false, NOVICE_FORMAT, null));
    }

    @Test
    void previewFillsTheNameAndColourCodes() {
        assertEquals("§e[VIP] Steve", PickRank.preview("&e[VIP] {name}", "Steve"));
    }

    @Test
    void thePickedRankAndTheAutomaticRankAreMarked() {
        List<String> automatic = PickRank.listLines("Steve", earned(), "", false);
        assertTrue(
            automatic.get(1)
                .contains("automatic"));

        List<String> picked = PickRank.listLines("Steve", earned(), "&7{name}", false);
        assertTrue(
            picked.stream()
                .anyMatch(line -> line.contains("member") && line.contains("picked")));
        assertTrue(
            picked.stream()
                .anyMatch(line -> line.contains("Current:") && line.contains("custom")));

        List<String> autoLine = PickRank.listLines("Steve", earned(), "", false);
        assertTrue(
            autoLine.stream()
                .anyMatch(line -> line.contains("Current:") && line.contains("automatic")));
    }

    @Test
    void theListTellsANonOperatorWhyNoviceIsMissing() {
        List<String> nonOp = PickRank.listLines("Steve", PickRank.pickable(ladder(), false), "", false);
        assertTrue(
            nonOp.stream()
                .anyMatch(line -> line.contains("Novice is not a choice")));
        assertTrue(
            nonOp.stream()
                .noneMatch(line -> line.contains("Novice") && !line.contains("Novice is not a choice")));

        List<String> op = PickRank.listLines("Steve", PickRank.pickable(ladder(), true), "", true);
        assertFalse(
            op.stream()
                .anyMatch(line -> line.contains("Novice is not a choice")));
        assertTrue(
            op.stream()
                .anyMatch(line -> line.contains("Novice")));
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
    void tabCompletionNeverOffersNoviceToANonOperator() {
        assertFalse(
            PickRank.completions(PickRank.pickable(ladder(), false), new String[] { "" })
                .contains(PickRank.NOVICE_ID));
        assertTrue(
            PickRank.completions(PickRank.pickable(ladder(), true), new String[] { "" })
                .contains(PickRank.NOVICE_ID));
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
