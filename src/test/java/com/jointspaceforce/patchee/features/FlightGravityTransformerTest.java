package com.jointspaceforce.patchee.features;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.function.Supplier;
import java.util.zip.ZipFile;

import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

import com.jointspaceforce.patchee.asm.FlightGravityTransformer;

/**
 * The FlightGravity transformer end to end: the class-load entry point, the settings gate, the
 * byte rewrite and the flag the boot line reads.
 *
 * <p>
 * The patch-level tests prove what the bytes look like; this one proves the transformer publishes
 * the right outcome. A real-shaped class must come back rewritten and answer {@code patched}; a
 * class of the same name whose shape the patch does not know must come back untouched and answer
 * {@code refused}; and a class of another name must come back untouched with neither flag set.
 * The shapes are the synthetic Galacticraft fixtures from {@link FlightGravityPatchTest}, so the
 * two tests cannot drift apart.
 */
class FlightGravityTransformerTest {

    /** Set to the GTNH Galacticraft jar to run the shipped-bytes case; skipped otherwise. */
    private static final String REAL_JAR_ENV = "PATCHEE_GC_JAR";

    private static final String TARGET = FlightGravityPatch.TARGET_CLASS;

    private static final String ON = "B:enabled=true\nB:enableFlightGravityCancel=true\n";

    private static final String OTHER_NAME = "com.example.OtherUtil";

    @BeforeEach
    void forgetTheLastBoot() {
        FlightGravity.resetForTest();
    }

    @Test
    void patchesTheRealShapeAndMarksPatched() {
        byte[] original = FlightGravityPatchTest.worldUtil(false);

        byte[] patched = withSettings(ON, () -> new FlightGravityTransformer().transform(TARGET, TARGET, original));

        assertNotSame(original, patched, "a real shape must be handed back as new bytes");
        assertFalse(Arrays.equals(original, patched), "a real shape must really change the bytes");
        assertEquals(1, hookCalls(patched), "the patched bytes must carry the one hook call");
        assertTrue(FlightGravity.patched(), "a real rewrite must answer patched");
        assertFalse(FlightGravity.refused(), "a real rewrite is not a refusal");

        // A fresh boot line over the already-patched bytes: the transformer must still say patched,
        // and it must hand the same bytes back byte for byte.
        FlightGravity.resetForTest();
        byte[] again = new FlightGravityTransformer().transform(TARGET, TARGET, patched);
        assertArrayEquals(patched, again, "a second pass must be byte-identical");
        assertTrue(FlightGravity.patched(), "an already-patched class is still patched");
        assertFalse(FlightGravity.refused(), "an already-patched class is not a refusal");
    }

    @Test
    void refusesAWrongShapeOfTheSameNameUntouched() {
        byte[] wrong = FlightGravityPatchTest.worldUtilWithoutProviderTest();

        byte[] out = withSettings(ON, () -> new FlightGravityTransformer().transform(TARGET, TARGET, wrong));

        assertSame(wrong, out, "a refused class must come back untouched");
        assertTrue(FlightGravity.refused(), "a wrong shape must answer refused");
        assertFalse(FlightGravity.patched(), "a wrong shape must never answer patched");
    }

    @Test
    void leavesAnotherClassAloneWithNeitherFlagSet() {
        byte[] other = FlightGravityPatchTest.worldUtilInOtherClass();

        byte[] out = withSettings(ON, () -> new FlightGravityTransformer().transform(OTHER_NAME, OTHER_NAME, other));

        assertSame(other, out, "a class of another name must not be touched");
        assertFalse(FlightGravity.patched(), "a class of another name is not a patch");
        assertFalse(FlightGravity.refused(), "a class of another name is not a refusal");
    }

    @Test
    void patchesTheShippedClassWhenTheJarIsPointedAt() throws Exception {
        String jar = System.getenv(REAL_JAR_ENV);
        Assumptions.assumeTrue(
            jar != null && Files.isRegularFile(Paths.get(jar)),
            "set " + REAL_JAR_ENV + " to the GTNH Galacticraft jar to run the shipped-bytes case");

        byte[] real = readEntry(jar, FlightGravityPatch.TARGET_INTERNAL_NAME + ".class");
        byte[] patched = withSettings(ON, () -> new FlightGravityTransformer().transform(TARGET, TARGET, real));

        assertFalse(Arrays.equals(real, patched), "the shipped class must really change");
        assertEquals(1, hookCalls(patched), "the shipped class must gain the one hook call");
        assertTrue(FlightGravity.patched(), "the shipped class must answer patched");
        assertFalse(FlightGravity.refused());

        // A fresh boot line over the already-patched bytes: the flag must come back, not just the bytes.
        FlightGravity.resetForTest();
        byte[] again = new FlightGravityTransformer().transform(TARGET, TARGET, patched);
        assertArrayEquals(patched, again, "the shipped class: a second pass must be byte-identical");
        assertTrue(FlightGravity.patched(), "the shipped class: a second pass must still answer patched");
        assertFalse(FlightGravity.refused(), "the shipped class: a second pass is not a refusal");
    }

    // --- helpers -----------------------------------------------------------

    /** Runs {@code body} with fixed switches, always clearing them afterwards. */
    private static <T> T withSettings(String configText, Supplier<T> body) {
        FlightGravitySettings.injectForTest(FlightGravitySettings.parse(configText));
        try {
            return body.get();
        } finally {
            FlightGravitySettings.clearInjectedForTest();
        }
    }

    /** How many times the patched class calls this patch's hook. */
    private static int hookCalls(byte[] bytes) {
        ClassNode node = new ClassNode();
        new ClassReader(bytes).accept(node, 0);
        MethodNode method = null;
        for (MethodNode candidate : node.methods) {
            if (FlightGravityPatch.METHOD_NAME.equals(candidate.name)
                && FlightGravityPatch.METHOD_DESC.equals(candidate.desc)) {
                method = candidate;
            }
        }
        if (method == null) {
            return 0;
        }
        int calls = 0;
        for (AbstractInsnNode insn : method.instructions.toArray()) {
            if (insn.getOpcode() != org.objectweb.asm.Opcodes.INVOKESTATIC) {
                continue;
            }
            MethodInsnNode call = (MethodInsnNode) insn;
            if (FlightGravityPatch.HOOK_OWNER.equals(call.owner) && FlightGravityPatch.HOOK_NAME.equals(call.name)
                && FlightGravityPatch.HOOK_DESC.equals(call.desc)) {
                calls++;
            }
        }
        return calls;
    }

    private static byte[] readEntry(String jar, String entry) throws Exception {
        try (ZipFile zip = new ZipFile(jar)) {
            assertTrue(zip.getEntry(entry) != null, jar + " has no " + entry);
            InputStream in = zip.getInputStream(zip.getEntry(entry));
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[4096];
            int read;
            while ((read = in.read(buffer)) != -1) {
                out.write(buffer, 0, read);
            }
            return out.toByteArray();
        }
    }
}
