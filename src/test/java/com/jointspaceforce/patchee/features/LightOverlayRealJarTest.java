package com.jointspaceforce.patchee.features;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.util.CheckClassAdapter;

/**
 * Proves the F7 light-overlay patch against a real NEI 2.8.176-GTNH jar.
 *
 * <p>
 * NEI moved {@code getSpawnMode} out of {@code codechicken.nei.WorldOverlayRenderer}
 * into {@code codechicken.nei.moboverlay.MobOverlayScan$Column}. This test reads
 * that class from the jar, checks it carries exactly the two comparison sites
 * the patch expects, applies the patch, and proves the result differs by exactly
 * two operands and still parses and loads. It also checks the old
 * {@code WorldOverlayRenderer} target no longer carries the patterns.
 *
 * <p>
 * NEI is not on the test classpath, so this reads raw class bytes. Set
 * {@code PATCHEE_NEI_JAR} to a real NEI jar to run it; unset, the test is
 * skipped with an assumption, so a plain build never needs the jar.
 */
class LightOverlayRealJarTest {

    /** Set to a real NEI jar to run these checks; skipped otherwise. */
    private static final String REAL_JAR_ENV = "PATCHEE_NEI_JAR";

    /** The nested class NEI 2.8.176-GTNH keeps its overlay logic in. */
    private static final String TARGET = "codechicken.nei.moboverlay.MobOverlayScan$Column";

    private static final String TARGET_ENTRY = TARGET.replace('.', '/') + ".class";

    /** Where NEI used to keep the logic; it must no longer carry the patterns. */
    private static final String OLD_TARGET_ENTRY = "codechicken/nei/WorldOverlayRenderer.class";

    /** NEI's stock class has one occurrence of each pattern. */
    private static final int ONE_OF_EACH = 1;

    @Test
    void theRealNeiJarPatchesAndStillVerifies() throws Exception {
        String jar = System.getenv(REAL_JAR_ENV);
        Assumptions.assumeTrue(
            jar != null && Files.isRegularFile(Paths.get(jar)),
            "SKIPPED: set " + REAL_JAR_ENV
                + " to a real NEI 2.8.176-GTNH jar to run the real-jar light-overlay checks");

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

        LightOverlayPatch.Result result = LightOverlayPatch.apply(stock, 1);
        assertEquals(LightOverlayPatch.State.PATCHED, result.state(), jar + ": " + TARGET_ENTRY + " did not patch");
        assertNotSame(stock, result.bytes(), jar + ": the patch must return a new array");
        byte[] patched = result.bytes();

        List<Integer> changed = new ArrayList<Integer>();
        for (int i = 0; i < stock.length; i++) {
            if (stock[i] != patched[i]) {
                changed.add(Integer.valueOf(i));
            }
        }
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
            assertEquals(1, patched[position.intValue()], jar + ": patched operand at " + position + " must be 1");
        }

        ClassNode original = classNode(stock, jar);
        ClassNode after = classNode(patched, jar);
        assertEquals(original.name, after.name, jar + ": the patch must not rename the class");
        assertEquals(original.methods.size(), after.methods.size(), jar + ": the patch must not add or remove methods");

        // Structural check: the patched class must still parse as a valid class file.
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
                if (TARGET.equals(n)) {
                    return defineClass(n, bytes, 0, bytes.length);
                }
                return super.findClass(n);
            }
        };
        Class<?> loaded;
        try {
            loaded = Class.forName(TARGET, false, loader);
            loaded.getDeclaredMethods();
        } catch (VerifyError invalid) {
            fail(jar + ": patched " + TARGET + " does not verify: " + invalid);
            return;
        } catch (ClassFormatError invalid) {
            fail(jar + ": patched " + TARGET + " is not a valid class file: " + invalid);
            return;
        }
        assertSame(loader, loaded.getClassLoader(), jar + ": the patched class must come from the throwaway loader");

        System.out.println("REAL-JAR light overlay: PATCHED, " + changed.size() + " bytes changed, jar=" + jar);
    }

    @Test
    void theOldWorldOverlayRendererTargetIsGone() throws Exception {
        String jar = System.getenv(REAL_JAR_ENV);
        Assumptions.assumeTrue(
            jar != null && Files.isRegularFile(Paths.get(jar)),
            "SKIPPED: set " + REAL_JAR_ENV
                + " to a real NEI 2.8.176-GTNH jar to run the real-jar light-overlay checks");

        try (ZipFile zip = new ZipFile(jar)) {
            ZipEntry entry = zip.getEntry(OLD_TARGET_ENTRY);
            if (entry == null) {
                // NEI removed the class entirely; nothing to re-check.
                assertTrue(true, jar + ": " + OLD_TARGET_ENTRY + " is absent, so it cannot carry the patterns");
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
