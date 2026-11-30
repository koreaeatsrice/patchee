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
 * instructions inside NEI's {@code getSpawnMode(int)}. These tests build real
 * class files with ASM and pin that: exactly two operands change, everything
 * else is byte-identical, a patch that cannot be applied leaves the class
 * untouched, running it twice does nothing the second time, and the same byte
 * patterns in unrelated methods are never touched.
 */
class LightOverlayPatchTest {

    private static final String SPAWN_MODE = "getSpawnMode";

    private static final String SPAWN_MODE_DESC = "(I)B";

    /** A real class file whose {@code getSpawnMode(int)B} carries both sites. */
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

    /** A class whose {@code getSpawnMode(int)B} carries the block site only. */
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

    /** A class with two unrelated methods that carry the patterns and no {@code getSpawnMode}. */
    private static byte[] unrelatedMethodsClass(int operand) {
        ClassWriter cw = begin("fixtures/Unrelated");
        addUnrelatedMethod(cw, "alpha", operand);
        addUnrelatedMethod(cw, "beta", operand);
        cw.visitEnd();
        return cw.toByteArray();
    }

    /**
     * A class with one pattern of each kind, each in its own unrelated method, and no
     * {@code getSpawnMode}. Only the code-range gate can reject this shape.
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
        // and the difference must be exactly two bytes, both inside the method body
        assertEquals(LightOverlayPatch.SITE_COUNT, changedBytes(original, result.bytes()));
        int[] code = ClassCodeRange.codeFor(original, SPAWN_MODE, SPAWN_MODE_DESC);
        assertTrue(code != null && block >= code[0] && block < code[1]);
        assertTrue(sky >= code[0] && sky < code[1]);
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
        assertNull(ClassCodeRange.codeFor(garbage, SPAWN_MODE, SPAWN_MODE_DESC));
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
     * One block-light pattern and one sky-light pattern, each in a different method and no
     * {@code getSpawnMode}. The exactly-once rule alone would accept this; only the code-range
     * gate rejects it, so this case fails if that gate is removed.
     */
    @Test
    void onePatternPerUnrelatedMethodIsNotPatched() {
        byte[] original = splitUnrelatedMethodsClass(8);
        // Pin the fixture: exactly one of each pattern, and the target method is absent.
        assertEquals(1, count(original, LightOverlayPatch.BLOCK_LIGHT_SITE));
        assertEquals(1, count(original, LightOverlayPatch.SKY_LIGHT_SITE));
        assertNull(ClassCodeRange.codeFor(original, SPAWN_MODE, SPAWN_MODE_DESC));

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
