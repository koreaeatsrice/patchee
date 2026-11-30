package com.jointspaceforce.patchee.features;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import net.minecraft.inventory.Container;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.Attribute;
import org.objectweb.asm.ByteVector;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Label;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FrameNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;
import org.objectweb.asm.util.Textifier;
import org.objectweb.asm.util.TraceMethodVisitor;

import com.jointspaceforce.patchee.asm.FishTrapShiftClickTransformer;

/**
 * The GT++ fish-trap class-load patch, run against the compiled test fixture
 * {@code gtPlusPlus.core.container.ContainerFishTrap} (test source set only; the
 * real GT++ class is {@code compileOnly}).
 *
 * <p>
 * The fixture carries the broken shift-click GT++ ships — copy, mark changed,
 * return {@code null} when nothing changed — so the bytes have the same shape as
 * the real class. These tests pin that the transformer:
 *
 * <ul>
 * <li>rewrites the body to the five-instruction hook call, under both the MCP
 * name {@code transferStackInSlot} and the SRG name {@code func_82846_b};</li>
 * <li>drops the method's stack-map frames (the new body is straight-line);</li>
 * <li>leaves other classes and other methods alone, byte for byte;</li>
 * <li>does nothing when the switch is off;</li>
 * <li>refuses a target without the method, and says so;</li>
 * <li>is idempotent on a second pass; and</li>
 * <li>emits bytes the JVM accepts (the patched fixture is defined and
 * instantiated).</li>
 * </ul>
 */
class FishTrapShiftClickTransformerTest {

    private static final String TARGET = FishTrapShiftClick.TARGET_CLASS;

    private static final String FIXTURE = "gtPlusPlus/core/container/ContainerFishTrap.class";

    private static final String OTHER_CLASS = "com/jointspaceforce/patchee/features/GtppFishTrapFeature.class";

    /** A name javac never writes, used to prove unknown attributes do not survive. */
    private static final String ATTRIBUTE_NAME = "PatcheeTestMethodAttribute";

    @BeforeEach
    void resetHook() {
        FishTrapShiftClick.resetForTest();
    }

    @Test
    void patchesTheMcpNamedMethod() {
        byte[] original = fixtureBytes();

        // The class-loader resource is the untouched fixture, so the hook is
        // only provable from the bytes the transformer hands back.
        assertFalse(FishTrapShiftClick.declaresHook(gtPlusPlus.core.container.ContainerFishTrap.class));

        // The fixture must really carry every shape the patch clears, or the
        // cleared-body assertions below would prove nothing.
        assertFixtureCarriesClearedShapes(
            method(
                read(original, ClassReader.EXPAND_FRAMES),
                FishTrapShiftClick.METHOD_NAME_MCP,
                FishTrapShiftClick.TRANSFER_DESC));

        byte[] patched = withSettings(
            "B:enabled=true\nB:enableGtppFishTrap=true\n",
            () -> new FishTrapShiftClickTransformer().transform(TARGET, TARGET, original));

        assertTrue(FishTrapShiftClick.declaresHook(gtPlusPlus.core.container.ContainerFishTrap.class));

        assertNotSame(original, patched);

        ClassNode node = read(patched, ClassReader.EXPAND_FRAMES);
        MethodNode transfer = method(node, FishTrapShiftClick.METHOD_NAME_MCP, FishTrapShiftClick.TRANSFER_DESC);
        assertBodyCleared(transfer);

        List<AbstractInsnNode> real = realInstructions(transfer);
        assertEquals(
            Opcodes.ALOAD,
            real.get(0)
                .getOpcode());
        assertEquals(0, ((VarInsnNode) real.get(0)).var);
        assertEquals(
            Opcodes.ALOAD,
            real.get(1)
                .getOpcode());
        assertEquals(1, ((VarInsnNode) real.get(1)).var);
        assertEquals(
            Opcodes.ILOAD,
            real.get(2)
                .getOpcode());
        assertEquals(2, ((VarInsnNode) real.get(2)).var);
        assertEquals(
            Opcodes.INVOKESTATIC,
            real.get(3)
                .getOpcode());
        assertEquals(
            Opcodes.ARETURN,
            real.get(4)
                .getOpcode());

        MethodInsnNode call = (MethodInsnNode) real.get(3);
        assertEquals(FishTrapShiftClick.HOOK_OWNER, call.owner);
        assertEquals(FishTrapShiftClick.HOOK_NAME, call.name);
        assertEquals(FishTrapShiftClick.HOOK_DESC, call.desc);

        assertTrue(FishTrapShiftClick.applied());
        assertFalse(FishTrapShiftClick.refused());
    }

    @Test
    void patchesTheSrgNamedMethod() {
        byte[] renamed = withTransferNamed(fixtureBytes(), FishTrapShiftClick.METHOD_NAME_SRG);

        // Same pre-condition as the MCP test: the renamed bytes still carry
        // every shape the patch must clear.
        assertFixtureCarriesClearedShapes(
            method(
                read(renamed, ClassReader.EXPAND_FRAMES),
                FishTrapShiftClick.METHOD_NAME_SRG,
                FishTrapShiftClick.TRANSFER_DESC));

        byte[] patched = withSettings(
            "B:enabled=true\nB:enableGtppFishTrap=true\n",
            () -> new FishTrapShiftClickTransformer().transform(TARGET, TARGET, renamed));

        assertNotSame(renamed, patched);

        MethodNode transfer = method(
            read(patched, ClassReader.EXPAND_FRAMES),
            FishTrapShiftClick.METHOD_NAME_SRG,
            FishTrapShiftClick.TRANSFER_DESC);
        assertBodyCleared(transfer);

        List<AbstractInsnNode> real = realInstructions(transfer);
        assertEquals(
            Opcodes.ALOAD,
            real.get(0)
                .getOpcode());
        assertEquals(
            Opcodes.ALOAD,
            real.get(1)
                .getOpcode());
        assertEquals(
            Opcodes.ILOAD,
            real.get(2)
                .getOpcode());
        assertEquals(
            Opcodes.INVOKESTATIC,
            real.get(3)
                .getOpcode());
        assertEquals(
            Opcodes.ARETURN,
            real.get(4)
                .getOpcode());

        MethodInsnNode call = (MethodInsnNode) real.get(3);
        assertEquals(FishTrapShiftClick.HOOK_OWNER, call.owner);
        assertEquals(FishTrapShiftClick.HOOK_NAME, call.name);
        assertEquals(FishTrapShiftClick.HOOK_DESC, call.desc);
        assertTrue(FishTrapShiftClick.applied());
        assertFalse(FishTrapShiftClick.refused());
    }

    @Test
    void leavesANonTargetClassByteIdentical() {
        byte[] other = resource(OTHER_CLASS);
        String name = "com.jointspaceforce.patchee.features.GtppFishTrapFeature";

        byte[] out = withSettings(
            "B:enabled=true\nB:enableGtppFishTrap=true\n",
            () -> new FishTrapShiftClickTransformer().transform(name, name, other));

        assertSame(other, out);
    }

    @Test
    void doesNothingWhenTheSwitchIsOff() {
        byte[] original = fixtureBytes();

        byte[] out = withSettings(
            "B:enabled=true\nB:enableGtppFishTrap=false\n",
            () -> new FishTrapShiftClickTransformer().transform(TARGET, TARGET, original));

        assertSame(original, out);
        assertFalse(FishTrapShiftClick.applied());
    }

    @Test
    void refusesATargetWithoutTheMethodUntouched() {
        byte[] empty = emptyClass(TARGET);

        byte[] out = withSettings(
            "B:enabled=true\nB:enableGtppFishTrap=true\n",
            () -> new FishTrapShiftClickTransformer().transform(TARGET, TARGET, empty));

        assertSame(empty, out);
        assertTrue(FishTrapShiftClick.refused());
        assertFalse(FishTrapShiftClick.applied());
    }

    @Test
    void everyOtherMethodIsUnchanged() {
        byte[] original = fixtureBytes();
        ClassNode before = read(original, 0);

        byte[] patched = withSettings(
            "B:enabled=true\nB:enableGtppFishTrap=true\n",
            () -> new FishTrapShiftClickTransformer().transform(TARGET, TARGET, original));
        ClassNode after = read(patched, 0);

        int compared = 0;
        for (MethodNode method : before.methods) {
            if (FishTrapShiftClick.TRANSFER_DESC.equals(method.desc)
                && (FishTrapShiftClick.METHOD_NAME_MCP.equals(method.name)
                    || FishTrapShiftClick.METHOD_NAME_SRG.equals(method.name))) {
                continue;
            }
            MethodNode twin = method(after, method.name, method.desc);
            assertEquals(
                methodText(method),
                methodText(twin),
                "method changed by the patch: " + method.name + method.desc);
            compared++;
        }
        assertTrue(compared > 0, "the fixture must carry other methods to compare");
    }

    @Test
    void secondPassIsAlreadyPatched() {
        byte[] original = fixtureBytes();

        byte[] patched = withSettings(
            "B:enabled=true\nB:enableGtppFishTrap=true\n",
            () -> new FishTrapShiftClickTransformer().transform(TARGET, TARGET, original));
        assertNotSame(original, patched);

        // New click, same switches: the hook's counters start clean but the
        // settings stay pinned, so the second pass sees a patched class only.
        FishTrapShiftClick.resetForTest();

        byte[] out = new FishTrapShiftClickTransformer().transform(TARGET, TARGET, patched);

        assertSame(patched, out);
        assertTrue(FishTrapShiftClick.applied());
    }

    @Test
    void unknownMethodAttributesDoNotSurviveTheRewrite() {
        // ClassReader drops unknown method attributes without prototypes, so this
        // pins the end-to-end guarantee rather than one line: whatever the loader
        // hands the transformer, the patched class carries no unknown method
        // attribute at all.
        byte[] plain = fixtureBytes();

        // Attach an attribute javac never writes, so the fixture bytes provably
        // carry it before the transformer runs.
        ClassNode node = read(plain, 0);
        MethodNode transfer = method(node, FishTrapShiftClick.METHOD_NAME_MCP, FishTrapShiftClick.TRANSFER_DESC);
        if (transfer.attrs == null) {
            transfer.attrs = new ArrayList<Attribute>();
        }
        transfer.attrs.add(new RawAttribute());
        ClassWriter writer = new ClassWriter(0);
        node.accept(writer);
        byte[] carrying = writer.toByteArray();
        assertTrue(
            contains(carrying, ATTRIBUTE_NAME.getBytes(StandardCharsets.UTF_8)),
            "the fixture bytes must really carry the unknown method attribute");

        byte[] patched = withSettings(
            "B:enabled=true\nB:enableGtppFishTrap=true\n",
            () -> new FishTrapShiftClickTransformer().transform(TARGET, TARGET, carrying));
        assertNotSame(carrying, patched);

        MethodNode patchedTransfer = method(
            read(patched, ClassReader.EXPAND_FRAMES),
            FishTrapShiftClick.METHOD_NAME_MCP,
            FishTrapShiftClick.TRANSFER_DESC);
        assertTrue(empty(patchedTransfer.attrs), "the patched method must carry no attributes");
        assertFalse(
            contains(patched, ATTRIBUTE_NAME.getBytes(StandardCharsets.UTF_8)),
            "the patched bytes must not carry the unknown method attribute");
    }

    @Test
    void patchedFixtureHasValidFrames() throws Exception {
        byte[] original = fixtureBytes();
        byte[] patched = withSettings(
            "B:enabled=true\nB:enableGtppFishTrap=true\n",
            () -> new FishTrapShiftClickTransformer().transform(TARGET, TARGET, original));

        Class<?> defined = new ByteLoader().define(patched);
        Object instance = defined.getDeclaredConstructor()
            .newInstance();

        assertTrue(instance instanceof Container);
    }

    // --- helpers -----------------------------------------------------------

    /** Runs {@code body} with fixed switches, always clearing them afterwards. */
    private static <T> T withSettings(String configText, java.util.function.Supplier<T> body) {
        GtppFishTrapSettings.injectForTest(GtppFishTrapSettings.parse(configText));
        try {
            return body.get();
        } finally {
            GtppFishTrapSettings.clearInjectedForTest();
        }
    }

    /** Reads {@code path} from the test classpath; fails loudly when absent. */
    private static byte[] resource(String path) {
        InputStream in = FishTrapShiftClickTransformerTest.class.getClassLoader()
            .getResourceAsStream(path);
        assertNotNull(in, "missing test classpath resource: " + path);
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            int read;
            while ((read = in.read(buffer)) >= 0) {
                out.write(buffer, 0, read);
            }
            return out.toByteArray();
        } catch (IOException failure) {
            throw new AssertionError("could not read test classpath resource: " + path, failure);
        } finally {
            try {
                in.close();
            } catch (IOException ignored) {
                // nothing to do
            }
        }
    }

    /** The compiled fixture, with the broken shift-click still in place. */
    private static byte[] fixtureBytes() {
        return resource(FIXTURE);
    }

    private static ClassNode read(byte[] bytes, int flags) {
        ClassNode node = new ClassNode();
        new ClassReader(bytes).accept(node, flags);
        return node;
    }

    /** The one method with this name and descriptor; fails when it is absent. */
    private static MethodNode method(ClassNode node, String name, String desc) {
        MethodNode found = null;
        for (MethodNode method : node.methods) {
            if (name.equals(method.name) && desc.equals(method.desc)) {
                found = method;
            }
        }
        assertNotNull(found, "no method " + name + desc);
        return found;
    }

    /** True when the list is absent or holds nothing — the cleared-body shape. */
    private static boolean empty(List<?> list) {
        return list == null || list.isEmpty();
    }

    /**
     * Asserts the fixture's transfer method really carries every shape the
     * transformer clears: a try/catch block, the local variable table, and
     * runtime-visible and runtime-invisible type annotations at both
     * {@code METHOD_RETURN} and {@code LOCAL_VARIABLE}. Without this, the
     * cleared-body assertions would also pass on a method that never carried
     * those shapes.
     */
    private static void assertFixtureCarriesClearedShapes(MethodNode transfer) {
        assertFalse(empty(transfer.tryCatchBlocks), "the fixture's transfer method must carry a try/catch block");
        assertFalse(empty(transfer.localVariables), "the fixture's transfer method must carry a local variable table");
        assertFalse(
            empty(transfer.visibleTypeAnnotations),
            "the fixture's transfer method must carry a runtime-visible type annotation");
        assertFalse(
            empty(transfer.invisibleTypeAnnotations),
            "the fixture's transfer method must carry a runtime-invisible type annotation");
        assertFalse(
            empty(transfer.visibleLocalVariableAnnotations),
            "the fixture's transfer method must carry a visible local-variable annotation");
        assertFalse(
            empty(transfer.invisibleLocalVariableAnnotations),
            "the fixture's transfer method must carry an invisible local-variable annotation");
    }

    /**
     * Asserts the patched method holds nothing but the five hook instructions:
     * no frame, no try/catch, no local variable table, no type annotations
     * (method or local-variable, visible or invisible) and no attributes.
     */
    private static void assertBodyCleared(MethodNode transfer) {
        for (AbstractInsnNode insn : transfer.instructions.toArray()) {
            assertFalse(insn instanceof FrameNode, "the patched body must carry no frame");
        }
        // The whole old body is gone: nothing survives except the five hook
        // instructions — no labels, no line numbers, no stack-map frames, no
        // try/catch, no debug locals, no annotations, no attributes.
        assertEquals(
            5,
            transfer.instructions.size(),
            "the patched method must hold exactly the five hook instructions");
        assertEquals(
            5,
            realInstructions(transfer).size(),
            "the patched method must hold exactly five real instructions");
        assertTrue(empty(transfer.tryCatchBlocks), "the patched method must carry no try/catch block");
        assertTrue(empty(transfer.localVariables), "the patched method must carry no local variable table");
        assertTrue(
            empty(transfer.visibleLocalVariableAnnotations),
            "the patched method must carry no visible local-variable annotations");
        assertTrue(
            empty(transfer.invisibleLocalVariableAnnotations),
            "the patched method must carry no invisible local-variable annotations");
        assertTrue(empty(transfer.visibleTypeAnnotations), "the patched method must carry no visible type annotations");
        assertTrue(
            empty(transfer.invisibleTypeAnnotations),
            "the patched method must carry no invisible type annotations");
        assertTrue(empty(transfer.attrs), "the patched method must carry no attributes");
    }

    /** Real instructions only: labels, line numbers and frames are skipped. */
    private static List<AbstractInsnNode> realInstructions(MethodNode method) {
        List<AbstractInsnNode> real = new ArrayList<AbstractInsnNode>();
        for (AbstractInsnNode insn : method.instructions.toArray()) {
            if (insn.getOpcode() >= 0) {
                real.add(insn);
            }
        }
        return real;
    }

    /**
     * Full structural text of a method: every instruction with its operands,
     * labels, stack-map frames, try/catch blocks, local variables and
     * annotations. {@code MethodNode.toString()} is not usable here — it prints
     * the object's identity, not its content.
     */
    private static String methodText(MethodNode method) {
        Textifier textifier = new Textifier();
        method.accept(new TraceMethodVisitor(textifier));
        StringBuilder text = new StringBuilder();
        for (Object line : textifier.getText()) {
            text.append(line);
        }
        return text.toString();
    }

    /**
     * Rewrites the fixture's shift-click name in the constant pool, the way the
     * SRG jar spells it.
     *
     * <p>
     * Done on the raw bytes, not through {@code ClassNode} + {@code ClassWriter}:
     * the ASM on this test classpath is 5.0.3, which re-emits local-variable type
     * annotations as <em>visible</em> and so would silently turn the fixture's
     * invisible one into a visible one before the transformer ever sees it.
     * Editing only the {@code Utf8} entry leaves every attribute exactly as javac
     * wrote it, so the SRG test proves the same clears as the MCP test.
     */
    private static byte[] withTransferNamed(byte[] original, String name) {
        byte[] from = FishTrapShiftClick.METHOD_NAME_MCP.getBytes(StandardCharsets.UTF_8);
        byte[] to = name.getBytes(StandardCharsets.UTF_8);
        int count = readU2(original, 8);
        int pos = 10;
        for (int i = 1; i < count; i++) {
            int tag = original[pos] & 0xff;
            if (tag == 1) {
                int length = readU2(original, pos + 1);
                if (length == from.length && regionEquals(original, pos + 3, from)) {
                    byte[] out = new byte[original.length - from.length + to.length];
                    System.arraycopy(original, 0, out, 0, pos + 1);
                    out[pos + 1] = (byte) (to.length >>> 8);
                    out[pos + 2] = (byte) to.length;
                    System.arraycopy(to, 0, out, pos + 3, to.length);
                    int tail = pos + 3 + from.length;
                    System.arraycopy(original, tail, out, tail - from.length + to.length, original.length - tail);
                    return out;
                }
                pos += 3 + length;
            } else {
                if (tag == 5 || tag == 6) {
                    i++; // long and double take two constant-pool slots
                }
                pos += CONSTANT_ENTRY_SIZE[tag];
            }
        }
        throw new AssertionError("no Utf8 constant named " + FishTrapShiftClick.METHOD_NAME_MCP);
    }

    /** Size in bytes of a whole constant-pool entry, tag byte included. */
    private static final int[] CONSTANT_ENTRY_SIZE = { 0, // unused
        0, 0, // Utf8 (variable) and unused tag 2
        5, 5, 9, 9, 3, 3, 5, 5, 5, 5, // Integer through NameAndType
        0, 0, // unused tags 13, 14
        4, 3, 5, 5, 3, 3 }; // MethodHandle through Package

    private static int readU2(byte[] bytes, int pos) {
        return ((bytes[pos] & 0xff) << 8) | (bytes[pos + 1] & 0xff);
    }

    private static boolean regionEquals(byte[] bytes, int pos, byte[] expected) {
        for (int i = 0; i < expected.length; i++) {
            if (bytes[pos + i] != expected[i]) {
                return false;
            }
        }
        return true;
    }

    /** A class with the target's name and nothing else. */
    private static byte[] emptyClass(String name) {
        ClassWriter writer = new ClassWriter(0);
        writer.visit(Opcodes.V1_8, Opcodes.ACC_PUBLIC, name.replace('.', '/'), null, "java/lang/Object", null);
        writer.visitEnd();
        return writer.toByteArray();
    }

    /** True when {@code haystack} holds {@code needle} as a byte sequence. */
    private static boolean contains(byte[] haystack, byte[] needle) {
        outer: for (int i = 0; i + needle.length <= haystack.length; i++) {
            for (int j = 0; j < needle.length; j++) {
                if (haystack[i + j] != needle[j]) {
                    continue outer;
                }
            }
            return true;
        }
        return false;
    }

    /**
     * A test-only attribute with a name javac never writes. Attached to the
     * fixture to prove the rewrite drops unknown method attributes end to end.
     */
    private static final class RawAttribute extends Attribute {

        RawAttribute() {
            super(ATTRIBUTE_NAME);
        }

        @Override
        protected Attribute read(ClassReader classReader, int offset, int length, char[] charBuffer,
            int codeAttributeOffset, Label[] labels) {
            return new RawAttribute();
        }

        @Override
        protected ByteVector write(ClassWriter classWriter, byte[] code, int codeLength, int maxStack, int maxLocals) {
            ByteVector one = new ByteVector();
            one.putByte(0);
            return one;
        }
    }

    /** Defines class bytes in a throwaway loader so the JVM verifies them. */
    private static final class ByteLoader extends ClassLoader {

        Class<?> define(byte[] bytes) {
            return defineClass(null, bytes, 0, bytes.length);
        }
    }
}
