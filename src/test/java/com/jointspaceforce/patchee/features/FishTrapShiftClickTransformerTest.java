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
import java.util.ArrayList;
import java.util.List;

import net.minecraft.inventory.Container;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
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

        // The fixture must really carry the shapes the patch clears — a
        // try/catch block and a runtime-visible type annotation — or the
        // cleared-body assertions below would prove nothing.
        MethodNode fixtureTransfer = method(
            read(original, ClassReader.EXPAND_FRAMES),
            FishTrapShiftClick.METHOD_NAME_MCP,
            FishTrapShiftClick.TRANSFER_DESC);
        assertFalse(
            empty(fixtureTransfer.tryCatchBlocks),
            "the fixture's transfer method must carry a try/catch block");
        assertFalse(
            empty(fixtureTransfer.visibleTypeAnnotations),
            "the fixture's transfer method must carry a runtime-visible type annotation");

        byte[] patched = withSettings(
            "B:enabled=true\nB:enableGtppFishTrap=true\n",
            () -> new FishTrapShiftClickTransformer().transform(TARGET, TARGET, original));

        assertTrue(FishTrapShiftClick.declaresHook(gtPlusPlus.core.container.ContainerFishTrap.class));

        assertNotSame(original, patched);

        ClassNode node = read(patched, ClassReader.EXPAND_FRAMES);
        MethodNode transfer = method(node, FishTrapShiftClick.METHOD_NAME_MCP, FishTrapShiftClick.TRANSFER_DESC);
        List<AbstractInsnNode> real = realInstructions(transfer);
        assertEquals(5, real.size());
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

        assertTrue(FishTrapShiftClick.applied());
        assertFalse(FishTrapShiftClick.refused());
    }

    @Test
    void patchesTheSrgNamedMethod() {
        byte[] renamed = withTransferNamed(fixtureBytes(), FishTrapShiftClick.METHOD_NAME_SRG);

        byte[] patched = withSettings(
            "B:enabled=true\nB:enableGtppFishTrap=true\n",
            () -> new FishTrapShiftClickTransformer().transform(TARGET, TARGET, renamed));

        assertNotSame(renamed, patched);

        MethodNode transfer = method(
            read(patched, ClassReader.EXPAND_FRAMES),
            FishTrapShiftClick.METHOD_NAME_SRG,
            FishTrapShiftClick.TRANSFER_DESC);
        List<AbstractInsnNode> real = realInstructions(transfer);
        assertEquals(5, real.size());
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

    /** Rewrites the fixture's shift-click name, the way the SRG jar spells it. */
    private static byte[] withTransferNamed(byte[] original, String name) {
        ClassNode node = read(original, 0);
        MethodNode transfer = method(node, FishTrapShiftClick.METHOD_NAME_MCP, FishTrapShiftClick.TRANSFER_DESC);
        transfer.name = name;
        ClassWriter writer = new ClassWriter(0);
        node.accept(writer);
        return writer.toByteArray();
    }

    /** A class with the target's name and nothing else. */
    private static byte[] emptyClass(String name) {
        ClassWriter writer = new ClassWriter(0);
        writer.visit(Opcodes.V1_8, Opcodes.ACC_PUBLIC, name.replace('.', '/'), null, "java/lang/Object", null);
        writer.visitEnd();
        return writer.toByteArray();
    }

    /** Defines class bytes in a throwaway loader so the JVM verifies them. */
    private static final class ByteLoader extends ClassLoader {

        Class<?> define(byte[] bytes) {
            return defineClass(null, bytes, 0, bytes.length);
        }
    }
}
