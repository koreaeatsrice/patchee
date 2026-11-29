package com.jointspaceforce.patchee.features;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntFunction;

import org.junit.jupiter.api.Test;

/**
 * The Lapis Caelestis arm loop, without a game: all 16 metadata variants are
 * attempted, the reported count is the read-back (not the write), and one
 * hostile variant cannot stop the rest.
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
        assertEquals(16, GreenscreenHammerFeature.markAllMetas(harvest));
        assertEquals(16, harvest.writeAttempts.size());
        assertEquals(16, harvest.written.size());
        assertEquals(16, harvest.read.size());
        for (int meta = 0; meta < 16; meta++) {
            assertEquals(Integer.valueOf(meta), harvest.writeAttempts.get(meta));
            assertEquals(Integer.valueOf(meta), harvest.read.get(meta));
        }
    }

    @Test
    void theCountComesFromTheReadBackNotTheWrite() {
        RecordingHarvest harvest = new RecordingHarvest();
        harvest.toolFor = meta -> meta == 0 || meta == 7 ? "pickaxe" : null;
        assertEquals(2, GreenscreenHammerFeature.markAllMetas(harvest));
        assertEquals(16, harvest.writeAttempts.size());
    }

    @Test
    void oneHostileVariantDoesNotStopTheRest() {
        RecordingHarvest harvest = new RecordingHarvest();
        harvest.failWriteAt = 5;
        assertEquals(15, GreenscreenHammerFeature.markAllMetas(harvest));
        assertEquals(16, harvest.writeAttempts.size());
    }

    /** Records the two calls the feature makes; it reports the tool only when told to. */
    private static final class RecordingHarvest implements GreenscreenHammerFeature.MetaHarvest {

        final List<Integer> writeAttempts = new ArrayList<>();
        final List<Integer> written = new ArrayList<>();
        final List<Integer> read = new ArrayList<>();
        int failWriteAt = -1;
        IntFunction<String> toolFor = meta -> "pickaxe";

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
            return toolFor.apply(meta);
        }
    }
}
