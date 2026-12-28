package com.jointspaceforce.patchee.features;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Method;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.IntInsnNode;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.util.CheckClassAdapter;

import com.jointspaceforce.patchee.asm.LightOverlayTransformer;

/**
 * Proves the F7 light-overlay patch against a real NEI 2.8.176-GTNH or 2.8.178-GTNH jar.
 *
 * <p>
 * NEI moved the overlay logic out of {@code codechicken.nei.WorldOverlayRenderer}
 * into {@code codechicken.nei.moboverlay.MobOverlayScan$Column}. NEI 2.8.176-GTNH
 * calls the method {@code getSpawnMode(int)}; 2.8.178-GTNH renamed it
 * {@code computeSpawnMode(int)}. This test finds the method by bytecode shape, not by
 * name: it reads the class from the jar, walks every method's instructions, requires
 * exactly one method to carry the two comparison sites the patch expects, applies the
 * patch, and proves the result differs by exactly two operands and still parses and
 * loads. It also drives the real class transformer over the stock bytes, so the class
 * name gate and the patch are tested together, and it checks the old
 * {@code WorldOverlayRenderer} target no longer carries the patterns.
 *
 * <p>
 * The main proof pins the settings itself, so it never depends on the local
 * config file. It is disabled only when {@code PATCHEE_NEI_JAR} is unset; when
 * the variable is set but blank, or names no file, the test fails with a message
 * naming the variable. A separate final check reads the real file and asserts the
 * outcome matches it, whatever it holds.
 */
@EnabledIfEnvironmentVariable(named = LightOverlayRealJarTest.REAL_JAR_ENV, matches = ".*")
class LightOverlayRealJarTest {

    /** Set to a real NEI jar to run these checks; the class is skipped otherwise. */
    static final String REAL_JAR_ENV = "PATCHEE_NEI_JAR";

    private static final String TARGET_ENTRY = LightOverlayPatch.TARGET_CLASS.replace('.', '/') + ".class";

    /** Where NEI used to keep the logic; it must no longer carry the patterns. */
    private static final String OLD_TARGET_ENTRY = "codechicken/nei/WorldOverlayRenderer.class";

    /** NEI's stock class has one occurrence of each pattern. */
    private static final int ONE_OF_EACH = 1;

    @Test
    void theRealNeiJarPatchesAndStillVerifies() throws Exception {
        String jar = neiJar();

        byte[] stock;
        try (ZipFile zip = new ZipFile(jar)) {
            stock = readClass(zip, TARGET_ENTRY, jar);
        }

        assertEquals(
            ONE_OF_EACH,
            count(stock, LightOverlayPatch.BLOCK_LIGHT_SITE),
            jar + ": " + TARGET_ENTRY + " must carry exactly one block-light bipush 8 pattern");
        assertEquals(
            ONE_OF_EACH,
            count(stock, LightOverlayPatch.SKY_LIGHT_SITE),
            jar + ": " + TARGET_ENTRY + " must carry exactly one sky-light bipush 8 pattern");

        int block = LightOverlayPatch.indexOf(stock, LightOverlayPatch.BLOCK_LIGHT_SITE, 0);
        int sky = LightOverlayPatch.indexOf(stock, LightOverlayPatch.SKY_LIGHT_SITE, 0);

        // Pin the settings here so the proof never reads the developer's config file.
        LightOverlaySettings pinned = LightOverlaySettings.parse("I:lightOverlay.maxLightNormal=0");
        int constant = LightOverlayThreshold.constantFor(pinned.maxLight());
        assertEquals(1, constant, jar + ": light level 0 must pin the applied constant to 1, was " + constant);

        LightOverlayPatch.Result result = LightOverlayPatch.apply(stock, constant);
        assertEquals(LightOverlayPatch.State.PATCHED, result.state(), jar + ": " + TARGET_ENTRY + " did not patch");
        assertNotSame(stock, result.bytes(), jar + ": the patch must return a new array");
        byte[] patched = result.bytes();

        List<Integer> changed = changedBytes(stock, patched);
        assertEquals(
            LightOverlayPatch.SITE_COUNT,
            changed.size(),
            jar + ": the patch must change exactly " + LightOverlayPatch.SITE_COUNT + " bytes, changed " + changed);
        assertEquals(
            Integer.valueOf(block + 1),
            changed.get(0),
            jar + ": the first changed byte must be the block-light operand");
        assertEquals(
            Integer.valueOf(sky + 1),
            changed.get(1),
            jar + ": the second changed byte must be the sky-light operand");
        for (Integer position : changed) {
            assertEquals(8, stock[position.intValue()], jar + ": original operand at " + position + " must be 8");
            assertEquals(
                constant,
                patched[position.intValue()],
                jar + ": patched operand at " + position + " must be the applied constant");
        }

        // Method-body proof: both sites sit in one method body (getSpawnMode(int) in 2.8.176-GTNH,
        // computeSpawnMode(int) in 2.8.178-GTNH), found by shape rather than by name.
        int[] stockJumps = sitesInOneMethod(stock, jar, LightOverlayThreshold.NEI_DEFAULT_CONSTANT);
        assertEquals(
            Opcodes.IF_ICMPGE,
            stockJumps[0],
            jar + ": the first bipush 8 must be followed by if_icmpge (the block-light gate)");
        assertEquals(
            Opcodes.IF_ICMPLT,
            stockJumps[1],
            jar + ": the second bipush 8 must be followed by if_icmplt (the sky-light boundary)");
        int[] patchedJumps = sitesInOneMethod(patched, jar, constant);
        assertEquals(stockJumps[0], patchedJumps[0], jar + ": the block-light jump must not change");
        assertEquals(stockJumps[1], patchedJumps[1], jar + ": the sky-light jump must not change");

        // Drive the transformer, not just the patch: name gate plus patch in one call, with the
        // pinned settings, so the outcome does not depend on the local config file.
        byte[] viaTransformer = new LightOverlayTransformer(pinned)
            .transform(LightOverlayPatch.TARGET_CLASS, LightOverlayPatch.TARGET_CLASS, stock);
        assertEquals(stock.length, viaTransformer.length, jar + ": the transformer must not change the class length");
        List<Integer> viaChanged = changedBytes(stock, viaTransformer);
        assertEquals(
            LightOverlayPatch.SITE_COUNT,
            viaChanged.size(),
            jar + ": the transformer must change exactly "
                + LightOverlayPatch.SITE_COUNT
                + " bytes, changed "
                + viaChanged);
        for (Integer position : viaChanged) {
            assertEquals(8, stock[position.intValue()], jar + ": original operand at " + position + " must be 8");
            assertEquals(
                constant,
                viaTransformer[position.intValue()],
                jar + ": transformed operand at " + position + " must be the applied constant");
        }
        assertEquals(
            LightOverlayPatch.State.ALREADY_PATCHED,
            LightOverlayPatch.apply(viaTransformer, constant)
                .state(),
            jar + ": the transformer output must already carry the patch");

        assertSame(
            stock,
            new LightOverlayTransformer(pinned)
                .transform("codechicken.nei.WorldOverlayRenderer", "codechicken.nei.WorldOverlayRenderer", stock),
            "the old class must pass through untouched");

        byte[] viaTransformedName = new LightOverlayTransformer(pinned)
            .transform("some.other.Name", LightOverlayPatch.TARGET_CLASS, stock);
        assertEquals(
            LightOverlayPatch.SITE_COUNT,
            changedBytes(stock, viaTransformedName).size(),
            jar + ": the transformer must also match on transformedName alone");

        ClassNode original = classNode(stock, jar);
        ClassNode after = classNode(patched, jar);
        assertEquals(original.name, after.name, jar + ": the patch must not rename the class");
        assertEquals(original.methods.size(), after.methods.size(), jar + ": the patch must not add or remove methods");

        // Structural check only: checkDataFlow stays false because the verifier needs NEI and
        // Minecraft classes on the classpath. JVM verification is proven by the throwaway loader below,
        // which links the class.
        new ClassReader(patched).accept(new CheckClassAdapter(new ClassWriter(0), false), 0);

        // Load proof: a throwaway loader defines the patched bytes over the real jar.
        final byte[] bytes = patched;
        ClassLoader loader = new URLClassLoader(
            new URL[] { Paths.get(jar)
                .toUri()
                .toURL() },
            LightOverlayRealJarTest.class.getClassLoader()) {

            @Override
            protected Class<?> findClass(String n) throws ClassNotFoundException {
                if (LightOverlayPatch.TARGET_CLASS.equals(n)) {
                    return defineClass(n, bytes, 0, bytes.length);
                }
                return super.findClass(n);
            }
        };
        Class<?> loaded;
        Method[] declared;
        try {
            loaded = Class.forName(LightOverlayPatch.TARGET_CLASS, false, loader);
            // getDeclaredMethods() links and verifies the class, so an invalid patch throws VerifyError here.
            declared = loaded.getDeclaredMethods();
        } catch (VerifyError invalid) {
            fail(jar + ": patched " + LightOverlayPatch.TARGET_CLASS + " does not verify: " + invalid);
            return;
        } catch (ClassFormatError invalid) {
            fail(jar + ": patched " + LightOverlayPatch.TARGET_CLASS + " is not a valid class file: " + invalid);
            return;
        }
        boolean hasSpawnMode = false;
        for (Method method : declared) {
            Class<?>[] parameters = method.getParameterTypes();
            if (parameters.length == 1 && parameters[0] == int.class && method.getReturnType() == byte.class) {
                hasSpawnMode = true;
                break;
            }
        }
        assertTrue(
            hasSpawnMode,
            jar + ": patched "
                + LightOverlayPatch.TARGET_CLASS
                + " has no declared method with descriptor (I)B among "
                + declared.length
                + " declared methods");
        assertSame(loader, loaded.getClassLoader(), jar + ": the patched class must come from the throwaway loader");

        // The real-file path, checked on its own: the no-arg transformer reads config/patchee.cfg, so the
        // outcome must match whatever that file holds — stock when the tweak is off or at NEI's own level,
        // the patched operands otherwise. No assumption about the file, and no skip.
        LightOverlaySettings live = LightOverlaySettings.read();
        int liveConstant = LightOverlayThreshold.constantFor(live.maxLight());
        byte[] viaLive = new LightOverlayTransformer()
            .transform(LightOverlayPatch.TARGET_CLASS, LightOverlayPatch.TARGET_CLASS, stock);
        if (!live.enabled() || liveConstant == LightOverlayThreshold.NEI_DEFAULT_CONSTANT) {
            assertSame(
                stock,
                viaLive,
                jar + ": the live config (enabled="
                    + live.enabled()
                    + ", maxLight="
                    + live.maxLight()
                    + ") changes nothing, so the class must stay stock");
        } else {
            assertEquals(stock.length, viaLive.length, jar + ": the live transform must not change the class length");
            List<Integer> liveChanged = changedBytes(stock, viaLive);
            assertEquals(
                LightOverlayPatch.SITE_COUNT,
                liveChanged.size(),
                jar + ": the live config must change exactly "
                    + LightOverlayPatch.SITE_COUNT
                    + " bytes, changed "
                    + liveChanged);
            for (Integer position : liveChanged) {
                assertEquals(8, stock[position.intValue()], jar + ": original operand at " + position + " must be 8");
                assertEquals(
                    liveConstant,
                    viaLive[position.intValue()],
                    jar + ": live-transformed operand at " + position + " must match maxLight=" + live.maxLight());
            }
        }

        System.out.println("REAL-JAR light overlay: PATCHED, " + changed.size() + " bytes changed, jar=" + jar);
    }

    @Test
    void theOldWorldOverlayRendererTargetIsGone() throws Exception {
        assertNotEquals(
            "codechicken.nei.WorldOverlayRenderer",
            LightOverlayPatch.TARGET_CLASS,
            "NEI moved the overlay logic out of WorldOverlayRenderer; the transformer must follow");

        String jar = neiJar();

        try (ZipFile zip = new ZipFile(jar)) {
            ZipEntry entry = zip.getEntry(OLD_TARGET_ENTRY);
            if (entry == null) {
                // NEI does not ship this class, so there is no old site to re-check.
                return;
            }
            byte[] bytes = readClass(zip, OLD_TARGET_ENTRY, jar);
            int block = count(bytes, LightOverlayPatch.BLOCK_LIGHT_SITE);
            int sky = count(bytes, LightOverlayPatch.SKY_LIGHT_SITE);
            if (block != 0 || sky != 0) {
                fail(
                    jar + ": "
                        + OLD_TARGET_ENTRY
                        + " carries the light-overlay patterns again (block="
                        + block
                        + ", sky="
                        + sky
                        + ") - NEI moved the logic back, re-check the transformer target");
            }
        }
    }

    /**
     * Walks every method of the class and returns the opcode that follows each of the two
     * {@code bipush} comparison guards, in order, after asserting exactly one method carries the
     * sites and each operand is {@code expectedOperand}. No method name or descriptor is matched.
     */
    private static int[] sitesInOneMethod(byte[] bytes, String jar, int expectedOperand) {
        ClassNode node = classNode(bytes, jar);
        MethodNode methodWithSites = null;
        List<Integer> operands = new ArrayList<Integer>();
        List<Integer> jumps = new ArrayList<Integer>();
        int methodsWithSites = 0;
        for (MethodNode candidate : node.methods) {
            List<Integer> candidateOperands = new ArrayList<Integer>();
            List<Integer> candidateJumps = new ArrayList<Integer>();
            for (AbstractInsnNode insn = candidate.instructions.getFirst(); insn != null; insn = insn.getNext()) {
                if (!(insn instanceof IntInsnNode) || insn.getOpcode() != Opcodes.BIPUSH) {
                    continue;
                }
                // Labels, line numbers and frames are nodes too; skip them to the next real instruction.
                AbstractInsnNode next = insn.getNext();
                while (next != null && next.getOpcode() < 0) {
                    next = next.getNext();
                }
                if (next instanceof JumpInsnNode
                    && (next.getOpcode() == Opcodes.IF_ICMPGE || next.getOpcode() == Opcodes.IF_ICMPLT)) {
                    candidateOperands.add(Integer.valueOf(((IntInsnNode) insn).operand));
                    candidateJumps.add(Integer.valueOf(next.getOpcode()));
                }
            }
            if (!candidateOperands.isEmpty()) {
                methodsWithSites++;
                methodWithSites = candidate;
                operands = candidateOperands;
                jumps = candidateJumps;
            }
        }
        if (methodsWithSites != 1) {
            return fail(
                jar + ": expected exactly one method in "
                    + LightOverlayPatch.TARGET_CLASS
                    + " to carry bipush comparison guards, found "
                    + methodsWithSites
                    + " - the light-overlay sites cannot be checked");
        }
        assertEquals(
            LightOverlayPatch.SITE_COUNT,
            operands.size(),
            jar + ": "
                + LightOverlayPatch.TARGET_CLASS
                + "."
                + methodWithSites.name
                + " must have exactly "
                + LightOverlayPatch.SITE_COUNT
                + " bipush comparison guards, found "
                + operands.size()
                + " "
                + operands);
        for (Integer operand : operands) {
            assertEquals(
                Integer.valueOf(expectedOperand),
                operand,
                jar + ": comparison operand in " + methodWithSites.name + " must be " + expectedOperand);
        }
        return new int[] { jumps.get(0)
            .intValue(),
            jumps.get(1)
                .intValue() };
    }

    /** Every index at which {@code after} differs from {@code before}. */
    private static List<Integer> changedBytes(byte[] before, byte[] after) {
        assertEquals(before.length, after.length, "the two class files must have the same length");
        List<Integer> changed = new ArrayList<Integer>();
        for (int i = 0; i < before.length; i++) {
            if (before[i] != after[i]) {
                changed.add(Integer.valueOf(i));
            }
        }
        return changed;
    }

    /** The NEI jar named by {@link #REAL_JAR_ENV}; a set var that is blank or names no file fails loudly. */
    private static String neiJar() {
        String jar = System.getenv(REAL_JAR_ENV);
        if (jar == null) {
            throw new IllegalStateException(
                REAL_JAR_ENV + " must name a real NEI 2.8.176-GTNH or 2.8.178-GTNH jar file, was unset");
        }
        if (jar.trim()
            .isEmpty()) {
            throw new IllegalStateException(
                REAL_JAR_ENV + " is set but blank; it must name a real NEI 2.8.176-GTNH or 2.8.178-GTNH jar file");
        }
        if (!Files.isRegularFile(Paths.get(jar))) {
            throw new IllegalStateException(
                REAL_JAR_ENV + " must name a real NEI 2.8.176-GTNH or 2.8.178-GTNH jar file, was: "
                    + jar
                    + " (no such file)");
        }
        return jar;
    }

    /** The class bytes from the jar, or a failure naming the jar and the missing entry. */
    private static byte[] readClass(ZipFile zip, String entryName, String jar) throws IOException {
        ZipEntry entry = zip.getEntry(entryName);
        if (entry == null) {
            return fail(jar + ": no " + entryName + " - the light-overlay class name is stale");
        }
        try (InputStream in = zip.getInputStream(entry)) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[4096];
            int read;
            while ((read = in.read(buffer)) != -1) {
                out.write(buffer, 0, read);
            }
            return out.toByteArray();
        }
    }

    /** How many times {@code needle} occurs in {@code haystack}. */
    private static int count(byte[] haystack, byte[] needle) {
        int found = 0;
        for (int at = LightOverlayPatch.indexOf(haystack, needle, 0); at
            >= 0; at = LightOverlayPatch.indexOf(haystack, needle, at + 1)) {
            found++;
        }
        return found;
    }

    /** The class node, read with ASM; fails loudly if the bytes no longer parse. */
    private static ClassNode classNode(byte[] bytes, String jar) {
        try {
            ClassNode node = new ClassNode();
            new ClassReader(bytes).accept(node, 0);
            return node;
        } catch (RuntimeException invalid) {
            return fail(jar + ": the class bytes do not parse as a class file: " + invalid);
        }
    }
}
