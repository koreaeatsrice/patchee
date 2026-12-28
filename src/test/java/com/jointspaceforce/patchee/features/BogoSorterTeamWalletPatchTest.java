package com.jointspaceforce.patchee.features;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Label;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.FrameNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.util.Textifier;
import org.objectweb.asm.util.TraceMethodVisitor;

/**
 * The BogoSorter team-wallet byte patch, against synthetic class bytes.
 *
 * <p>
 * The patch may only rename one {@code GETFIELD} from {@code soloTeam} to
 * {@code allowSoloTeamWallet}, and only after the shipped TeamSettings class is
 * read and found to declare the new field. These tests build real class files
 * with ASM and pin every branch of that decision: the rewrite keeps the owner,
 * descriptor and stack-map frames; a fixed upstream is reported and not even
 * read through the loader; a still-old or absent declaration is not needed; and
 * every other shape leaves the bytes untouched.
 */
class BogoSorterTeamWalletPatchTest {

    private static final String TARGET_INTERNAL = BogoSorterTeamWalletPatch.TARGET_CLASS.replace('.', '/');

    private static final String TEAM_SETTINGS_INTERNAL = BogoSorterTeamWalletPatch.FIELD_OWNER;

    private static final String TEAM_SETTINGS_DESC = "L" + TEAM_SETTINGS_INTERNAL + ";";

    // --- target class fixtures ---------------------------------------------

    /** A target class with the method and the given number of reads of one field. */
    private static byte[] vendingCompat(String methodName, String methodDesc, String fieldName, int reads) {
        ClassWriter cw = begin(TARGET_INTERNAL);
        MethodVisitor mv = cw.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, methodName, methodDesc, null, null);
        mv.visitCode();
        if (reads == 0) {
            mv.visitInsn(Opcodes.ICONST_1);
            mv.visitInsn(Opcodes.IRETURN);
        } else if (reads == 1) {
            Label otherwise = new Label();
            mv.visitVarInsn(Opcodes.ALOAD, 0);
            mv.visitJumpInsn(Opcodes.IFNULL, otherwise);
            mv.visitFieldInsn(Opcodes.GETSTATIC, TEAM_SETTINGS_INTERNAL, "INSTANCE", TEAM_SETTINGS_DESC);
            mv.visitFieldInsn(Opcodes.GETFIELD, TEAM_SETTINGS_INTERNAL, fieldName, "Z");
            mv.visitInsn(Opcodes.IRETURN);
            mv.visitLabel(otherwise);
            mv.visitInsn(Opcodes.ICONST_0);
            mv.visitInsn(Opcodes.IRETURN);
        } else {
            Label zero = new Label();
            for (int i = 0; i < reads; i++) {
                mv.visitFieldInsn(Opcodes.GETSTATIC, TEAM_SETTINGS_INTERNAL, "INSTANCE", TEAM_SETTINGS_DESC);
                mv.visitFieldInsn(Opcodes.GETFIELD, TEAM_SETTINGS_INTERNAL, fieldName, "Z");
                mv.visitJumpInsn(Opcodes.IFEQ, zero);
            }
            mv.visitInsn(Opcodes.ICONST_1);
            mv.visitInsn(Opcodes.IRETURN);
            mv.visitLabel(zero);
            mv.visitInsn(Opcodes.ICONST_0);
            mv.visitInsn(Opcodes.IRETURN);
        }
        mv.visitMaxs(0, 0);
        mv.visitEnd();
        addOtherMethod(cw);
        cw.visitEnd();
        return cw.toByteArray();
    }

    /** The stock GT:NH shape: one old read, and a branch so real frames exist. */
    private static byte[] stockTarget() {
        return vendingCompat(
            BogoSorterTeamWalletPatch.METHOD_NAME,
            BogoSorterTeamWalletPatch.METHOD_DESC,
            BogoSorterTeamWalletPatch.OLD_FIELD,
            1);
    }

    /** A target with a differently named method that still reads the old field. */
    private static byte[] wrongMethodName() {
        return vendingCompat(
            "somethingElse",
            BogoSorterTeamWalletPatch.METHOD_DESC,
            BogoSorterTeamWalletPatch.OLD_FIELD,
            1);
    }

    /** A target with the right method name but the wrong descriptor. */
    private static byte[] wrongDescriptor() {
        ClassWriter cw = begin(TARGET_INTERNAL);
        MethodVisitor mv = cw.visitMethod(
            Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC,
            BogoSorterTeamWalletPatch.METHOD_NAME,
            "(I)Z",
            null,
            null);
        mv.visitCode();
        mv.visitFieldInsn(Opcodes.GETSTATIC, TEAM_SETTINGS_INTERNAL, "INSTANCE", TEAM_SETTINGS_DESC);
        mv.visitFieldInsn(Opcodes.GETFIELD, TEAM_SETTINGS_INTERNAL, BogoSorterTeamWalletPatch.OLD_FIELD, "Z");
        mv.visitInsn(Opcodes.IRETURN);
        mv.visitMaxs(0, 0);
        mv.visitEnd();
        cw.visitEnd();
        return cw.toByteArray();
    }

    /** A target with no matching method at all. */
    private static byte[] missingMethod() {
        ClassWriter cw = begin(TARGET_INTERNAL);
        cw.visitEnd();
        return cw.toByteArray();
    }

    /** A class with a well-formed constructor and another branch-bearing method. */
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

    private static void addOtherMethod(ClassWriter cw) {
        MethodVisitor mv = cw
            .visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "other", "(Ljava/lang/String;)Z", null, null);
        mv.visitCode();
        Label absent = new Label();
        mv.visitVarInsn(Opcodes.ALOAD, 0);
        mv.visitJumpInsn(Opcodes.IFNULL, absent);
        mv.visitInsn(Opcodes.ICONST_1);
        mv.visitInsn(Opcodes.IRETURN);
        mv.visitLabel(absent);
        mv.visitInsn(Opcodes.ICONST_0);
        mv.visitInsn(Opcodes.IRETURN);
        mv.visitMaxs(0, 0);
        mv.visitEnd();
    }

    // --- TeamSettings fixtures ---------------------------------------------

    /** A TeamSettings class that declares exactly the requested boolean fields. */
    private static byte[] teamSettings(boolean soloTeam, boolean allowSoloTeamWallet) {
        ClassWriter cw = new ClassWriter(0);
        cw.visit(
            Opcodes.V1_8,
            Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER,
            TEAM_SETTINGS_INTERNAL,
            null,
            "java/lang/Object",
            null);
        if (soloTeam) {
            cw.visitField(Opcodes.ACC_PUBLIC | Opcodes.ACC_FINAL, BogoSorterTeamWalletPatch.OLD_FIELD, "Z", null, null)
                .visitEnd();
        }
        if (allowSoloTeamWallet) {
            cw.visitField(Opcodes.ACC_PUBLIC | Opcodes.ACC_FINAL, BogoSorterTeamWalletPatch.NEW_FIELD, "Z", null, null)
                .visitEnd();
        }
        cw.visitEnd();
        return cw.toByteArray();
    }

    // --- tests -------------------------------------------------------------

    @Test
    void renamesTheOneOldReadAndKeepsEverythingElse() {
        byte[] original = stockTarget();
        byte[] untouched = original.clone();
        ResourceLoader loader = new ResourceLoader(teamSettings(false, true));

        BogoSorterTeamWalletPatch.Result result = BogoSorterTeamWalletPatch.apply(original, loader);

        assertEquals(BogoSorterTeamWalletPatch.State.PATCHED, result.state());
        assertNotSame(original, result.bytes());
        assertArrayEquals(untouched, original, "the input bytes must never be modified in place");

        // The loader was asked for the exact TeamSettings resource and never
        // loaded or initialized a class.
        assertEquals(BogoSorterTeamWalletPatch.RESOURCE, loader.requested);
        assertEquals(1, loader.requests);
        assertEquals(0, loader.loadClassCalls);

        MethodNode patched = method(
            result.bytes(),
            BogoSorterTeamWalletPatch.METHOD_NAME,
            BogoSorterTeamWalletPatch.METHOD_DESC);
        List<FieldInsnNode> fields = teamSettingsReads(patched);
        assertEquals(1, fields.size());
        FieldInsnNode read = fields.get(0);
        assertEquals(BogoSorterTeamWalletPatch.NEW_FIELD, read.name);
        assertEquals(BogoSorterTeamWalletPatch.FIELD_OWNER, read.owner);
        assertEquals("Z", read.desc);

        // Only the name differs: the rest of the method, its labels and its
        // stack-map frames are textually identical.
        assertEquals(
            methodText(method(untouched, BogoSorterTeamWalletPatch.METHOD_NAME, BogoSorterTeamWalletPatch.METHOD_DESC))
                .replace(BogoSorterTeamWalletPatch.OLD_FIELD, BogoSorterTeamWalletPatch.NEW_FIELD),
            methodText(patched));
        assertTrue(frameCount(patched) > 0, "the branch-bearing fixture must carry a stack-map frame");
        assertEquals(
            frameCount(method(untouched, BogoSorterTeamWalletPatch.METHOD_NAME, BogoSorterTeamWalletPatch.METHOD_DESC)),
            frameCount(patched));

        // Every other method is byte-for-byte the same code.
        assertEquals(
            methodText(method(untouched, "other", "(Ljava/lang/String;)Z")),
            methodText(method(result.bytes(), "other", "(Ljava/lang/String;)Z")));
    }

    @Test
    void anAlreadyFixedMethodReturnsTheSameArrayAndAsksForNothing() {
        byte[] original = vendingCompat(
            BogoSorterTeamWalletPatch.METHOD_NAME,
            BogoSorterTeamWalletPatch.METHOD_DESC,
            BogoSorterTeamWalletPatch.NEW_FIELD,
            1);
        ResourceLoader loader = new ResourceLoader(teamSettings(false, true));

        BogoSorterTeamWalletPatch.Result result = BogoSorterTeamWalletPatch.apply(original, loader);

        assertEquals(BogoSorterTeamWalletPatch.State.ALREADY_FIXED, result.state());
        assertSame(original, result.bytes());
        assertEquals(0, loader.requests, "a fixed upstream must not even be read");
    }

    @Test
    void notNeededWhenTeamSettingsStillDeclaresTheOldField() {
        byte[] original = stockTarget();
        BogoSorterTeamWalletPatch.Result result = BogoSorterTeamWalletPatch
            .apply(original, new ResourceLoader(teamSettings(true, false)));

        assertEquals(BogoSorterTeamWalletPatch.State.NOT_NEEDED, result.state());
        assertSame(original, result.bytes());
    }

    @Test
    void notNeededWhenTeamSettingsDeclaresBothFields() {
        byte[] original = stockTarget();
        BogoSorterTeamWalletPatch.Result result = BogoSorterTeamWalletPatch
            .apply(original, new ResourceLoader(teamSettings(true, true)));

        assertEquals(BogoSorterTeamWalletPatch.State.NOT_NEEDED, result.state());
        assertSame(original, result.bytes());
    }

    @Test
    void notNeededWhenTheNewFieldIsAbsent() {
        byte[] original = stockTarget();
        BogoSorterTeamWalletPatch.Result result = BogoSorterTeamWalletPatch
            .apply(original, new ResourceLoader(teamSettings(false, false)));

        assertEquals(BogoSorterTeamWalletPatch.State.NOT_NEEDED, result.state());
        assertSame(original, result.bytes());
    }

    @Test
    void notNeededWhenTheResourceIsAbsent() {
        byte[] original = stockTarget();
        BogoSorterTeamWalletPatch.Result result = BogoSorterTeamWalletPatch.apply(original, new ResourceLoader(null));

        assertEquals(BogoSorterTeamWalletPatch.State.NOT_NEEDED, result.state());
        assertSame(original, result.bytes());
    }

    @Test
    void notNeededWhenThereIsNoLoader() {
        byte[] original = stockTarget();
        BogoSorterTeamWalletPatch.Result result = BogoSorterTeamWalletPatch.apply(original, null);

        assertEquals(BogoSorterTeamWalletPatch.State.NOT_NEEDED, result.state());
        assertSame(original, result.bytes());
    }

    @Test
    void unexpectedShapeForTwoOldReads() {
        byte[] original = vendingCompat(
            BogoSorterTeamWalletPatch.METHOD_NAME,
            BogoSorterTeamWalletPatch.METHOD_DESC,
            BogoSorterTeamWalletPatch.OLD_FIELD,
            2);

        BogoSorterTeamWalletPatch.Result result = BogoSorterTeamWalletPatch
            .apply(original, new ResourceLoader(teamSettings(false, true)));

        assertEquals(BogoSorterTeamWalletPatch.State.UNEXPECTED_SHAPE, result.state());
        assertSame(original, result.bytes());
    }

    @Test
    void unexpectedShapeForNoReads() {
        byte[] original = vendingCompat(
            BogoSorterTeamWalletPatch.METHOD_NAME,
            BogoSorterTeamWalletPatch.METHOD_DESC,
            BogoSorterTeamWalletPatch.OLD_FIELD,
            0);

        BogoSorterTeamWalletPatch.Result result = BogoSorterTeamWalletPatch
            .apply(original, new ResourceLoader(teamSettings(false, true)));

        assertEquals(BogoSorterTeamWalletPatch.State.UNEXPECTED_SHAPE, result.state());
        assertSame(original, result.bytes());
    }

    @Test
    void unexpectedShapeWhenTheMethodIsMissing() {
        byte[] original = missingMethod();
        BogoSorterTeamWalletPatch.Result result = BogoSorterTeamWalletPatch
            .apply(original, new ResourceLoader(teamSettings(false, true)));

        assertEquals(BogoSorterTeamWalletPatch.State.UNEXPECTED_SHAPE, result.state());
        assertSame(original, result.bytes());
    }

    @Test
    void renamesTheOneOldReadWhenTheMethodNameIsGone() {
        byte[] original = wrongMethodName();
        BogoSorterTeamWalletPatch.Result result = BogoSorterTeamWalletPatch
            .apply(original, new ResourceLoader(teamSettings(false, true)));

        assertEquals(BogoSorterTeamWalletPatch.State.PATCHED, result.state(), result.detail());
        assertNotSame(original, result.bytes());
        MethodNode patched = method(result.bytes(), "somethingElse", BogoSorterTeamWalletPatch.METHOD_DESC);
        List<FieldInsnNode> fields = teamSettingsReads(patched);
        assertEquals(1, fields.size());
        assertEquals(BogoSorterTeamWalletPatch.NEW_FIELD, fields.get(0).name);
    }

    @Test
    void unexpectedShapeWhenTwoMethodsShareTheDescriptorAndTheNameIsGone() {
        byte[] original = withSecondSameDescriptor(
            renameTargetMethod(stockTarget(), "somethingElse"),
            "secondCanUseTeamWallet");
        BogoSorterTeamWalletPatch.Result result = BogoSorterTeamWalletPatch
            .apply(original, new ResourceLoader(teamSettings(false, true)));

        assertEquals(BogoSorterTeamWalletPatch.State.UNEXPECTED_SHAPE, result.state(), result.detail());
        assertSame(original, result.bytes());
    }

    @Test
    void unexpectedShapeWhenTheDescriptorIsWrong() {
        byte[] original = wrongDescriptor();
        BogoSorterTeamWalletPatch.Result result = BogoSorterTeamWalletPatch
            .apply(original, new ResourceLoader(teamSettings(false, true)));

        assertEquals(BogoSorterTeamWalletPatch.State.UNEXPECTED_SHAPE, result.state());
        assertSame(original, result.bytes());
    }

    @Test
    void unexpectedShapeWhenTeamSettingsBytesAreMalformed() {
        byte[] original = stockTarget();
        byte[] garbage = { (byte) 0xCA, (byte) 0xFE, (byte) 0xBA, (byte) 0xBE, 0, 0, 0, 8, 0, 2 };

        BogoSorterTeamWalletPatch.Result result = BogoSorterTeamWalletPatch
            .apply(original, new ResourceLoader(garbage));

        assertEquals(BogoSorterTeamWalletPatch.State.UNEXPECTED_SHAPE, result.state());
        assertSame(original, result.bytes());
    }

    @Test
    void unexpectedShapeWhenTheLoaderCannotOpenTheResource() {
        byte[] original = stockTarget();

        BogoSorterTeamWalletPatch.Result result = BogoSorterTeamWalletPatch.apply(original, new ExplodingLoader());

        assertEquals(BogoSorterTeamWalletPatch.State.UNEXPECTED_SHAPE, result.state());
        assertSame(original, result.bytes());
    }

    @Test
    void unexpectedShapeWhenTheResourceFailsWhileReading() {
        byte[] original = stockTarget();

        BogoSorterTeamWalletPatch.Result result = BogoSorterTeamWalletPatch.apply(original, new BrokenStreamLoader());

        assertEquals(BogoSorterTeamWalletPatch.State.UNEXPECTED_SHAPE, result.state());
        assertSame(original, result.bytes());
    }

    @Test
    void malformedTargetBytesAreUnexpectedShape() {
        byte[] garbage = { (byte) 0xCA, (byte) 0xFE, (byte) 0xBA, (byte) 0xBE, 0, 0, 0, 8, 0, 2 };
        BogoSorterTeamWalletPatch.Result result = BogoSorterTeamWalletPatch
            .apply(garbage, new ResourceLoader(teamSettings(false, true)));

        assertEquals(BogoSorterTeamWalletPatch.State.UNEXPECTED_SHAPE, result.state());
        assertSame(garbage, result.bytes());
    }

    @Test
    void aSecondPassIsAlreadyFixedAndReturnsTheSameArray() {
        ResourceLoader loader = new ResourceLoader(teamSettings(false, true));
        byte[] once = BogoSorterTeamWalletPatch.apply(stockTarget(), loader)
            .bytes();

        BogoSorterTeamWalletPatch.Result twice = BogoSorterTeamWalletPatch.apply(once, loader);

        assertEquals(BogoSorterTeamWalletPatch.State.ALREADY_FIXED, twice.state());
        assertSame(once, twice.bytes());
    }

    @Test
    void aNullClassIsUnexpectedShape() {
        BogoSorterTeamWalletPatch.Result result = BogoSorterTeamWalletPatch.apply(null, null);
        assertEquals(BogoSorterTeamWalletPatch.State.UNEXPECTED_SHAPE, result.state());
        assertFalse(result.bytes() == null);
    }

    @Test
    void theTargetConstantsArePinned() {
        assertEquals("com.cleanroommc.bogosorter.compat.VendingMachineCompat", BogoSorterTeamWalletPatch.TARGET_CLASS);
        assertEquals("canUseTeamWallet", BogoSorterTeamWalletPatch.METHOD_NAME);
        assertEquals("(Lnet/minecraft/entity/player/EntityPlayerMP;)Z", BogoSorterTeamWalletPatch.METHOD_DESC);
        assertEquals("com/cubefury/vendingmachine/VMConfig$TeamSettings", BogoSorterTeamWalletPatch.FIELD_OWNER);
        assertEquals("soloTeam", BogoSorterTeamWalletPatch.OLD_FIELD);
        assertEquals("allowSoloTeamWallet", BogoSorterTeamWalletPatch.NEW_FIELD);
        assertEquals("com/cubefury/vendingmachine/VMConfig$TeamSettings.class", BogoSorterTeamWalletPatch.RESOURCE);
    }

    // --- helpers -----------------------------------------------------------

    /** A loader that serves one in-memory resource and refuses to load any class. */
    private static final class ResourceLoader extends ClassLoader {

        private final byte[] resource;
        private String requested;
        private int requests;
        private int loadClassCalls;

        ResourceLoader(byte[] resource) {
            super(null);
            this.resource = resource;
        }

        @Override
        public InputStream getResourceAsStream(String name) {
            requested = name;
            requests++;
            return resource == null ? null : new ByteArrayInputStream(resource);
        }

        @Override
        protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
            loadClassCalls++;
            throw new AssertionError("loadClass must never be called: " + name);
        }
    }

    /** A loader whose {@code getResourceAsStream} throws, as a broken loader can. */
    private static final class ExplodingLoader extends ClassLoader {

        ExplodingLoader() {
            super(null);
        }

        @Override
        public InputStream getResourceAsStream(String name) {
            throw new IllegalStateException("boom: " + name);
        }
    }

    /** A loader that opens the resource but fails while it is read. */
    private static final class BrokenStreamLoader extends ClassLoader {

        BrokenStreamLoader() {
            super(null);
        }

        @Override
        public InputStream getResourceAsStream(String name) {
            return new InputStream() {

                @Override
                public int read() throws IOException {
                    throw new IOException("boom");
                }
            };
        }
    }

    private static ClassNode read(byte[] bytes) {
        ClassNode node = new ClassNode();
        new ClassReader(bytes).accept(node, 0);
        return node;
    }

    private static MethodNode method(byte[] bytes, String name, String desc) {
        for (MethodNode method : read(bytes).methods) {
            if (name.equals(method.name) && desc.equals(method.desc)) {
                return method;
            }
        }
        throw new AssertionError("missing method " + name + desc);
    }

    private static byte[] renameTargetMethod(byte[] bytes, String newName) {
        ClassNode node = read(bytes);
        for (MethodNode method : node.methods) {
            if (BogoSorterTeamWalletPatch.METHOD_NAME.equals(method.name)
                && BogoSorterTeamWalletPatch.METHOD_DESC.equals(method.desc)) {
                method.name = newName;
            }
        }
        ClassWriter writer = new ClassWriter(0);
        node.accept(writer);
        return writer.toByteArray();
    }

    private static byte[] withSecondSameDescriptor(byte[] bytes, String name) {
        ClassNode node = read(bytes);
        MethodNode second = new MethodNode(
            Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC,
            name,
            BogoSorterTeamWalletPatch.METHOD_DESC,
            null,
            null);
        second.instructions.add(new InsnNode(Opcodes.ICONST_0));
        second.instructions.add(new InsnNode(Opcodes.IRETURN));
        second.maxStack = 1;
        second.maxLocals = 1;
        node.methods.add(second);
        ClassWriter writer = new ClassWriter(0);
        node.accept(writer);
        return writer.toByteArray();
    }

    private static List<FieldInsnNode> teamSettingsReads(MethodNode method) {
        List<FieldInsnNode> reads = new ArrayList<FieldInsnNode>();
        for (AbstractInsnNode insn : method.instructions.toArray()) {
            if (insn instanceof FieldInsnNode && insn.getOpcode() == Opcodes.GETFIELD) {
                FieldInsnNode field = (FieldInsnNode) insn;
                if (BogoSorterTeamWalletPatch.FIELD_OWNER.equals(field.owner) && "Z".equals(field.desc)) {
                    reads.add(field);
                }
            }
        }
        return reads;
    }

    private static int frameCount(MethodNode method) {
        int frames = 0;
        for (AbstractInsnNode insn : method.instructions.toArray()) {
            if (insn instanceof FrameNode) {
                frames++;
            }
        }
        return frames;
    }

    private static String methodText(MethodNode method) {
        Textifier textifier = new Textifier();
        method.accept(new TraceMethodVisitor(textifier));
        StringBuilder text = new StringBuilder();
        for (Object line : textifier.getText()) {
            text.append(line);
        }
        return text.toString();
    }
}
