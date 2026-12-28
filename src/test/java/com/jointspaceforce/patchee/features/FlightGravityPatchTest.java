package com.jointspaceforce.patchee.features;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.zip.ZipFile;

import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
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
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.LabelNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * The FlightGravity byte patch: one branch inside Galacticraft's
 * {@code WorldUtil.getGravityForEntity(Entity)}.
 *
 * <p>
 * Galacticraft ships closed source, so the repo does not carry its class file. The tests
 * rebuild the instruction sequence this patch keys on, the opening of the shipped GTNH
 * build ({@code javap -p -c micdoodle8.mods.galacticraft.core.util.WorldUtil}:
 * {@code aload_0}, {@code getfield field_70170_p}, {@code getfield field_73011_w},
 * {@code instanceof IGalacticraftWorldProvider} at offset 7, {@code ifeq 244}, an
 * {@code instanceof IAntiGrav} branch at 244 returning {@code 0.0}, and {@code 0.08d}
 * returns in both the Galacticraft branch and the non-Galacticraft tail at 253), and pin:
 *
 * <ul>
 * <li>the hook call sits immediately after the provider test's {@code ifeq}, inside the
 * Galacticraft branch, so the Overworld, Nether and End never reach it;</li>
 * <li>that branch returns {@code 0.08d} — the stock double, through an
 * {@code ldc2_w}/{@code dreturn} pair, with no {@code dconst_0} left in it;</li>
 * <li>both {@code 0.08d} returns survive;</li>
 * <li>the resume point is handled both when it already carries a stack map frame and
 * when it does not (the real class does not);</li>
 * <li>idempotence, and refusal of every other shape;</li>
 * <li>the patched bytes still pass the JVM verifier (the injected frame), loaded with the
 * stubs the patched method needs;</li>
 * <li>optionally, against the real jar when {@code PATCHEE_GC_JAR} is set: the provider
 * {@code ifeq} still lands on the stock {@code IAntiGrav} test, the method gains exactly one
 * frame, and a second pass returns the same bytes.</li>
 * </ul>
 */
class FlightGravityPatchTest {

    /** Set to the GTNH Galacticraft jar to run the real-bytes checks; skipped otherwise. */
    private static final String REAL_JAR_ENV = "PATCHEE_GC_JAR";

    private static final String ENTITY = "net/minecraft/entity/Entity";
    private static final String WORLD = "net/minecraft/world/World";
    private static final String PROVIDER = "net/minecraft/world/WorldProvider";

    /** The stock anti-grav test the provider branch jumps to at offset 244. */
    private static final String ANTI_GRAV = "micdoodle8/mods/galacticraft/api/entity/IAntiGrav";

    /** The five instructions the patch inserts, plus the provider test's own ifeq. */
    private static final int INSERTED_INSTRUCTIONS = 5;

    // ---- the stock shape ---------------------------------------------------

    @Test
    void theHookSitsImmediatelyAfterTheProviderTest() {
        byte[] original = worldUtil(false);
        FlightGravityPatch.Result result = FlightGravityPatch.apply(original);
        assertEquals(FlightGravityPatch.State.PATCHED, result.state(), result.detail());
        assertEquals(1, result.sites());

        MethodNode method = method(result.bytes());
        int provider = providerTestIndex(method);
        List<AbstractInsnNode> insns = realInsns(method);
        assertEquals(
            realInsns(method(original)).size() + INSERTED_INSTRUCTIONS,
            insns.size(),
            "the method must grow by exactly the inserted block");

        // aload_0, getfield world, getfield provider, instanceof, ifeq
        assertEquals(
            Opcodes.ALOAD,
            insns.get(provider - 3)
                .getOpcode());
        FieldInsnNode providerField = (FieldInsnNode) insns.get(provider - 1);
        assertEquals(WORLD, providerField.owner);
        assertEquals("field_73011_w", providerField.name);
        JumpInsnNode branch = (JumpInsnNode) insns.get(provider + 1);
        assertEquals(Opcodes.IFEQ, branch.getOpcode());

        // The insert: aload_0 / invokestatic hook / ifeq / dconst_0 / dreturn
        VarInsnNode self = (VarInsnNode) insns.get(provider + 2);
        assertEquals(Opcodes.ALOAD, self.getOpcode());
        assertEquals(0, self.var, "the entity is local 0 of a static method");
        MethodInsnNode hook = (MethodInsnNode) insns.get(provider + 3);
        assertEquals(Opcodes.INVOKESTATIC, hook.getOpcode());
        assertEquals(FlightGravityPatch.HOOK_OWNER, hook.owner);
        assertEquals(FlightGravityPatch.HOOK_NAME, hook.name);
        assertEquals(FlightGravityPatch.HOOK_DESC, hook.desc);
        assertEquals(
            Opcodes.IFEQ,
            insns.get(provider + 4)
                .getOpcode());
        // ldc2_w 0.08d: an LDC node holding a Double, the same constant the stock tail uses.
        assertTrue(insns.get(provider + 5) instanceof LdcInsnNode, "the taken branch must load 0.08d");
        assertEquals(
            Opcodes.LDC,
            insns.get(provider + 5)
                .getOpcode(),
            "a Double constant is written as ldc2_w");
        assertEquals(
            0,
            Double.compare(0.08d, (Double) ((LdcInsnNode) insns.get(provider + 5)).cst),
            "the taken branch must return the stock 0.08d, not 0.0");
        assertEquals(
            Opcodes.DRETURN,
            insns.get(provider + 6)
                .getOpcode());
        // The original branch body follows the insert untouched.
        assertTrue(insns.get(provider + 7) instanceof LdcInsnNode, "the stock branch body moved");
        assertEquals(0, Double.compare(0.08d, (Double) ((LdcInsnNode) insns.get(provider + 7)).cst));
    }

    @Test
    void theReplacedBranchReturnsTheOverworldPullAndSkipsTheStockReturn() {
        MethodNode method = method(
            FlightGravityPatch.apply(worldUtil(false))
                .bytes());
        int provider = providerTestIndex(method);
        List<AbstractInsnNode> insns = realInsns(method);

        JumpInsnNode replaceBranch = (JumpInsnNode) insns.get(provider + 4);
        AbstractInsnNode literal = insns.get(provider + 5);
        assertTrue(literal instanceof LdcInsnNode, "the taken branch must load a literal");
        assertEquals(
            0,
            Double.compare(0.08d, (Double) ((LdcInsnNode) literal).cst),
            "the taken branch must return 0.08d");
        int replacedReturn = method.instructions.indexOf(insns.get(provider + 6));
        assertEquals(
            Opcodes.DRETURN,
            insns.get(provider + 6)
                .getOpcode());
        int resume = method.instructions.indexOf(replaceBranch.label);
        assertTrue(resume > replacedReturn, "the not-replaced path must skip the ldc2_w/dreturn pair");
        // The insert is all there is: no GOTO, no zero constant, no extra return.
        assertEquals(0, countOpcode(method, Opcodes.GOTO));
        assertEquals(0, countOpcode(method, Opcodes.DCONST_0), "the injected block must not return 0.0");
        // Two stock returns plus the injected return; no other return moved.
        assertEquals(3, countOpcode(method, Opcodes.DRETURN), "a stock return was lost or another was added");
    }

    @Test
    void bothStockReturnsSurviveAndTheBranchAddsTheSameDouble() {
        MethodNode before = method(worldUtil(false));
        MethodNode after = method(
            FlightGravityPatch.apply(worldUtil(false))
                .bytes());
        assertEquals(2, countDouble(before, 0.08d), "the fixture must carry both stock returns");
        assertEquals(3, countDouble(after, 0.08d), "both stock 0.08d returns must survive, plus the injected one");
        assertEquals(0, countOpcode(after, Opcodes.DCONST_0), "the injected branch must not return 0.0");
    }

    // ---- the resume point --------------------------------------------------

    @Test
    void aResumePointWithoutAFrameGetsOne() {
        byte[] original = worldUtil(false);
        int framesBefore = frameCount(method(original));
        MethodNode patched = method(
            FlightGravityPatch.apply(original)
                .bytes());
        assertEquals(framesBefore + 1, frameCount(patched), "the injected proceed label needs its own frame");
        assertTrue(frameFollows(jumpAfterHook(patched).label), "the new proceed label must carry the frame");
    }

    @Test
    void aResumePointWithAFrameReusesIt() {
        byte[] original = worldUtil(true);
        int framesBefore = frameCount(method(original));
        assertTrue(framesBefore >= 2, "the fixture must carry a frame at the resume point");

        FlightGravityPatch.Result result = FlightGravityPatch.apply(original);
        assertEquals(FlightGravityPatch.State.PATCHED, result.state(), result.detail());
        MethodNode patched = method(result.bytes());
        assertEquals(framesBefore, frameCount(patched), "an existing frame must be reused, not duplicated");
        assertTrue(frameFollows(jumpAfterHook(patched).label), "the branch must land on the existing frame");
        // And the hook is there exactly once, on the same branch.
        assertEquals(1, hookCalls(patched));
        assertEquals(3, countDouble(patched, 0.08d), "two stock returns plus the injected one");
    }

    // ---- idempotence -------------------------------------------------------

    @Test
    void aSecondPassChangesNothing() {
        byte[] once = FlightGravityPatch.apply(worldUtil(false))
            .bytes();
        FlightGravityPatch.Result twice = FlightGravityPatch.apply(once);
        assertEquals(FlightGravityPatch.State.ALREADY_PATCHED, twice.state(), twice.detail());
        assertSame(once, twice.bytes(), "an already patched class must come back untouched");
        assertArrayEquals(once, twice.bytes());
        assertEquals(0, twice.sites());
        MethodNode method = method(once);
        assertEquals(1, hookCalls(method), "the hook was duplicated");
    }

    // ---- refusal -----------------------------------------------------------

    @Test
    void aClassWithoutTheProviderTestIsRefused() {
        byte[] other = worldUtilWithoutProviderTest();
        FlightGravityPatch.Result result = FlightGravityPatch.apply(other);
        assertEquals(FlightGravityPatch.State.UNEXPECTED_SHAPE, result.state());
        assertSame(other, result.bytes(), "a refused class must come back untouched");
        assertTrue(
            result.detail()
                .contains("instanceof"),
            result.detail());
    }

    @Test
    void aProviderTestWithoutAnIfeqIsRefused() {
        byte[] other = worldUtilWithBareProviderTest();
        FlightGravityPatch.Result result = FlightGravityPatch.apply(other);
        assertEquals(FlightGravityPatch.State.UNEXPECTED_SHAPE, result.state());
        assertSame(other, result.bytes());
        assertTrue(
            result.detail()
                .contains("IFEQ"),
            result.detail());
    }

    @Test
    void aNonStaticMethodIsRefused() {
        byte[] instanceMethod = worldUtil(false, false);
        FlightGravityPatch.Result result = FlightGravityPatch.apply(instanceMethod);
        assertEquals(FlightGravityPatch.State.UNEXPECTED_SHAPE, result.state(), result.detail());
        assertSame(instanceMethod, result.bytes());
        assertTrue(
            result.detail()
                .contains("static"),
            result.detail());
    }

    @Test
    void aClassWithTheWrongNameIsRefused() {
        byte[] other = worldUtilInOtherClass();
        FlightGravityPatch.Result result = FlightGravityPatch.apply(other);
        assertEquals(FlightGravityPatch.State.UNEXPECTED_SHAPE, result.state());
        assertSame(other, result.bytes());
        assertTrue(
            result.detail()
                .contains(FlightGravityPatch.TARGET_INTERNAL_NAME),
            result.detail());
    }

    @Test
    void aMissingMethodIsRefused() {
        ClassWriter writer = new ClassWriter(0);
        writer.visit(
            Opcodes.V1_8,
            Opcodes.ACC_PUBLIC,
            FlightGravityPatch.TARGET_INTERNAL_NAME,
            null,
            "java/lang/Object",
            null);
        writer.visitEnd();
        byte[] empty = writer.toByteArray();
        FlightGravityPatch.Result result = FlightGravityPatch.apply(empty);
        assertEquals(FlightGravityPatch.State.UNEXPECTED_SHAPE, result.state());
        assertSame(empty, result.bytes());
        assertTrue(
            result.detail()
                .contains(FlightGravityPatch.METHOD_NAME),
            result.detail());
    }

    @Test
    void patchesARenamedGetGravityForEntityWithTheSameDescriptor() {
        byte[] original = renameMethod(worldUtil(false), "computeGravityForEntity");
        FlightGravityPatch.Result result = FlightGravityPatch.apply(original);

        assertEquals(FlightGravityPatch.State.PATCHED, result.state(), result.detail());
        assertEquals(1, result.sites());
        assertTrue(FlightGravityPatch.hasHook(methodByDesc(result.bytes())));
    }

    @Test
    void refusesTwoMethodsSharingTheDescriptorWhenTheNameIsGone() {
        byte[] original = withSecondSameDescriptor(
            renameMethod(worldUtil(false), "computeGravityForEntity"),
            "secondGravityForEntity");
        FlightGravityPatch.Result result = FlightGravityPatch.apply(original);

        assertEquals(FlightGravityPatch.State.UNEXPECTED_SHAPE, result.state(), result.detail());
        assertSame(original, result.bytes());
    }

    @Test
    void emptyOrNullBytesAreRefused() {
        assertEquals(
            FlightGravityPatch.State.UNEXPECTED_SHAPE,
            FlightGravityPatch.apply(null)
                .state());
        byte[] empty = new byte[0];
        FlightGravityPatch.Result result = FlightGravityPatch.apply(empty);
        assertEquals(FlightGravityPatch.State.UNEXPECTED_SHAPE, result.state());
        assertSame(empty, result.bytes());
    }

    // ---- the patched bytes still verify ------------------------------------

    @Test
    void patchedBytesPassTheJvmVerifier(@TempDir Path dir) throws Exception {
        byte[] patched = FlightGravityPatch.apply(worldUtil(false))
            .bytes();
        // Galacticraft and the game are not on the test classpath, so every type the patched
        // method mentions is stubbed next to it: the JVM then verifies the real patched bytes,
        // the injected full-frame proceed label included. URLClassLoader asks the parent first,
        // so the stubbed names are also resolved child first by StubFirstLoader.
        writeClass(dir, ENTITY, entityStub());
        writeClass(dir, WORLD, worldStub());
        writeClass(dir, PROVIDER, worldProviderStub());
        writeClass(dir, FlightGravityPatch.PROVIDER_INTERFACE, providerInterfaceStub());
        writeClass(dir, FlightGravityPatch.HOOK_OWNER, hookStub());
        writeClass(dir, FlightGravityPatch.TARGET_INTERNAL_NAME, patched);

        List<String> stubs = Arrays
            .asList(ENTITY, WORLD, PROVIDER, FlightGravityPatch.PROVIDER_INTERFACE, FlightGravityPatch.HOOK_OWNER);
        try (URLClassLoader loader = new StubFirstLoader(
            new URL[] { dir.toUri()
                .toURL() },
            getClass().getClassLoader(),
            stubs)) {
            Class<?> loaded = Class.forName(FlightGravityPatch.TARGET_INTERNAL_NAME.replace('/', '.'), true, loader);
            // Linking verifies every method of the class, the patched frame included.
            loaded.getDeclaredConstructor()
                .newInstance();
            Method method = loaded.getDeclaredMethod(
                FlightGravityPatch.METHOD_NAME,
                Class.forName(ENTITY.replace('/', '.'), false, loader));
            assertEquals(double.class, method.getReturnType());
            assertTrue(Modifier.isStatic(method.getModifiers()), "the patched method must stay static");
        }
    }

    // ---- the real jar, when it is pointed at -------------------------------

    @Test
    void patchesTheRealGalacticraftBytesWhenTheJarIsAvailable() throws Exception {
        String jar = System.getenv(REAL_JAR_ENV);
        Assumptions.assumeTrue(
            jar != null && Files.isRegularFile(Paths.get(jar)),
            "set " + REAL_JAR_ENV + " to the GTNH Galacticraft jar to run the real-bytes checks");

        byte[] real = readEntry(jar, FlightGravityPatch.TARGET_INTERNAL_NAME + ".class");
        MethodNode before = method(real);
        int providerBefore = providerTestIndex(before);
        assertTrue(providerBefore >= 0, "real bytes: no instanceof IGalacticraftWorldProvider");
        JumpInsnNode stockBranch = (JumpInsnNode) realInsns(before).get(providerBefore + 1);
        assertEquals(Opcodes.IFEQ, stockBranch.getOpcode(), "real bytes: no ifeq after the provider test");
        assertStockAntiGravPath(stockBranch.label);
        // The stock branch skips the whole Galacticraft body to reach offset 244.
        int stockDistance = distanceToTarget(before, stockBranch);
        assertTrue(
            stockDistance > INSERTED_INSTRUCTIONS,
            "real bytes: the provider ifeq does not skip the Galacticraft body");
        int framesBefore = frameCount(before);

        FlightGravityPatch.Result result = FlightGravityPatch.apply(real);
        assertEquals(FlightGravityPatch.State.PATCHED, result.state(), result.detail());
        assertEquals(1, result.sites());

        MethodNode after = method(result.bytes());
        List<AbstractInsnNode> insns = realInsns(after);
        int provider = providerTestIndex(after);
        assertEquals(1, hookCalls(after), "real bytes: the hook call is missing");

        // The hook call is the first thing the provider ifeq's fall-through does.
        assertEquals(
            Opcodes.IFEQ,
            insns.get(provider + 1)
                .getOpcode(),
            "real bytes: no ifeq before the hook");
        VarInsnNode self = (VarInsnNode) insns.get(provider + 2);
        assertEquals(Opcodes.ALOAD, self.getOpcode(), "real bytes: the hook must be the first thing after the ifeq");
        assertEquals(0, self.var, "real bytes: the entity is local 0 of a static method");
        MethodInsnNode hook = (MethodInsnNode) insns.get(provider + 3);
        assertEquals(Opcodes.INVOKESTATIC, hook.getOpcode());
        assertEquals(FlightGravityPatch.HOOK_OWNER, hook.owner);
        assertEquals(
            FlightGravityPatch.HOOK_NAME,
            hook.name,
            "real bytes: the hook must be the Overworld-pull predicate");
        assertEquals(FlightGravityPatch.HOOK_DESC, hook.desc);

        // The inserted return loads the stock double and returns it.
        assertEquals(
            Opcodes.IFEQ,
            insns.get(provider + 4)
                .getOpcode(),
            "real bytes: the hook must be followed by ifeq");
        AbstractInsnNode taken = insns.get(provider + 5);
        assertTrue(taken instanceof LdcInsnNode, "real bytes: the taken branch must load 0.08d");
        assertEquals(
            0,
            Double.compare(0.08d, (Double) ((LdcInsnNode) taken).cst),
            "real bytes: the taken branch must return 0.08d");
        assertEquals(
            Opcodes.DRETURN,
            insns.get(provider + 6)
                .getOpcode(),
            "real bytes: the insert must return");

        // The provider ifeq was not retargeted: it still lands on the stock anti-grav test,
        // whose failing path still returns 0.08d on the non-Galacticraft route, and it still
        // skips the whole Galacticraft body past the inserted block.
        JumpInsnNode patchedBranch = (JumpInsnNode) insns.get(provider + 1);
        assertStockAntiGravPath(patchedBranch.label);
        assertTrue(
            distanceToTarget(after, patchedBranch) >= stockDistance,
            "real bytes: the provider ifeq now lands inside the inserted block");

        // Exactly one new frame: the inserted proceed label. The stock frames stay as they are.
        assertEquals(framesBefore + 1, frameCount(after), "real bytes: the method must gain exactly one frame");

        // The check sits inside the Galacticraft branch, so every stock 0.08d return survives,
        // and the injected branch adds one more of the same double.
        assertEquals(
            countDouble(before, 0.08d) + 1,
            countDouble(after, 0.08d),
            "real bytes: the injected 0.08d is missing, or a stock one was lost");
        assertTrue(countDouble(after, 0.08d) > 1, "real bytes: the stock 0.08d returns are gone");
        assertEquals(
            countOpcode(before, Opcodes.DCONST_0),
            countOpcode(after, Opcodes.DCONST_0),
            "real bytes: no dconst_0 may be injected");

        FlightGravityPatch.Result twice = FlightGravityPatch.apply(result.bytes());
        assertEquals(FlightGravityPatch.State.ALREADY_PATCHED, twice.state());
        assertArrayEquals(result.bytes(), twice.bytes(), "real bytes: a second pass rewrote a byte");
    }

    // ---- helpers: reading the built class ----------------------------------

    private static ClassNode read(byte[] bytes) {
        ClassNode node = new ClassNode();
        new ClassReader(bytes).accept(node, 0);
        return node;
    }

    private static MethodNode method(byte[] bytes) {
        for (MethodNode method : read(bytes).methods) {
            if (FlightGravityPatch.METHOD_NAME.equals(method.name)
                && FlightGravityPatch.METHOD_DESC.equals(method.desc)) {
                return method;
            }
        }
        throw new AssertionError("no " + FlightGravityPatch.METHOD_NAME + " in " + bytes.length + " bytes");
    }

    private static MethodNode methodByDesc(byte[] bytes) {
        for (MethodNode method : read(bytes).methods) {
            if (FlightGravityPatch.METHOD_DESC.equals(method.desc)) {
                return method;
            }
        }
        throw new AssertionError("no method with descriptor " + FlightGravityPatch.METHOD_DESC);
    }

    private static byte[] renameMethod(byte[] bytes, String newName) {
        ClassNode node = read(bytes);
        for (MethodNode method : node.methods) {
            if (FlightGravityPatch.METHOD_NAME.equals(method.name)
                && FlightGravityPatch.METHOD_DESC.equals(method.desc)) {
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
            FlightGravityPatch.METHOD_DESC,
            null,
            null);
        second.instructions.add(new InsnNode(Opcodes.DCONST_0));
        second.instructions.add(new InsnNode(Opcodes.DRETURN));
        second.maxStack = 2;
        second.maxLocals = 1;
        node.methods.add(second);
        ClassWriter writer = new ClassWriter(0);
        node.accept(writer);
        return writer.toByteArray();
    }

    private static List<AbstractInsnNode> realInsns(MethodNode method) {
        List<AbstractInsnNode> out = new ArrayList<AbstractInsnNode>();
        for (AbstractInsnNode insn : method.instructions.toArray()) {
            if (insn.getOpcode() >= 0) {
                out.add(insn);
            }
        }
        return out;
    }

    /** Index of the {@code instanceof IGalacticraftWorldProvider} in the real instructions. */
    private static int providerTestIndex(MethodNode method) {
        List<AbstractInsnNode> insns = realInsns(method);
        for (int i = 0; i < insns.size(); i++) {
            AbstractInsnNode insn = insns.get(i);
            if (insn.getOpcode() == Opcodes.INSTANCEOF
                && FlightGravityPatch.PROVIDER_INTERFACE.equals(((TypeInsnNode) insn).desc)) {
                return i;
            }
        }
        return -1;
    }

    private static JumpInsnNode jumpAfterHook(MethodNode method) {
        int provider = providerTestIndex(method);
        return (JumpInsnNode) realInsns(method).get(provider + 4);
    }

    /** The next instruction that is more than a label, line number or frame. */
    private static AbstractInsnNode nextReal(AbstractInsnNode insn) {
        AbstractInsnNode cursor = insn;
        while (cursor != null && cursor.getOpcode() < 0) {
            cursor = cursor.getNext();
        }
        return cursor;
    }

    /** How many instruction nodes separate a branch from its target label. */
    private static int distanceToTarget(MethodNode method, JumpInsnNode branch) {
        return method.instructions.indexOf(branch.label) - method.instructions.indexOf(branch);
    }

    /**
     * The stock landing of the provider {@code ifeq}: {@code aload_0},
     * {@code instanceof IAntiGrav}, {@code ifeq <tail>}, and a tail that loads {@code 0.08d} and
     * returns it. A retargeted branch fails here.
     */
    private static void assertStockAntiGravPath(LabelNode label) {
        AbstractInsnNode first = nextReal(label);
        assertNotNull(first, "no instruction at the provider branch target");
        assertEquals(Opcodes.ALOAD, first.getOpcode(), "the provider ifeq must land on the anti-grav test");
        assertEquals(0, ((VarInsnNode) first).var, "the anti-grav test reads local 0");
        AbstractInsnNode second = nextReal(first.getNext());
        assertEquals(Opcodes.INSTANCEOF, second.getOpcode(), "the anti-grav test must be an instanceof");
        assertEquals(ANTI_GRAV, ((TypeInsnNode) second).desc, "the provider ifeq was retargeted");
        AbstractInsnNode third = nextReal(second.getNext());
        assertEquals(Opcodes.IFEQ, third.getOpcode(), "the anti-grav test must branch on the tail");
        AbstractInsnNode tail = nextReal(((JumpInsnNode) third).label);
        assertTrue(tail instanceof LdcInsnNode, "the non-Galacticraft tail must load a literal");
        assertEquals(
            0,
            Double.compare(0.08d, (Double) ((LdcInsnNode) tail).cst),
            "the non-Galacticraft tail must return the stock 0.08d");
        assertEquals(Opcodes.DRETURN, nextReal(tail.getNext()).getOpcode(), "the tail must return");
    }

    /** True when a stack map frame sits at {@code label} and labels are the only nodes between. */
    private static boolean frameFollows(LabelNode label) {
        for (AbstractInsnNode node = label; node != null; node = node.getNext()) {
            if (node instanceof FrameNode) {
                return true;
            }
            if (node.getOpcode() >= 0) {
                return false;
            }
        }
        return false;
    }

    private static int hookCalls(MethodNode method) {
        int n = 0;
        for (AbstractInsnNode insn : method.instructions.toArray()) {
            if (insn.getOpcode() != Opcodes.INVOKESTATIC) {
                continue;
            }
            MethodInsnNode call = (MethodInsnNode) insn;
            if (FlightGravityPatch.HOOK_OWNER.equals(call.owner) && FlightGravityPatch.HOOK_NAME.equals(call.name)) {
                n++;
            }
        }
        return n;
    }

    private static int frameCount(MethodNode method) {
        int n = 0;
        for (AbstractInsnNode insn : method.instructions.toArray()) {
            if (insn instanceof FrameNode) {
                n++;
            }
        }
        return n;
    }

    private static int countOpcode(MethodNode method, int opcode) {
        int n = 0;
        for (AbstractInsnNode insn : method.instructions.toArray()) {
            if (insn.getOpcode() == opcode) {
                n++;
            }
        }
        return n;
    }

    private static int countDouble(MethodNode method, double value) {
        int n = 0;
        for (AbstractInsnNode insn : method.instructions.toArray()) {
            if (insn instanceof LdcInsnNode && ((LdcInsnNode) insn).cst instanceof Double) {
                if (Double.compare((Double) ((LdcInsnNode) insn).cst, value) == 0) {
                    n++;
                }
            }
        }
        return n;
    }

    // ---- helpers: the synthetic Galacticraft shape -------------------------

    /** Shared with {@link FlightGravityTransformerTest}; see the shape documented below. */
    static byte[] worldUtil(boolean frameAtResume) {
        return worldUtil(frameAtResume, true);
    }

    /**
     * The shipped method, reduced to the opening this patch keys on:
     *
     * <pre>
     * aload_0 / getfield world / getfield provider / instanceof IGalacticraftWorldProvider
     * ifeq &lt;tail&gt;            // not a Galacticraft dimension
     * ldc2_w 0.08d           // the Galacticraft branch (really 0.08d - provider.getGravity())
     * dreturn
     * &lt;tail&gt;: ldc2_w 0.08d
     * dreturn
     * </pre>
     *
     * @param frameAtResume true to put an F_SAME frame at the resume point, as a future
     *                      Galacticraft build might
     * @param isStatic      false to build the same body as an instance method, which the
     *                      patch must refuse
     */
    private static byte[] worldUtil(boolean frameAtResume, boolean isStatic) {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        writer.visit(
            Opcodes.V1_8,
            Opcodes.ACC_PUBLIC,
            FlightGravityPatch.TARGET_INTERNAL_NAME,
            null,
            "java/lang/Object",
            null);
        writeDefaultConstructor(writer);

        int access = Opcodes.ACC_PUBLIC | (isStatic ? Opcodes.ACC_STATIC : 0);
        MethodVisitor mv = writer
            .visitMethod(access, FlightGravityPatch.METHOD_NAME, FlightGravityPatch.METHOD_DESC, null, null);
        mv.visitCode();

        mv.visitVarInsn(Opcodes.ALOAD, 0);
        mv.visitFieldInsn(Opcodes.GETFIELD, ENTITY, "field_70170_p", "L" + WORLD + ";");
        mv.visitFieldInsn(Opcodes.GETFIELD, WORLD, "field_73011_w", "L" + PROVIDER + ";");
        mv.visitTypeInsn(Opcodes.INSTANCEOF, FlightGravityPatch.PROVIDER_INTERFACE);

        Label resume = new Label();
        Label tail = new Label();
        mv.visitJumpInsn(Opcodes.IFEQ, tail);
        mv.visitLabel(resume);
        if (frameAtResume) {
            mv.visitFrame(Opcodes.F_SAME, 0, null, 0, null);
        }
        mv.visitLdcInsn(Double.valueOf(0.08d));
        mv.visitInsn(Opcodes.DRETURN);

        mv.visitLabel(tail);
        mv.visitFrame(Opcodes.F_SAME, 0, null, 0, null);
        mv.visitLdcInsn(Double.valueOf(0.08d));
        mv.visitInsn(Opcodes.DRETURN);
        mv.visitMaxs(0, 1);
        mv.visitEnd();

        writer.visitEnd();
        return writer.toByteArray();
    }

    /** The same class with no provider test at all, shared with {@link FlightGravityTransformerTest}. */
    static byte[] worldUtilWithoutProviderTest() {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        writer.visit(
            Opcodes.V1_8,
            Opcodes.ACC_PUBLIC,
            FlightGravityPatch.TARGET_INTERNAL_NAME,
            null,
            "java/lang/Object",
            null);
        MethodVisitor mv = writer.visitMethod(
            Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC,
            FlightGravityPatch.METHOD_NAME,
            FlightGravityPatch.METHOD_DESC,
            null,
            null);
        mv.visitCode();
        mv.visitLdcInsn(Double.valueOf(0.08d));
        mv.visitInsn(Opcodes.DRETURN);
        mv.visitMaxs(0, 1);
        mv.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }

    /** The provider test is there but nothing branches on it, so the site cannot be found. */
    private static byte[] worldUtilWithBareProviderTest() {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        writer.visit(
            Opcodes.V1_8,
            Opcodes.ACC_PUBLIC,
            FlightGravityPatch.TARGET_INTERNAL_NAME,
            null,
            "java/lang/Object",
            null);
        MethodVisitor mv = writer.visitMethod(
            Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC,
            FlightGravityPatch.METHOD_NAME,
            FlightGravityPatch.METHOD_DESC,
            null,
            null);
        mv.visitCode();
        mv.visitVarInsn(Opcodes.ALOAD, 0);
        mv.visitFieldInsn(Opcodes.GETFIELD, ENTITY, "field_70170_p", "L" + WORLD + ";");
        mv.visitFieldInsn(Opcodes.GETFIELD, WORLD, "field_73011_w", "L" + PROVIDER + ";");
        mv.visitTypeInsn(Opcodes.INSTANCEOF, FlightGravityPatch.PROVIDER_INTERFACE);
        mv.visitInsn(Opcodes.POP);
        mv.visitLdcInsn(Double.valueOf(0.08d));
        mv.visitInsn(Opcodes.DRETURN);
        mv.visitMaxs(0, 1);
        mv.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }

    /** The right method on the wrong class, shared with {@link FlightGravityTransformerTest}. */
    static byte[] worldUtilInOtherClass() {
        byte[] right = worldUtil(false);
        ClassNode node = read(right);
        // A plainly fake class: no jar ships com.example.OtherUtil, so the test cannot imply one.
        node.name = "com/example/OtherUtil";
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        node.accept(writer);
        return writer.toByteArray();
    }

    // ---- helpers: the stubs the verifier test writes -----------------------

    private static void writeDefaultConstructor(ClassWriter writer) {
        MethodVisitor init = writer.visitMethod(Opcodes.ACC_PUBLIC, "<init>", "()V", null, null);
        init.visitCode();
        init.visitVarInsn(Opcodes.ALOAD, 0);
        init.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false);
        init.visitInsn(Opcodes.RETURN);
        init.visitMaxs(0, 0);
        init.visitEnd();
    }

    /** {@code net.minecraft.entity.Entity}, with the one field the patched method reads. */
    private static byte[] entityStub() {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        writer.visit(Opcodes.V1_8, Opcodes.ACC_PUBLIC, ENTITY, null, "java/lang/Object", null);
        writer.visitField(Opcodes.ACC_PUBLIC, "field_70170_p", "L" + WORLD + ";", null, null)
            .visitEnd();
        writeDefaultConstructor(writer);
        writer.visitEnd();
        return writer.toByteArray();
    }

    /** {@code net.minecraft.world.World}, with the provider field the patched method reads. */
    private static byte[] worldStub() {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        writer.visit(Opcodes.V1_8, Opcodes.ACC_PUBLIC, WORLD, null, "java/lang/Object", null);
        writer.visitField(Opcodes.ACC_PUBLIC, "field_73011_w", "L" + PROVIDER + ";", null, null)
            .visitEnd();
        writeDefaultConstructor(writer);
        writer.visitEnd();
        return writer.toByteArray();
    }

    /** {@code net.minecraft.world.WorldProvider}. */
    private static byte[] worldProviderStub() {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        writer.visit(Opcodes.V1_8, Opcodes.ACC_PUBLIC, PROVIDER, null, "java/lang/Object", null);
        writeDefaultConstructor(writer);
        writer.visitEnd();
        return writer.toByteArray();
    }

    /** The Galacticraft marker interface the provider test is an {@code instanceof} of. */
    private static byte[] providerInterfaceStub() {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        writer.visit(
            Opcodes.V1_8,
            Opcodes.ACC_PUBLIC | Opcodes.ACC_INTERFACE | Opcodes.ACC_ABSTRACT,
            FlightGravityPatch.PROVIDER_INTERFACE,
            null,
            "java/lang/Object",
            null);
        writer.visitEnd();
        return writer.toByteArray();
    }

    /** The injected hook, with the exact name and descriptor the patch calls. */
    private static byte[] hookStub() {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        writer.visit(Opcodes.V1_8, Opcodes.ACC_PUBLIC, FlightGravityPatch.HOOK_OWNER, null, "java/lang/Object", null);
        MethodVisitor hook = writer.visitMethod(
            Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC,
            FlightGravityPatch.HOOK_NAME,
            FlightGravityPatch.HOOK_DESC,
            null,
            null);
        hook.visitCode();
        hook.visitInsn(Opcodes.ICONST_0);
        hook.visitInsn(Opcodes.IRETURN);
        hook.visitMaxs(0, 0);
        hook.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }

    private static void writeClass(Path dir, String internalName, byte[] bytes) throws Exception {
        Path file = dir.resolve(internalName + ".class");
        Files.createDirectories(file.getParent());
        Files.write(file, bytes);
    }

    /**
     * A {@link URLClassLoader} that resolves the listed names from its own URLs before asking
     * the parent. The dev classpath carries its own {@code net.minecraft} classes, and the
     * verifier test needs one consistent set of types: the patched class, its stubs and the
     * hook stub must all see the same stubbed {@code Entity}.
     */
    private static final class StubFirstLoader extends URLClassLoader {

        private final List<String> stubs;

        StubFirstLoader(URL[] urls, ClassLoader parent, List<String> stubs) {
            super(urls, parent);
            this.stubs = stubs;
        }

        @Override
        protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
            synchronized (getClassLoadingLock(name)) {
                Class<?> loaded = findLoadedClass(name);
                if (loaded == null && stubs.contains(name)) {
                    loaded = findClass(name);
                }
                if (loaded == null) {
                    loaded = super.loadClass(name, false);
                }
                if (resolve) {
                    resolveClass(loaded);
                }
                return loaded;
            }
        }
    }

    private static byte[] readEntry(String jar, String entry) throws Exception {
        try (ZipFile zip = new ZipFile(jar)) {
            assertNotNull(zip.getEntry(entry), jar + " has no " + entry);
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
