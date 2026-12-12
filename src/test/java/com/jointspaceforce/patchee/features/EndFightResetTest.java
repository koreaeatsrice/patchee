package com.jointspaceforce.patchee.features;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * The {@code /resetendfight} rules without a game: the hard non-op gate, the
 * refusal order, the one backend call on success, and the geometry constants
 * that were pinned from HEE 1.12.32-GTNH.
 */
class EndFightResetTest {

    @Test
    void aNonOperatorIsRefusedBeforeTheBackendIsAsked() throws Exception {
        FakeBackend backend = new FakeBackend();

        EndFightReset.Result result = EndFightReset.execute(false, backend);

        assertFalse(result.allowed);
        assertNull(result.report);
        assertEquals(1, result.messages.size());
        assertTrue(
            result.messages.get(0)
                .contains("operators"));
        assertEquals(0, backend.heeCalls);
        assertEquals(0, backend.dragonCalls);
        assertEquals(0, backend.resetCalls);
    }

    @Test
    void withoutHeeNothingIsTouched() throws Exception {
        FakeBackend backend = new FakeBackend();
        backend.hee = false;

        EndFightReset.Result result = EndFightReset.execute(true, backend);

        assertFalse(result.allowed);
        assertNull(result.report);
        assertTrue(
            result.messages.get(0)
                .contains("Hardcore Ender Expansion"));
        assertEquals(1, backend.heeCalls);
        assertEquals(0, backend.resetCalls);
    }

    @Test
    void aLiveDragonIsRefused() throws Exception {
        FakeBackend backend = new FakeBackend();
        backend.dragonAlive = true;

        EndFightReset.Result result = EndFightReset.execute(true, backend);

        assertFalse(result.allowed);
        assertNull(result.report);
        assertTrue(
            result.messages.get(0)
                .contains("still alive"));
        assertEquals(0, backend.resetCalls);
    }

    @Test
    void anOperatorWithNoLiveDragonGetsTheReset() throws Exception {
        FakeBackend backend = new FakeBackend();
        backend.report = new EndFightReset.Report(3, 5, true);

        EndFightReset.Result result = EndFightReset.execute(true, backend);

        assertTrue(result.allowed);
        assertEquals(1, backend.resetCalls);
        assertEquals(3, result.report.crystals);
        assertEquals(5, result.report.portalBlocks);
        assertTrue(result.report.dragonSpawned);
        assertTrue(
            result.messages.get(0)
                .contains("3 crystal"));
        assertTrue(
            result.messages.get(0)
                .contains("No chunk, region file or dimension was wiped"));
    }

    @Test
    void zeroReportSummaryIsStillHonest() {
        String summary = new EndFightReset.Report(0, 0, true).summary();

        assertTrue(summary.contains("0 crystal"));
        assertTrue(summary.contains("0 portal block"));
        assertTrue(summary.contains("No chunk, region file or dimension was wiped"));
    }

    @Test
    void aBackendFailurePropagates() {
        FakeBackend backend = new FakeBackend();
        backend.failure = new IllegalStateException("boom");

        assertThrows(IllegalStateException.class, () -> EndFightReset.execute(true, backend));
        assertEquals(1, backend.resetCalls);
    }

    @Test
    void onlyAnOperatorMayUseTheCommand() {
        assertFalse(EndFightReset.mayUse(true, false));
        assertTrue(EndFightReset.mayUse(false, false));
        assertTrue(EndFightReset.mayUse(true, true));
    }

    @Test
    void thePortalDiscAndPlugMatchHeeGeometry() {
        // HEE: disc radius 3.5 (distSq <= 12.25), plug radius 2.5 (distSq <= 6.25).
        assertTrue(EndFightReset.insidePortalDisc(3, 1));
        assertTrue(EndFightReset.insidePortalDisc(2, 2));
        assertFalse(EndFightReset.insidePortalDisc(3, 2));
        assertFalse(EndFightReset.insidePortalDisc(4, 2));

        assertTrue(EndFightReset.insidePortalPlug(2, 1));
        assertFalse(EndFightReset.insidePortalPlug(2, 2));
        assertFalse(EndFightReset.insidePortalPlug(3, 1));
    }

    @Test
    void onlyAPlausibleEggHeightIsTreatedAsAPortal() {
        assertTrue(EndFightReset.plausiblePortalEggY(68));
        assertFalse(EndFightReset.plausiblePortalEggY(100));
        assertFalse(EndFightReset.plausiblePortalEggY(59));
    }

    @Test
    void rebuiltCrystalsUseBarsWhenTheRimSurvived() {
        assertEquals(2, EndFightReset.crystalType(false));
        assertEquals(1, EndFightReset.crystalType(true));
    }

    @Test
    void onlyABedrockCapOnASpikeIsAnAnchor() {
        // Bedrock cap + air above + HEE's obsidian spike below.
        assertTrue(EndFightReset.isAnchorCandidate(true, true, false));
        // End stone below is a different bedrock, not a spike.
        assertFalse(EndFightReset.isAnchorCandidate(true, true, true));
        // Something sits on the cap.
        assertFalse(EndFightReset.isAnchorCandidate(true, false, false));
        // Not bedrock at all.
        assertFalse(EndFightReset.isAnchorCandidate(false, true, false));
    }

    @Test
    void theCommandNameIsStable() {
        assertEquals("resetendfight", EndFightReset.COMMAND);
    }

    @Test
    void theFeatureDescribesItself() {
        EndFightResetFeature feature = new EndFightResetFeature();
        assertEquals("EndFightReset", feature.id());
        assertEquals("enableEndFightResetCommand", feature.configKey());
        assertTrue(feature.defaultEnabled());
        assertEquals(EndFightReset.TARGET_CLASS, feature.targetClass());
        assertTrue(
            feature.missingTargetMessage()
                .contains("Hardcore Ender Expansion"));
    }

    @Test
    void theSkipReasonNamesTheFirstSwitchThatIsOff() {
        assertEquals("master switch is off", EndFightResetFeature.skipReason(false, false));
        assertEquals("feature is switched off in config/patchee.cfg", EndFightResetFeature.skipReason(true, false));
        assertNull(EndFightResetFeature.skipReason(true, true));
    }

    @Test
    void thePresenceProbeNeverThrows() {
        // HEE is not on the unit-test classpath; the probe must answer, not explode.
        assertDoesNotThrow(EndFightResetFeature::heePresent);
    }

    /** A backend with fixed answers and counters; no Minecraft is involved. */
    private static final class FakeBackend implements EndFightResetBackend {

        private boolean hee = true;
        private boolean dragonAlive;
        private EndFightReset.Report report = new EndFightReset.Report(0, 0, true);
        private Exception failure;

        private int heeCalls;
        private int dragonCalls;
        private int resetCalls;

        @Override
        public boolean heePresent() {
            heeCalls++;
            return hee;
        }

        @Override
        public boolean dragonAlive() {
            dragonCalls++;
            return dragonAlive;
        }

        @Override
        public EndFightReset.Report reset() throws Exception {
            resetCalls++;
            if (failure != null) {
                throw failure;
            }
            return report;
        }
    }
}
