package com.jointspaceforce.patchee.features;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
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
import org.objectweb.asm.tree.MethodNode;

import com.jointspaceforce.patchee.asm.BogoSorterTeamWalletTransformer;
import com.jointspaceforce.patchee.core.Feature;

/**
 * The class-load wrapper around the BogoSorter team-wallet patch.
 *
 * <p>
 * The transformer runs for every class in the loader, so it must pass
 * everything else through untouched, honour the master switch before doing any
 * work, and return the original array for every soft outcome. A loader that
 * cannot even open the TeamSettings resource, and target bytes that do not
 * parse, must not make it throw.
 */
class BogoSorterTeamWalletTransformerTest {

    private static final String TARGET = BogoSorterTeamWalletPatch.TARGET_CLASS;

    private static final String TARGET_INTERNAL = TARGET.replace('.', '/');

    private static final String TEAM_SETTINGS_INTERNAL = BogoSorterTeamWalletPatch.FIELD_OWNER;

    private static final String TEAM_SETTINGS_DESC = "L" + TEAM_SETTINGS_INTERNAL + ";";

    @Test
    void aNonTargetClassIsReturnedUnchanged() {
        ResourceLoader loader = new ResourceLoader(teamSettings(false, true));
        byte[] original = stockTarget();

        byte[] out = new BogoSorterTeamWalletTransformer(enabled(), loader)
            .transform("com.example.Other", "com.example.Other", original);

        assertSame(original, out);
        assertEquals(0, loader.requests);
    }

    @Test
    void theMasterSwitchOffReturnsTheOriginalArray() {
        ResourceLoader loader = new ResourceLoader(teamSettings(false, true));
        byte[] original = stockTarget();

        byte[] out = new BogoSorterTeamWalletTransformer(settings("B:enabled=false"), loader)
            .transform(TARGET, TARGET, original);

        assertSame(original, out);
        assertEquals(0, loader.requests);
    }

    @Test
    void patchesTheStockShape() {
        ResourceLoader loader = new ResourceLoader(teamSettings(false, true));
        byte[] original = stockTarget();

        byte[] out = new BogoSorterTeamWalletTransformer(enabled(), loader).transform(TARGET, TARGET, original);

        assertNotSame(original, out);
        assertEquals(BogoSorterTeamWalletPatch.RESOURCE, loader.requested);

        List<FieldInsnNode> reads = teamSettingsReads(
            method(out, BogoSorterTeamWalletPatch.METHOD_NAME, BogoSorterTeamWalletPatch.METHOD_DESC));
        assertEquals(1, reads.size());
        assertEquals(BogoSorterTeamWalletPatch.NEW_FIELD, reads.get(0).name);
    }

    @Test
    void anAlreadyFixedClassReturnsTheSameArray() {
        byte[] original = vendingCompat(
            BogoSorterTeamWalletPatch.METHOD_NAME,
            BogoSorterTeamWalletPatch.METHOD_DESC,
            BogoSorterTeamWalletPatch.NEW_FIELD,
            1);
        ResourceLoader loader = new ResourceLoader(teamSettings(false, true));

        byte[] out = new BogoSorterTeamWalletTransformer(enabled(), loader).transform(TARGET, TARGET, original);

        assertSame(original, out);
        assertEquals(0, loader.requests);
    }

    @Test
    void aNotNeededShapeReturnsTheSameArray() {
        byte[] original = stockTarget();
        ResourceLoader loader = new ResourceLoader(teamSettings(true, false));

        byte[] out = new BogoSorterTeamWalletTransformer(enabled(), loader).transform(TARGET, TARGET, original);

        assertSame(original, out);
    }

    @Test
    void anUnexpectedShapeReturnsTheSameArray() {
        byte[] original = vendingCompat(
            BogoSorterTeamWalletPatch.METHOD_NAME,
            BogoSorterTeamWalletPatch.METHOD_DESC,
            BogoSorterTeamWalletPatch.OLD_FIELD,
            2);
        ResourceLoader loader = new ResourceLoader(teamSettings(false, true));

        byte[] out = new BogoSorterTeamWalletTransformer(enabled(), loader).transform(TARGET, TARGET, original);

        assertSame(original, out);
    }

    @Test
    void aLoaderThatThrowsReturnsTheOriginalAndNeverThrows() {
        byte[] original = stockTarget();
        ResourceLoader loader = new ResourceLoader(teamSettings(false, true));
        loader.throwOnRequest = true;

        byte[] out = new BogoSorterTeamWalletTransformer(enabled(), loader).transform(TARGET, TARGET, original);

        assertSame(original, out);
        assertEquals(1, loader.requests);
    }

    @Test
    void malformedTargetBytesReturnTheOriginal() {
        byte[] garbage = { (byte) 0xCA, (byte) 0xFE, (byte) 0xBA, (byte) 0xBE, 0, 0, 0, 8, 0, 2 };
        ResourceLoader loader = new ResourceLoader(teamSettings(false, true));

        byte[] out = new BogoSorterTeamWalletTransformer(enabled(), loader).transform(TARGET, TARGET, garbage);

        assertSame(garbage, out);
    }

    @Test
    void aNullClassStaysNull() {
        byte[] out = new BogoSorterTeamWalletTransformer(enabled(), new ResourceLoader(null))
            .transform(TARGET, TARGET, null);
        assertSame(null, out);
    }

    @Test
    void theNameGateAcceptsEitherNameArgument() {
        byte[] byName = stockTarget();
        byte[] byTransformedName = stockTarget();

        byte[] outByTransformed = new BogoSorterTeamWalletTransformer(
            enabled(),
            new ResourceLoader(teamSettings(false, true))).transform(null, TARGET, byTransformedName);
        byte[] outByName = new BogoSorterTeamWalletTransformer(enabled(), new ResourceLoader(teamSettings(false, true)))
            .transform(TARGET, null, byName);

        assertNotSame(byTransformedName, outByTransformed);
        assertNotSame(byName, outByName);
    }

    @Test
    void theHotfixIsNotRegisteredAsAFeature() {
        List<String> ids = new ArrayList<String>();
        for (Feature feature : PatcheeFeatures.standard()
            .features()) {
            ids.add(
                feature.id()
                    .toLowerCase());
        }
        for (String id : ids) {
            assertFalse(id.contains("bogosorter"), "the hotfix must not become a Feature: " + id);
            assertFalse(id.contains("bogo"), "the hotfix must not become a Feature: " + id);
        }
        assertTrue(ids.size() > 0);
    }

    // --- fixtures ----------------------------------------------------------

    private static BogoSorterTeamWalletSettings enabled() {
        return settings("B:enabled=true");
    }

    private static BogoSorterTeamWalletSettings settings(String text) {
        return BogoSorterTeamWalletSettings.parse(text);
    }

    private static byte[] stockTarget() {
        return vendingCompat(
            BogoSorterTeamWalletPatch.METHOD_NAME,
            BogoSorterTeamWalletPatch.METHOD_DESC,
            BogoSorterTeamWalletPatch.OLD_FIELD,
            1);
    }

    private static byte[] vendingCompat(String methodName, String methodDesc, String fieldName, int reads) {
        ClassWriter cw = new ClassWriter(ClassWriter.COMPUTE_FRAMES);
        cw.visit(Opcodes.V1_8, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, TARGET_INTERNAL, null, "java/lang/Object", null);
        MethodVisitor init = cw.visitMethod(Opcodes.ACC_PUBLIC, "<init>", "()V", null, null);
        init.visitCode();
        init.visitVarInsn(Opcodes.ALOAD, 0);
        init.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false);
        init.visitInsn(Opcodes.RETURN);
        init.visitMaxs(0, 0);
        init.visitEnd();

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
        cw.visitEnd();
        return cw.toByteArray();
    }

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

    /** A loader that serves one in-memory resource and refuses to load any class. */
    private static final class ResourceLoader extends ClassLoader {

        private final byte[] resource;
        private String requested;
        private int requests;
        private boolean throwOnRequest;

        ResourceLoader(byte[] resource) {
            super(null);
            this.resource = resource;
        }

        @Override
        public InputStream getResourceAsStream(String name) {
            requested = name;
            requests++;
            if (throwOnRequest) {
                throw new IllegalStateException("the resource stream is broken");
            }
            return resource == null ? null : new ByteArrayInputStream(resource);
        }

        @Override
        protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
            throw new AssertionError("loadClass must never be called: " + name);
        }
    }

    private static MethodNode method(byte[] bytes, String name, String desc) {
        ClassNode node = new ClassNode();
        new ClassReader(bytes).accept(node, 0);
        for (MethodNode method : node.methods) {
            if (name.equals(method.name) && desc.equals(method.desc)) {
                return method;
            }
        }
        throw new AssertionError("missing method " + name + desc);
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
}
