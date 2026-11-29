package com.jointspaceforce.patchee.features;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntFunction;

import org.junit.jupiter.api.Test;

import com.jointspaceforce.patchee.core.Outcome;

/**
 * The Lapis Caelestis arm loop, without a game: all 16 metadata variants are
 * attempted, the reported count is the read-back (tool AND level, not the
 * write), every variant that did not take is named with its cause, and one
 * hostile variant cannot stop the rest. The ARMED line is asserted as text so a
 * partial take can never read as full success.
 */
class GreenscreenHammerTest {

    @Test
    void declaresItsContract() {
        GreenscreenHammerFeature feature = new GreenscreenHammerFeature();
        assertEquals("GreenscreenHammer", feature.id());
        assertEquals("enableGreenscreenHammer", feature.configKey());
        assertTrue(feature.defaultEnabled());
        assertEquals("com.rwtema.extrautils.block.BlockGreenScreen", feature.targetClass());
        assertEquals(
            "[GreenscreenHammer] ExtraUtilities is not installed - Lapis Caelestis hammer fix skipped",
            feature.missingTargetMessage());
        assertEquals("ExtraUtilities:greenscreen", GreenscreenHammerFeature.REGISTRY_NAME);
        assertEquals(16, GreenscreenHammerFeature.META_COUNT);
    }

    @Test
    void attemptsEveryMetaVariantAndCountsTheReadBack() {
        RecordingHarvest harvest = new RecordingHarvest();
        GreenscreenHammerFeature.ArmResult result = GreenscreenHammerFeature.markAllMetas(harvest);
        assertEquals(16, result.marked());
        assertEquals(0, result.replaced());
        assertTrue(
            result.failures()
                .isEmpty());
        assertEquals(16, harvest.writeAttempts.size());
        assertEquals(16, harvest.written.size());
        // Each meta is read once before the write and once after it.
        assertEquals(32, harvest.read.size());
        for (int meta = 0; meta < 16; meta++) {
            assertEquals(Integer.valueOf(meta), harvest.writeAttempts.get(meta));
        }
    }

    @Test
    void theCountComesFromTheReadBackNotTheWrite() {
        RecordingHarvest harvest = new RecordingHarvest();
        harvest.toolFor = meta -> meta == 0 || meta == 7 ? "pickaxe" : null;
        GreenscreenHammerFeature.ArmResult result = GreenscreenHammerFeature.markAllMetas(harvest);
        assertEquals(2, result.marked());
        assertEquals(
            14,
            result.failures()
                .size());
        assertEquals(16, harvest.writeAttempts.size());
    }

    @Test
    void oneHostileVariantDoesNotStopTheRest() {
        RecordingHarvest harvest = new RecordingHarvest();
        harvest.failWriteAt = 5;
        GreenscreenHammerFeature.ArmResult result = GreenscreenHammerFeature.markAllMetas(harvest);
        assertEquals(15, result.marked());
        assertEquals(16, harvest.writeAttempts.size());
        assertEquals(
            1,
            result.failures()
                .size());
        GreenscreenHammerFeature.MetaFailure failure = result.failures()
            .get(0);
        assertEquals(5, failure.meta());
        assertTrue(
            failure.cause()
                .contains("java.lang.UnsupportedOperationException"));
        assertTrue(
            failure.cause()
                .contains("no tool for meta 5"));
    }

    @Test
    void aPickaxeToolWithANonZeroLevelIsNotCounted() {
        RecordingHarvest harvest = new RecordingHarvest();
        harvest.levelFor = meta -> meta == 3 ? 1 : 0;
        GreenscreenHammerFeature.ArmResult result = GreenscreenHammerFeature.markAllMetas(harvest);
        assertEquals(15, result.marked());
        assertEquals(
            1,
            result.failures()
                .size());
        GreenscreenHammerFeature.MetaFailure failure = result.failures()
            .get(0);
        assertEquals(3, failure.meta());
        assertTrue(
            failure.cause()
                .contains("level=1"));
    }

    @Test
    void replacedMetasAreCounted() {
        RecordingHarvest harvest = new RecordingHarvest();
        harvest.priorToolFor = meta -> meta < 4 ? "shovel" : null;
        GreenscreenHammerFeature.ArmResult result = GreenscreenHammerFeature.markAllMetas(harvest);
        assertEquals(16, result.marked());
        assertEquals(4, result.replaced());
    }

    @Test
    void aPriorLevelAloneCountsAsReplaced() {
        RecordingHarvest harvest = new RecordingHarvest();
        harvest.priorLevelFor = meta -> meta == 9 ? 2 : 0;
        GreenscreenHammerFeature.ArmResult result = GreenscreenHammerFeature.markAllMetas(harvest);
        assertEquals(16, result.marked());
        assertEquals(1, result.replaced());
    }

    @Test
    void aFailedWriteIsNotCountedAsReplaced() {
        RecordingHarvest harvest = new RecordingHarvest();
        harvest.priorToolFor = meta -> meta == 5 ? "shovel" : null;
        harvest.failWriteAt = 5;
        GreenscreenHammerFeature.ArmResult result = GreenscreenHammerFeature.markAllMetas(harvest);
        assertEquals(15, result.marked());
        assertEquals(0, result.replaced());
    }

    @Test
    void aWriteThatDoesNotTakeIsNotCountedAsReplaced() {
        RecordingHarvest harvest = new RecordingHarvest();
        harvest.priorToolFor = meta -> meta == 5 ? "shovel" : null;
        harvest.toolFor = meta -> meta == 5 ? null : "pickaxe";
        GreenscreenHammerFeature.ArmResult result = GreenscreenHammerFeature.markAllMetas(harvest);
        assertEquals(15, result.marked());
        assertEquals(0, result.replaced());
    }

    @Test
    void anAlreadyMarkedMetaIsNotCountedAsReplaced() {
        RecordingHarvest harvest = new RecordingHarvest();
        harvest.priorToolFor = meta -> "pickaxe";
        GreenscreenHammerFeature.ArmResult result = GreenscreenHammerFeature.markAllMetas(harvest);
        assertEquals(16, result.marked());
        assertEquals(0, result.replaced());
    }

    @Test
    void aPriorPickaxeWithANonZeroLevelIsReplaced() {
        RecordingHarvest harvest = new RecordingHarvest();
        harvest.priorToolFor = meta -> "pickaxe";
        harvest.priorLevelFor = meta -> meta == 2 ? 1 : 0;
        GreenscreenHammerFeature.ArmResult result = GreenscreenHammerFeature.markAllMetas(harvest);
        assertEquals(16, result.marked());
        assertEquals(1, result.replaced());
    }

    @Test
    void fullArmedLineKeepsTheStablePrefix() {
        assertEquals(
            "[GreenscreenHammer] ARMED - ExtraUtilities:greenscreen is marked pickaxe-harvestable on 16/16 metas "
                + "(material=MaterialRock) so the Tinkers' Construct hammer's 3x3 area-mine works",
            GreenscreenHammerFeature.armedLine(16, "MaterialRock"));
    }

    @Test
    void zeroMarkedIsAFailedOutcomeWithNoArmedLine() {
        RecordingHarvest harvest = new RecordingHarvest();
        harvest.toolFor = meta -> null;
        assertEquals(
            0,
            GreenscreenHammerFeature.markAllMetas(harvest)
                .marked());
        assertEquals(Outcome.FAILED, GreenscreenHammerFeature.outcomeFor(0));
        assertNull(GreenscreenHammerFeature.armedLine(0, "MaterialRock"));
    }

    @Test
    void partialResultIsLabelledPartial() {
        String line = GreenscreenHammerFeature.armedLine(15, "MaterialRock");
        assertTrue(line.startsWith("[GreenscreenHammer] ARMED (partial) - "));
        assertTrue(line.contains("15/16 metas"));
        assertTrue(line.contains("still skips 1 meta"));
        assertFalse(line.contains("area-mine works"));
    }

    /** Records the three calls the feature makes; it reports the tool only when told to. */
    private static final class RecordingHarvest implements GreenscreenHammerFeature.MetaHarvest {

        final List<Integer> writeAttempts = new ArrayList<>();
        final List<Integer> written = new ArrayList<>();
        final List<Integer> read = new ArrayList<>();
        int failWriteAt = -1;
        IntFunction<String> priorToolFor = meta -> null;
        IntFunction<Integer> priorLevelFor = meta -> 0;
        IntFunction<String> toolFor = meta -> "pickaxe";
        IntFunction<Integer> levelFor = meta -> 0;

        @Override
        public void setHarvestLevel(String tool, int level, int meta) {
            writeAttempts.add(meta);
            if (meta == failWriteAt) {
                throw new UnsupportedOperationException("no tool for meta " + meta);
            }
            assertEquals("pickaxe", tool);
            assertEquals(0, level);
            written.add(meta);
        }

        @Override
        public String getHarvestTool(int meta) {
            read.add(meta);
            return written.contains(Integer.valueOf(meta)) ? toolFor.apply(meta) : priorToolFor.apply(meta);
        }

        @Override
        public int getHarvestLevel(int meta) {
            return written.contains(Integer.valueOf(meta)) ? levelFor.apply(meta) : priorLevelFor.apply(meta);
        }
    }
}
