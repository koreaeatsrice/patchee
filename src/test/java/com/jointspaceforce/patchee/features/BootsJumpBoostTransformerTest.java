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
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

import com.jointspaceforce.patchee.asm.BootsJumpBoostTransformer;

/**
 * The BootsJumpBoost transformer end to end: the class-load entry point, the settings gate, the
 * byte rewrite and the flags the boot line reads.
 *
 * <p>
 * The patch-level tests prove what the bytes look like; this one proves the transformer publishes
 * the right outcome. A real-shaped handler must come back rewritten and answer {@code patched}; a
 * handler of the same name whose shape the patch does not know must come back untouched and answer
 * {@code refused}; and a class of another name must come back untouched with neither flag set. The
 * shapes are the synthetic Thaumcraft fixtures from {@link BootsJumpBoostPatchTest}, so the two
 * tests cannot drift apart.
 */
class BootsJumpBoostTransformerTest {

    /** Set to the Thaumcraft jar to run the shipped-bytes case; skipped otherwise. */
    private static final String REAL_JAR_ENV = "PATCHEE_TC_JAR";

    private static final String TARGET = BootsJumpBoostPatch.TARGET_CLASS;

    private static final String ON = "B:enabled=true\nB:enableBootsJumpBoostHoverSuppress=true\n";

    private static final String OTHER_NAME = "com.example.OtherEntity";

    @BeforeEach
    void forgetTheLastBoot() {
        BootsJumpBoost.resetForTest();
    }

    @Test
    void patchesTheRealShapeAndMarksPatched() {
        byte[] original = BootsJumpBoostPatchTest
            .handler(BootsJumpBoostPatch.TARGET_INTERNAL_NAME, BootsJumpBoostPatchTest.Shape.EVENT);

        byte[] patched = withSettings(ON, () -> new BootsJumpBoostTransformer().transform(TARGET, TARGET, original));

        assertNotSame(original, patched, "a real shape must be handed back as new bytes");
        assertFalse(Arrays.equals(original, patched), "a real shape must really change the bytes");
        assertEquals(1, hookCalls(patched), "the patched bytes must carry the one hook call");
        assertEquals(0, boostLiterals(patched), "the 0.275 literal must be gone");
        assertTrue(BootsJumpBoost.patched(), "a real rewrite must answer patched");
        assertFalse(BootsJumpBoost.refused(), "a real rewrite is not a refusal");

        // A fresh boot line over the already-patched bytes: the transformer must still say patched,
        // and it must hand the same bytes back byte for byte.
        BootsJumpBoost.resetForTest();
        byte[] again = new BootsJumpBoostTransformer().transform(TARGET, TARGET, patched);
        assertArrayEquals(patched, again, "a second pass must be byte-identical");
        assertTrue(BootsJumpBoost.patched(), "an already-patched class is still patched");
        assertFalse(BootsJumpBoost.refused(), "an already-patched class is not a refusal");
    }

    @Test
    void refusesAWrongShapeOfTheSameNameUntouched() {
        byte[] wrong = BootsJumpBoostPatchTest
            .handler(BootsJumpBoostPatch.TARGET_INTERNAL_NAME, BootsJumpBoostPatchTest.Shape.NO_BOOST);

        byte[] out = withSettings(ON, () -> new BootsJumpBoostTransformer().transform(TARGET, TARGET, wrong));

        assertSame(wrong, out, "a refused class must come back untouched");
        assertTrue(BootsJumpBoost.refused(), "a wrong shape must answer refused");
        assertFalse(BootsJumpBoost.patched(), "a wrong shape must never answer patched");
    }

    @Test
    void leavesAnotherClassAloneWithNeitherFlagSet() {
        byte[] other = BootsJumpBoostPatchTest.handler("com/example/OtherEntity", BootsJumpBoostPatchTest.Shape.EVENT);

        byte[] out = withSettings(ON, () -> new BootsJumpBoostTransformer().transform(OTHER_NAME, OTHER_NAME, other));

        assertSame(other, out, "a class of another name must not be touched");
        assertFalse(BootsJumpBoost.patched(), "a class of another name is not a patch");
        assertFalse(BootsJumpBoost.refused(), "a class of another name is not a refusal");
    }

    @Test
    void patchesTheShippedClassWhenTheJarIsPointedAt() throws Exception {
        String jar = System.getenv(REAL_JAR_ENV);
        Assumptions.assumeTrue(
            jar != null && Files.isRegularFile(Paths.get(jar)),
            "set " + REAL_JAR_ENV + " to the Thaumcraft jar to run the shipped-bytes case");

        byte[] real = readEntry(jar, BootsJumpBoostPatch.TARGET_INTERNAL_NAME + ".class");
        byte[] patched = withSettings(ON, () -> new BootsJumpBoostTransformer().transform(TARGET, TARGET, real));

        assertFalse(Arrays.equals(real, patched), "the shipped class must really change");
        assertEquals(1, hookCalls(patched), "the shipped class must gain the one hook call");
        assertEquals(0, boostLiterals(patched), "the shipped class must lose the 0.275 literal");
        assertTrue(BootsJumpBoost.patched(), "the shipped class must answer patched");
        assertFalse(BootsJumpBoost.refused());

        // A fresh boot line over the already-patched bytes: the flag must come back, not just the bytes.
        BootsJumpBoost.resetForTest();
        byte[] again = new BootsJumpBoostTransformer().transform(TARGET, TARGET, patched);
        assertArrayEquals(patched, again, "the shipped class: a second pass must be byte-identical");
        assertTrue(BootsJumpBoost.patched(), "the shipped class: a second pass must still answer patched");
        assertFalse(BootsJumpBoost.refused(), "the shipped class: a second pass is not a refusal");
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

    /** How many times the patched handler calls this patch's hook. */
    private static int hookCalls(byte[] bytes) {
        MethodNode method = method(bytes);
        if (method == null) {
            return 0;
        }
        int calls = 0;
        for (AbstractInsnNode insn : method.instructions.toArray()) {
            if (insn.getOpcode() != Opcodes.INVOKESTATIC) {
                continue;
            }
            MethodInsnNode call = (MethodInsnNode) insn;
            if (BootsJumpBoostPatch.HOOK_OWNER.equals(call.owner) && BootsJumpBoostPatch.HOOK_NAME.equals(call.name)
                && BootsJumpBoostPatch.HOOK_DESC.equals(call.desc)) {
                calls++;
            }
        }
        return calls;
    }

    /** How many 0.275 literals the patched handler still carries. */
    private static int boostLiterals(byte[] bytes) {
        MethodNode method = method(bytes);
        if (method == null) {
            return 0;
        }
        int literals = 0;
        for (AbstractInsnNode insn : method.instructions.toArray()) {
            if (insn.getOpcode() != Opcodes.LDC) {
                continue;
            }
            Object cst = ((org.objectweb.asm.tree.LdcInsnNode) insn).cst;
            if (cst instanceof Double && (Double) cst == BootsJumpBoostPatch.BOOST_CONSTANT) {
                literals++;
            }
        }
        return literals;
    }

    private static MethodNode method(byte[] bytes) {
        ClassNode node = new ClassNode();
        new ClassReader(bytes).accept(node, 0);
        for (MethodNode candidate : node.methods) {
            if (BootsJumpBoostPatch.METHOD_NAME.equals(candidate.name)
                && BootsJumpBoostPatch.METHOD_DESC.equals(candidate.desc)) {
                return candidate;
            }
        }
        return null;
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
