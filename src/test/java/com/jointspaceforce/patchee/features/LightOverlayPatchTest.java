package com.jointspaceforce.patchee.features;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Label;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * The F7 byte patch itself, against synthetic class bytes.
 *
 * <p>
 * The patch may only ever rewrite the operand of the two {@code bipush 8}
 * instructions inside the one method that carries both comparisons. The method
 * is located by bytecode shape, not by name: NEI 2.8.176-GTNH calls it
 * {@code getSpawnMode(int)} and 2.8.178-GTNH calls it {@code computeSpawnMode(int)}.
 * These tests build real class files with ASM and pin that: exactly two operands
 * change, everything else is byte-identical, a patch that cannot be applied
 * leaves the class untouched, running it twice does nothing the second time, and
 * the same byte patterns in unrelated methods are never touched.
 */
class LightOverlayPatchTest {

    private static final String SPAWN_MODE = "getSpawnMode";

    private static final String SPAWN_MODE_DESC = "(I)B";

    /**
     * A real class file whose spawn-mode method (named {@code getSpawnMode}) carries both sites; the patch finds it by
     * shape.
     */
    private static byte[] spawnModeClass(int blockOperand, int skyOperand, int blockSites) {
        ClassWriter cw = begin("fixtures/Synthetic");
        MethodVisitor mv = cw
            .visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, SPAWN_MODE, SPAWN_MODE_DESC, null, null);
        mv.visitCode();
        Label notCandidate = new Label();
        Label skyLow = new Label();
        for (int i = 0; i < blockSites; i++) {
            mv.visitVarInsn(Opcodes.ILOAD, 0);
            mv.visitIntInsn(Opcodes.BIPUSH, blockOperand);
            mv.visitJumpInsn(Opcodes.IF_ICMPGE, notCandidate);
        }
        mv.visitVarInsn(Opcodes.ILOAD, 0);
        mv.visitIntInsn(Opcodes.BIPUSH, skyOperand);
        mv.visitJumpInsn(Opcodes.IF_ICMPLT, skyLow);
        mv.visitInsn(Opcodes.ICONST_1);
        mv.visitInsn(Opcodes.IRETURN);
        mv.visitLabel(skyLow);
        mv.visitInsn(Opcodes.ICONST_2);
        mv.visitInsn(Opcodes.IRETURN);
        mv.visitLabel(notCandidate);
        mv.visitInsn(Opcodes.ICONST_0);
        mv.visitInsn(Opcodes.IRETURN);
        mv.visitMaxs(0, 0);
        mv.visitEnd();
        cw.visitEnd();
        return cw.toByteArray();
    }

    /**
     * NEI 2.8.178 carries the same two sites in {@code computeSpawnMode(int)B}, preceded by a
     * {@code bipush 8; istore 2} threshold that is not a site.
     */
    private static byte[] computeSpawnModeClass(int blockOperand, int skyOperand) {
        ClassWriter cw = begin("fixtures/Synthetic2178");
        MethodVisitor mv = cw
            .visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "computeSpawnMode", "(I)B", null, null);
        mv.visitCode();
        mv.visitIntInsn(Opcodes.BIPUSH, 8);
        mv.visitVarInsn(Opcodes.ISTORE, 2);
        Label notCandidate = new Label();
        Label skyLow = new Label();
        mv.visitVarInsn(Opcodes.ILOAD, 0);
        mv.visitIntInsn(Opcodes.BIPUSH, blockOperand);
        mv.visitJumpInsn(Opcodes.IF_ICMPGE, notCandidate);
        mv.visitVarInsn(Opcodes.ILOAD, 0);
        mv.visitIntInsn(Opcodes.BIPUSH, skyOperand);
        mv.visitJumpInsn(Opcodes.IF_ICMPLT, skyLow);
        mv.visitInsn(Opcodes.ICONST_1);
        mv.visitInsn(Opcodes.IRETURN);
        mv.visitLabel(skyLow);
        mv.visitInsn(Opcodes.ICONST_2);
        mv.visitInsn(Opcodes.IRETURN);
        mv.visitLabel(notCandidate);
        mv.visitInsn(Opcodes.ICONST_0);
        mv.visitInsn(Opcodes.IRETURN);
        mv.visitMaxs(0, 0);
        mv.visitEnd();
        cw.visitEnd();
        return cw.toByteArray();
    }

    /** A class whose spawn-mode method (named {@code getSpawnMode}) carries the block site only. */
    private static byte[] spawnModeWithoutSkySite() {
        ClassWriter cw = begin("fixtures/HalfSpawn");
        MethodVisitor mv = cw
            .visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, SPAWN_MODE, SPAWN_MODE_DESC, null, null);
        mv.visitCode();
        Label end = new Label();
        mv.visitVarInsn(Opcodes.ILOAD, 0);
        mv.visitIntInsn(Opcodes.BIPUSH, 8);
        mv.visitJumpInsn(Opcodes.IF_ICMPGE, end);
        mv.visitInsn(Opcodes.ICONST_1);
        mv.visitInsn(Opcodes.IRETURN);
        mv.visitLabel(end);
        mv.visitInsn(Opcodes.ICONST_0);
        mv.visitInsn(Opcodes.IRETURN);
        mv.visitMaxs(0, 0);
        mv.visitEnd();
        cw.visitEnd();
        return cw.toByteArray();
    }

    /** A class with two unrelated methods that carry the patterns; no single method carries both. */
    private static byte[] unrelatedMethodsClass(int operand) {
        ClassWriter cw = begin("fixtures/Unrelated");
        addUnrelatedMethod(cw, "alpha", operand);
        addUnrelatedMethod(cw, "beta", operand);
        cw.visitEnd();
        return cw.toByteArray();
    }

    /**
     * A class with one pattern of each kind, each in its own unrelated method. No method carries
     * both, so only the code-range gate can reject this shape.
     */
    private static byte[] splitUnrelatedMethodsClass(int operand) {
        ClassWriter cw = begin("fixtures/SplitUnrelated");
        addShapeMethod(cw, "alpha", operand, Opcodes.IF_ICMPGE);
        addShapeMethod(cw, "beta", operand, Opcodes.IF_ICMPLT);
        cw.visitEnd();
        return cw.toByteArray();
    }

    private static void addShapeMethod(ClassWriter cw, String name, int operand, int jumpOpcode) {
        MethodVisitor mv = cw.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, name, "()V", null, null);
        mv.visitCode();
        Label end = new Label();
        mv.visitInsn(Opcodes.ICONST_0);
        mv.visitIntInsn(Opcodes.BIPUSH, operand);
        mv.visitJumpInsn(jumpOpcode, end);
        mv.visitInsn(Opcodes.RETURN);
        mv.visitLabel(end);
        mv.visitInsn(Opcodes.RETURN);
        mv.visitMaxs(0, 0);
        mv.visitEnd();
    }

    private static void addUnrelatedMethod(ClassWriter cw, String name, int operand) {
        MethodVisitor mv = cw.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, name, "()V", null, null);
        mv.visitCode();
        Label firstEnd = new Label();
        Label secondEnd = new Label();
        mv.visitInsn(Opcodes.ICONST_0);
        mv.visitIntInsn(Opcodes.BIPUSH, operand);
        mv.visitJumpInsn(Opcodes.IF_ICMPGE, firstEnd);
        mv.visitInsn(Opcodes.ICONST_0);
        mv.visitIntInsn(Opcodes.BIPUSH, operand);
        mv.visitJumpInsn(Opcodes.IF_ICMPLT, secondEnd);
        mv.visitInsn(Opcodes.RETURN);
        mv.visitLabel(firstEnd);
        mv.visitInsn(Opcodes.RETURN);
        mv.visitLabel(secondEnd);
        mv.visitInsn(Opcodes.RETURN);
        mv.visitMaxs(0, 0);
        mv.visitEnd();
    }

    private static ClassWriter begin(String name) {
        ClassWriter cw = new ClassWriter(ClassWriter.COMPUTE_FRAMES);
        cw.visit(Opcodes.V1_8, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, name, null, "java/lang/Object", null);
        MethodVisitor init = cw.visitMethod(Opcodes.ACC_PUBLIC, "<init>", "()V", null, null);
        init.visitCode();
        init.visitVarInsn(Opcodes.ALOAD, 0);
        init.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false);
        init.visitInsn(Opcodes.RETURN);
        init.visitMaxs(0, 0);
        init.visitEnd();
        return cw;
    }

    private static int count(byte[] bytes, byte[] needle) {
        int found = 0;
        for (int at = LightOverlayPatch.indexOf(bytes, needle, 0); at
            >= 0; at = LightOverlayPatch.indexOf(bytes, needle, at + 1)) {
            found++;
        }
        return found;
    }

    private static int changedBytes(byte[] before, byte[] after) {
        int changed = 0;
        for (int i = 0; i < before.length; i++) {
            if (before[i] != after[i]) {
                changed++;
            }
        }
        return changed;
    }

    @Test
    void rewritesExactlyTheTwoLightOperands() {
        byte[] original = spawnModeClass(8, 8, 1);
        // Pin the fixture before trusting it: the class really carries one of each pattern.
        assertEquals(1, count(original, LightOverlayPatch.BLOCK_LIGHT_SITE));
        assertEquals(1, count(original, LightOverlayPatch.SKY_LIGHT_SITE));

        LightOverlayPatch.Result result = LightOverlayPatch.apply(original, 1);

        assertEquals(LightOverlayPatch.State.PATCHED, result.state());
        assertNotSame(original, result.bytes());

        byte[] expected = original.clone();
        int block = LightOverlayPatch.indexOf(original, LightOverlayPatch.BLOCK_LIGHT_SITE, 0);
        int sky = LightOverlayPatch.indexOf(original, LightOverlayPatch.SKY_LIGHT_SITE, 0);
        expected[block + 1] = 1;
        expected[sky + 1] = 1;
        assertArrayEquals(expected, result.bytes());

        // the input must never be modified in place
        assertEquals(8, original[block + 1]);
        assertEquals(8, original[sky + 1]);
        // and the difference must be exactly two bytes, both inside the same method body
        assertEquals(LightOverlayPatch.SITE_COUNT, changedBytes(original, result.bytes()));
        assertTrue(ClassCodeRange.rangeContainingBoth(ClassCodeRange.codeRanges(original), block, sky) != null);
    }

    @Test
    void patchesARenamedComputeSpawnModeMethodLikeNei2178() {
        byte[] original = computeSpawnModeClass(8, 8);
        // Pin the fixture: the class really carries one of each pattern, and the leading
        // bipush 8; istore 2 threshold adds no third match.
        assertEquals(1, count(original, LightOverlayPatch.BLOCK_LIGHT_SITE));
        assertEquals(1, count(original, LightOverlayPatch.SKY_LIGHT_SITE));
        byte[] before = original.clone();

        LightOverlayPatch.Result result = LightOverlayPatch.apply(original, 1);

        assertEquals(LightOverlayPatch.State.PATCHED, result.state());
        assertNotSame(original, result.bytes());
        // the input must never be modified in place
        assertArrayEquals(before, original);
        // and the difference must be exactly two bytes
        assertEquals(LightOverlayPatch.SITE_COUNT, changedBytes(original, result.bytes()));

        LightOverlayPatch.Result twice = LightOverlayPatch.apply(result.bytes(), 1);
        assertEquals(LightOverlayPatch.State.ALREADY_PATCHED, twice.state());
        assertSame(result.bytes(), twice.bytes());
    }

    @Test
    void honoursTheConfiguredLevel() {
        // 4 is an arbitrary non-default level: both operands must become 4.
        byte[] result = LightOverlayPatch.apply(spawnModeClass(8, 8, 1), 4)
            .bytes();
        assertTrue(LightOverlayPatch.indexOf(result, new byte[] { (byte) 0x10, (byte) 0x04, (byte) 0xA2 }, 0) >= 0);
        assertTrue(LightOverlayPatch.indexOf(result, new byte[] { (byte) 0x10, (byte) 0x04, (byte) 0xA1 }, 0) >= 0);
        // and NEI's own constants are gone
        assertEquals(-1, LightOverlayPatch.indexOf(result, LightOverlayPatch.BLOCK_LIGHT_SITE, 0));
        assertEquals(-1, LightOverlayPatch.indexOf(result, LightOverlayPatch.SKY_LIGHT_SITE, 0));
    }

    @Test
    void runningItTwiceChangesNothing() {
        byte[] once = LightOverlayPatch.apply(spawnModeClass(8, 8, 1), 1)
            .bytes();
        LightOverlayPatch.Result twice = LightOverlayPatch.apply(once, 1);
        assertEquals(LightOverlayPatch.State.ALREADY_PATCHED, twice.state());
        assertSame(once, twice.bytes());
    }

    @Test
    void leavesAClassWithoutBothPatternsUntouched() {
        byte[] original = spawnModeWithoutSkySite();
        assertEquals(0, count(original, LightOverlayPatch.SKY_LIGHT_SITE));
        LightOverlayPatch.Result result = LightOverlayPatch.apply(original, 1);
        assertEquals(LightOverlayPatch.State.UNEXPECTED_SHAPE, result.state());
        assertSame(original, result.bytes());
    }

    @Test
    void leavesAClassWithRepeatedPatternsUntouched() {
        byte[] original = spawnModeClass(8, 8, 2);
        assertEquals(2, count(original, LightOverlayPatch.BLOCK_LIGHT_SITE));
        LightOverlayPatch.Result result = LightOverlayPatch.apply(original, 1);
        assertEquals(LightOverlayPatch.State.UNEXPECTED_SHAPE, result.state());
        assertSame(original, result.bytes());
    }

    @Test
    void aNullClassIsNotAPatch() {
        assertEquals(
            LightOverlayPatch.State.UNEXPECTED_SHAPE,
            LightOverlayPatch.apply(null, 1)
                .state());
    }

    @Test
    void malformedBytesAreNotAPatch() {
        byte[] garbage = { (byte) 0xCA, (byte) 0xFE, (byte) 0xBA, (byte) 0xBE, 0, 0, 0, 8, 0, 2 };
        LightOverlayPatch.Result result = LightOverlayPatch.apply(garbage, 1);
        assertEquals(LightOverlayPatch.State.UNEXPECTED_SHAPE, result.state());
        assertSame(garbage, result.bytes());
        assertTrue(
            ClassCodeRange.codeRanges(garbage)
                .isEmpty());
    }

    @Test
    void patternsInUnrelatedMethodsAreNotPatched() {
        byte[] original = unrelatedMethodsClass(8);
        // Pin the fixture: the patterns really are there, twice in each method pair.
        assertEquals(2, count(original, LightOverlayPatch.BLOCK_LIGHT_SITE));
        assertEquals(2, count(original, LightOverlayPatch.SKY_LIGHT_SITE));

        LightOverlayPatch.Result result = LightOverlayPatch.apply(original, 1);
        assertEquals(LightOverlayPatch.State.UNEXPECTED_SHAPE, result.state());
        assertSame(original, result.bytes());
    }

    /**
     * One block-light pattern and one sky-light pattern, each in a different method. The
     * exactly-once rule alone would accept this; only the code-range gate rejects it, so this case
     * fails if that gate is removed.
     */
    @Test
    void onePatternPerUnrelatedMethodIsNotPatched() {
        byte[] original = splitUnrelatedMethodsClass(8);
        // Pin the fixture: exactly one of each pattern, and no single method carries both.
        assertEquals(1, count(original, LightOverlayPatch.BLOCK_LIGHT_SITE));
        assertEquals(1, count(original, LightOverlayPatch.SKY_LIGHT_SITE));
        int block = LightOverlayPatch.indexOf(original, LightOverlayPatch.BLOCK_LIGHT_SITE, 0);
        int sky = LightOverlayPatch.indexOf(original, LightOverlayPatch.SKY_LIGHT_SITE, 0);
        assertNull(ClassCodeRange.rangeContainingBoth(ClassCodeRange.codeRanges(original), block, sky));

        LightOverlayPatch.Result result = LightOverlayPatch.apply(original, 1);
        assertEquals(LightOverlayPatch.State.UNEXPECTED_SHAPE, result.state());
        assertSame(original, result.bytes());
    }

    @Test
    void unrelatedPatchedConstantsAreNotReportedAsAlreadyPatched() {
        byte[] original = unrelatedMethodsClass(9);
        assertEquals(2, count(original, new byte[] { (byte) 0x10, (byte) 0x09, (byte) 0xA2 }));
        assertEquals(2, count(original, new byte[] { (byte) 0x10, (byte) 0x09, (byte) 0xA1 }));

        LightOverlayPatch.Result result = LightOverlayPatch.apply(original, 9);
        assertEquals(LightOverlayPatch.State.UNEXPECTED_SHAPE, result.state());
        assertSame(original, result.bytes());
    }

    @Test
    void aClassAlreadyPatchedInsideSpawnModeIsRecognised() {
        byte[] original = spawnModeClass(1, 1, 1);
        assertEquals(1, count(original, new byte[] { (byte) 0x10, (byte) 0x01, (byte) 0xA2 }));
        assertEquals(1, count(original, new byte[] { (byte) 0x10, (byte) 0x01, (byte) 0xA1 }));

        LightOverlayPatch.Result result = LightOverlayPatch.apply(original, 1);
        assertEquals(LightOverlayPatch.State.ALREADY_PATCHED, result.state());
        assertSame(original, result.bytes());
    }

    @Test
    void theTargetClassAndBothPatternsArePinned() {
        assertEquals("codechicken.nei.moboverlay.MobOverlayScan$Column", LightOverlayPatch.TARGET_CLASS);
        assertArrayEquals(new byte[] { (byte) 0x10, (byte) 0x08, (byte) 0xA2 }, LightOverlayPatch.BLOCK_LIGHT_SITE);
        assertArrayEquals(new byte[] { (byte) 0x10, (byte) 0x08, (byte) 0xA1 }, LightOverlayPatch.SKY_LIGHT_SITE);
    }
}
