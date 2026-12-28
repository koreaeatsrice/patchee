package com.jointspaceforce.patchee.features;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.lang.reflect.Method;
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
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * The BootsJumpBoost byte patch: one constant inside Thaumcraft's
 * {@code EventHandlerEntity.playerJumps(LivingJumpEvent)}.
 *
 * <p>
 * Thaumcraft ships closed source, so the repo does not carry its class file. The tests
 * rebuild the exact instruction sequence this patch keys on, the one in
 * {@code Thaumcraft-1.7.10-4.2.3.5.jar}
 * ({@code javap -p -c ...EventHandlerEntity#playerJumps}: {@code aload_1},
 * {@code getfield LivingEvent$LivingJumpEvent.entityLiving : LEntityLivingBase;},
 * {@code dup}, {@code getfield field_70181_x}, {@code ldc2_w 0.2750000059604645d},
 * {@code dadd}, {@code putfield} at offsets 50-62), and pin:
 *
 * <ul>
 * <li>the literal is replaced by {@code aload event / getfield entityLiving /
 * checkcast EntityPlayer / invokestatic jumpBoost}, with {@code dadd} and
 * {@code putfield} untouched, so the stack shape is the same one double in, one
 * double out;</li>
 * <li>a handler whose motion write is fed straight by an {@code aload} of a player
 * local (no {@code dup}) is handled the same way;</li>
 * <li>the player is reached through the field the class itself used, and a field of
 * any other type is refused;</li>
 * <li>idempotence, and refusal of every other shape;</li>
 * <li>the patched bytes still pass the JVM verifier, loaded with the stubs the patched method
 * needs;</li>
 * <li>optionally, against the real jar when {@code PATCHEE_TC_JAR} is set.</li>
 * </ul>
 */
class BootsJumpBoostPatchTest {

    /** Set to the Thaumcraft jar to run the real-bytes checks; skipped otherwise. */
    private static final String REAL_JAR_ENV = "PATCHEE_TC_JAR";

    private static final String EVENT = "net/minecraftforge/event/entity/living/LivingEvent$LivingJumpEvent";
    private static final String EVENT_FIELD = "entityLiving";
    private static final String LIVING = "net/minecraft/entity/EntityLivingBase";
    private static final String PLAYER = "net/minecraft/entity/player/EntityPlayer";

    // ---- the real shape ----------------------------------------------------

    @Test
    void replacesTheLiteralWithTheHookCall() {
        byte[] original = handler(BootsJumpBoostPatch.TARGET_INTERNAL_NAME, Shape.EVENT);
        BootsJumpBoostPatch.Result result = BootsJumpBoostPatch.apply(original);
        assertEquals(BootsJumpBoostPatch.State.PATCHED, result.state(), result.detail());
        assertEquals(1, result.sites());

        MethodNode method = method(result.bytes());
        assertEquals(0, boostLiterals(method), "the 0.275 literal must be gone");
        assertEquals(1, hookCalls(method));
        // The literal was one double; the call produces one double, so dadd is unchanged.
        assertEquals(1, countOpcode(method, Opcodes.DADD));
        assertEquals(1, countOpcode(method, Opcodes.PUTFIELD));
    }

    @Test
    void theEmittedSequenceIsLoadCopyCastCall() {
        MethodNode method = method(
            BootsJumpBoostPatch.apply(handler(BootsJumpBoostPatch.TARGET_INTERNAL_NAME, Shape.EVENT))
                .bytes());
        List<AbstractInsnNode> insns = realInsns(method);
        int hook = hookIndex(insns);
        assertTrue(hook >= 0, "no hook call in the patched method");

        // aload <event>
        VarInsnNode eventLoad = (VarInsnNode) insns.get(hook - 3);
        assertEquals(Opcodes.ALOAD, eventLoad.getOpcode());
        assertEquals(1, eventLoad.var, "the event is local 1");

        // getfield <copied from the class>: same owner, name and descriptor
        FieldInsnNode copied = (FieldInsnNode) insns.get(hook - 2);
        assertEquals(Opcodes.GETFIELD, copied.getOpcode());
        assertEquals(EVENT, copied.owner);
        assertEquals(EVENT_FIELD, copied.name);
        assertEquals("L" + LIVING + ";", copied.desc);

        // checkcast EntityPlayer
        TypeInsnNode cast = (TypeInsnNode) insns.get(hook - 1);
        assertEquals(Opcodes.CHECKCAST, cast.getOpcode());
        assertEquals(PLAYER, cast.desc);

        // invokestatic BootsJumpBoostHooks.jumpBoost(EntityPlayer)D
        MethodInsnNode call = (MethodInsnNode) insns.get(hook);
        assertEquals(Opcodes.INVOKESTATIC, call.getOpcode());
        assertEquals(BootsJumpBoostPatch.HOOK_OWNER, call.owner);
        assertEquals(BootsJumpBoostPatch.HOOK_NAME, call.name);
        assertEquals(BootsJumpBoostPatch.HOOK_DESC, call.desc);

        // dadd / putfield, untouched
        assertEquals(
            Opcodes.DADD,
            insns.get(hook + 1)
                .getOpcode());
        FieldInsnNode store = (FieldInsnNode) insns.get(hook + 2);
        assertEquals(Opcodes.PUTFIELD, store.getOpcode());
        assertEquals(BootsJumpBoostPatch.MOTION_Y_FIELD, store.name);
        assertEquals("D", store.desc);

        // and the stock dup/getfield pair before the call is still there
        assertEquals(
            Opcodes.DUP,
            insns.get(hook - 5)
                .getOpcode());
        FieldInsnNode motion = (FieldInsnNode) insns.get(hook - 4);
        assertEquals(Opcodes.GETFIELD, motion.getOpcode());
        assertEquals(BootsJumpBoostPatch.MOTION_Y_FIELD, motion.name);
    }

    @Test
    void aDirectPlayerLocalIsHandledTheSameWay() {
        byte[] original = handler(BootsJumpBoostPatch.TARGET_INTERNAL_NAME, Shape.DIRECT);
        BootsJumpBoostPatch.Result result = BootsJumpBoostPatch.apply(original);
        assertEquals(BootsJumpBoostPatch.State.PATCHED, result.state(), result.detail());

        MethodNode method = method(result.bytes());
        assertEquals(0, boostLiterals(method), "the 0.275 literal must be gone");
        List<AbstractInsnNode> insns = realInsns(method);
        int hook = hookIndex(insns);
        assertTrue(hook >= 0, "no hook call in the patched method");

        VarInsnNode playerLoad = (VarInsnNode) insns.get(hook - 2);
        assertEquals(Opcodes.ALOAD, playerLoad.getOpcode());
        assertEquals(2, playerLoad.var, "the player is local 2 in this shape");
        TypeInsnNode cast = (TypeInsnNode) insns.get(hook - 1);
        assertEquals(Opcodes.CHECKCAST, cast.getOpcode());
        assertEquals(PLAYER, cast.desc);
        assertEquals(
            Opcodes.DADD,
            insns.get(hook + 1)
                .getOpcode());
        assertEquals(
            Opcodes.PUTFIELD,
            insns.get(hook + 2)
                .getOpcode());
        // no event field is copied for a direct load: the aload is the whole player source
        assertEquals(1, countOpcode(method, Opcodes.GETFIELD), "only the motionY read must remain");
    }

    // ---- idempotence -------------------------------------------------------

    @Test
    void aSecondPassChangesNothing() {
        byte[] once = BootsJumpBoostPatch.apply(handler(BootsJumpBoostPatch.TARGET_INTERNAL_NAME, Shape.EVENT))
            .bytes();
        BootsJumpBoostPatch.Result twice = BootsJumpBoostPatch.apply(once);
        assertEquals(BootsJumpBoostPatch.State.ALREADY_PATCHED, twice.state(), twice.detail());
        assertSame(once, twice.bytes(), "an already patched class must come back untouched");
        assertArrayEquals(once, twice.bytes());
        assertEquals(0, twice.sites());
        assertEquals(1, hookCalls(method(once)), "the hook was duplicated");
    }

    // ---- the boot line's input: the patched flag ---------------------------

    @Test
    void aFreshBootDoesNotClaimAPatch() {
        BootsJumpBoost.resetForTest();
        assertFalse(BootsJumpBoost.patched(), "a fresh boot must not claim a patch");
    }

    @Test
    void markPatchedIsWhatTheBootLineReads() {
        BootsJumpBoost.resetForTest();
        BootsJumpBoost.markPatched();
        assertTrue(BootsJumpBoost.patched(), "markPatched must answer patched");
    }

    @Test
    void resetForTestClearsThePatchedFlag() {
        BootsJumpBoost.markPatched();
        assertTrue(BootsJumpBoost.patched());
        BootsJumpBoost.resetForTest();
        assertFalse(BootsJumpBoost.patched(), "resetForTest must clear the patched flag");
    }

    @Test
    void markingPatchedTwiceStaysPatched() {
        BootsJumpBoost.resetForTest();
        BootsJumpBoost.markPatched();
        BootsJumpBoost.markPatched();
        assertTrue(BootsJumpBoost.patched(), "a second boot of the class is still patched");
    }

    // ---- refusal -----------------------------------------------------------

    @Test
    void aDupFedByTheWrongFieldTypeIsRefused() {
        byte[] other = handler(BootsJumpBoostPatch.TARGET_INTERNAL_NAME, Shape.WRONG_FIELD_TYPE);
        BootsJumpBoostPatch.Result result = BootsJumpBoostPatch.apply(other);
        assertEquals(BootsJumpBoostPatch.State.UNEXPECTED_SHAPE, result.state(), result.detail());
        assertSame(other, result.bytes(), "a refused class must come back untouched");
        assertTrue(
            result.detail()
                .contains("Lnet/minecraft/entity/Entity;"),
            result.detail());
        assertTrue(
            result.detail()
                .contains("cannot be identified"),
            result.detail());
    }

    @Test
    void twoBoostLiteralsAreRefused() {
        byte[] other = handler(BootsJumpBoostPatch.TARGET_INTERNAL_NAME, Shape.TWO_BOOSTS);
        BootsJumpBoostPatch.Result result = BootsJumpBoostPatch.apply(other);
        assertEquals(BootsJumpBoostPatch.State.UNEXPECTED_SHAPE, result.state());
        assertSame(other, result.bytes());
        assertTrue(
            result.detail()
                .contains("found 2"),
            result.detail());
    }

    @Test
    void noBoostLiteralIsRefused() {
        byte[] other = handler(BootsJumpBoostPatch.TARGET_INTERNAL_NAME, Shape.NO_BOOST);
        BootsJumpBoostPatch.Result result = BootsJumpBoostPatch.apply(other);
        assertEquals(BootsJumpBoostPatch.State.UNEXPECTED_SHAPE, result.state());
        assertSame(other, result.bytes());
        assertTrue(
            result.detail()
                .contains("found 0"),
            result.detail());
    }

    @Test
    void aMissingMotionWriteIsRefused() {
        byte[] other = handler(BootsJumpBoostPatch.TARGET_INTERNAL_NAME, Shape.NO_MOTION_READ);
        BootsJumpBoostPatch.Result result = BootsJumpBoostPatch.apply(other);
        assertEquals(BootsJumpBoostPatch.State.UNEXPECTED_SHAPE, result.state());
        assertSame(other, result.bytes());
        assertTrue(
            result.detail()
                .contains(BootsJumpBoostPatch.MOTION_Y_FIELD),
            result.detail());
    }

    @Test
    void theWrongClassIsRefused() {
        byte[] other = handler("com/example/OtherEntity", Shape.EVENT);
        BootsJumpBoostPatch.Result result = BootsJumpBoostPatch.apply(other);
        assertEquals(BootsJumpBoostPatch.State.UNEXPECTED_SHAPE, result.state());
        assertSame(other, result.bytes());
        assertTrue(
            result.detail()
                .contains(BootsJumpBoostPatch.TARGET_INTERNAL_NAME),
            result.detail());
    }

    @Test
    void aClassWithoutTheMethodIsRefused() {
        ClassWriter writer = new ClassWriter(0);
        writer.visit(
            Opcodes.V1_8,
            Opcodes.ACC_PUBLIC,
            BootsJumpBoostPatch.TARGET_INTERNAL_NAME,
            null,
            "java/lang/Object",
            null);
        writer.visitEnd();
        byte[] empty = writer.toByteArray();
        BootsJumpBoostPatch.Result result = BootsJumpBoostPatch.apply(empty);
        assertEquals(BootsJumpBoostPatch.State.UNEXPECTED_SHAPE, result.state());
        assertSame(empty, result.bytes());
        assertTrue(
            result.detail()
                .contains(BootsJumpBoostPatch.METHOD_NAME),
            result.detail());
    }

    @Test
    void patchesARenamedPlayerJumpsWithTheSameDescriptor() {
        byte[] original = renameMethod(handler(BootsJumpBoostPatch.TARGET_INTERNAL_NAME, Shape.EVENT), "onPlayerJumps");
        BootsJumpBoostPatch.Result result = BootsJumpBoostPatch.apply(original);

        assertEquals(BootsJumpBoostPatch.State.PATCHED, result.state(), result.detail());
        assertEquals(1, result.sites());
        assertTrue(BootsJumpBoostPatch.hasHook(methodByDesc(result.bytes())));
    }

    @Test
    void refusesTwoMethodsSharingTheDescriptorWhenTheNameIsGone() {
        byte[] original = withSecondSameDescriptor(
            renameMethod(handler(BootsJumpBoostPatch.TARGET_INTERNAL_NAME, Shape.EVENT), "onPlayerJumps"),
            "secondPlayerJumps");
        BootsJumpBoostPatch.Result result = BootsJumpBoostPatch.apply(original);

        assertEquals(BootsJumpBoostPatch.State.UNEXPECTED_SHAPE, result.state(), result.detail());
        assertSame(original, result.bytes());
    }

    @Test
    void emptyOrNullBytesAreRefused() {
        assertEquals(
            BootsJumpBoostPatch.State.UNEXPECTED_SHAPE,
            BootsJumpBoostPatch.apply(null)
                .state());
        byte[] empty = new byte[0];
        BootsJumpBoostPatch.Result result = BootsJumpBoostPatch.apply(empty);
        assertEquals(BootsJumpBoostPatch.State.UNEXPECTED_SHAPE, result.state());
        assertSame(empty, result.bytes());
    }

    // ---- the patched bytes still verify ------------------------------------

    @Test
    void patchedBytesPassTheJvmVerifier(@TempDir Path dir) throws Exception {
        byte[] patched = BootsJumpBoostPatch.apply(handler(BootsJumpBoostPatch.TARGET_INTERNAL_NAME, Shape.EVENT))
            .bytes();
        // Thaumcraft and the game are not on the test classpath, so the event, the living
        // entity, the player and the injected hook are stubbed next to the patched class. The
        // JVM then verifies the real patched bytes: the copied getfield, the checkcast and the
        // double the hook returns. StubFirstLoader resolves the stubs before the parent class
        // loader, so the patched method and its stubs share one set of types.
        writeClass(dir, EVENT, jumpEventStub());
        writeClass(dir, LIVING, livingStub());
        writeClass(dir, PLAYER, playerStub());
        writeClass(dir, BootsJumpBoostPatch.HOOK_OWNER, hookStub());
        writeClass(dir, BootsJumpBoostPatch.TARGET_INTERNAL_NAME, patched);

        List<String> stubs = Arrays.asList(EVENT, LIVING, PLAYER, BootsJumpBoostPatch.HOOK_OWNER);
        try (URLClassLoader loader = new StubFirstLoader(
            new URL[] { dir.toUri()
                .toURL() },
            getClass().getClassLoader(),
            stubs)) {
            Class<?> loaded = Class.forName(BootsJumpBoostPatch.TARGET_INTERNAL_NAME.replace('/', '.'), true, loader);
            // Linking verifies every method of the class.
            loaded.getDeclaredConstructor()
                .newInstance();
            Method method = loaded.getDeclaredMethod(
                BootsJumpBoostPatch.METHOD_NAME,
                Class.forName(EVENT.replace('/', '.'), false, loader));
            assertEquals(void.class, method.getReturnType());
        }
    }

    // ---- the real jar, when it is pointed at -------------------------------

    @Test
    void patchesTheRealThaumcraftBytesWhenTheJarIsAvailable() throws Exception {
        String jar = System.getenv(REAL_JAR_ENV);
        Assumptions.assumeTrue(
            jar != null && Files.isRegularFile(Paths.get(jar)),
            "set " + REAL_JAR_ENV + " to the Thaumcraft jar to run the real-bytes checks");

        byte[] real = readEntry(jar, BootsJumpBoostPatch.TARGET_INTERNAL_NAME + ".class");
        assertEquals(1, boostLiterals(method(real)), "real bytes: the fixture is not Thaumcraft's shape");

        BootsJumpBoostPatch.Result result = BootsJumpBoostPatch.apply(real);
        assertEquals(BootsJumpBoostPatch.State.PATCHED, result.state(), result.detail());
        assertEquals(1, result.sites());

        MethodNode after = method(result.bytes());
        assertEquals(0, boostLiterals(after), "real bytes: the 0.275 literal is still there");
        assertEquals(1, hookCalls(after), "real bytes: the hook call is missing");
        List<AbstractInsnNode> insns = realInsns(after);
        MethodInsnNode call = (MethodInsnNode) insns.get(hookIndex(insns));
        assertEquals(BootsJumpBoostPatch.HOOK_NAME, call.name);
        FieldInsnNode copied = (FieldInsnNode) insns.get(hookIndex(insns) - 2);
        assertEquals(EVENT, copied.owner);
        assertEquals(EVENT_FIELD, copied.name);
        assertEquals("L" + LIVING + ";", copied.desc);

        BootsJumpBoostPatch.Result twice = BootsJumpBoostPatch.apply(result.bytes());
        assertEquals(BootsJumpBoostPatch.State.ALREADY_PATCHED, twice.state());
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
            if (BootsJumpBoostPatch.METHOD_NAME.equals(method.name)
                && BootsJumpBoostPatch.METHOD_DESC.equals(method.desc)) {
                return method;
            }
        }
        throw new AssertionError("no " + BootsJumpBoostPatch.METHOD_NAME + " in " + bytes.length + " bytes");
    }

    private static MethodNode methodByDesc(byte[] bytes) {
        for (MethodNode method : read(bytes).methods) {
            if (BootsJumpBoostPatch.METHOD_DESC.equals(method.desc)) {
                return method;
            }
        }
        throw new AssertionError("no method with descriptor " + BootsJumpBoostPatch.METHOD_DESC);
    }

    private static byte[] renameMethod(byte[] bytes, String newName) {
        ClassNode node = read(bytes);
        for (MethodNode method : node.methods) {
            if (BootsJumpBoostPatch.METHOD_NAME.equals(method.name)
                && BootsJumpBoostPatch.METHOD_DESC.equals(method.desc)) {
                method.name = newName;
            }
        }
        ClassWriter writer = new ClassWriter(0);
        node.accept(writer);
        return writer.toByteArray();
    }

    private static byte[] withSecondSameDescriptor(byte[] bytes, String name) {
        ClassNode node = read(bytes);
        MethodNode second = new MethodNode(Opcodes.ACC_PUBLIC, name, BootsJumpBoostPatch.METHOD_DESC, null, null);
        second.instructions.add(new InsnNode(Opcodes.RETURN));
        second.maxStack = 0;
        second.maxLocals = 2;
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

    private static int hookIndex(List<AbstractInsnNode> insns) {
        for (int i = 0; i < insns.size(); i++) {
            AbstractInsnNode insn = insns.get(i);
            if (insn.getOpcode() != Opcodes.INVOKESTATIC) {
                continue;
            }
            MethodInsnNode call = (MethodInsnNode) insn;
            if (BootsJumpBoostPatch.HOOK_OWNER.equals(call.owner) && BootsJumpBoostPatch.HOOK_NAME.equals(call.name)
                && BootsJumpBoostPatch.HOOK_DESC.equals(call.desc)) {
                return i;
            }
        }
        return -1;
    }

    private static int hookCalls(MethodNode method) {
        return hookIndex(realInsns(method)) < 0 ? 0 : 1;
    }

    private static int boostLiterals(MethodNode method) {
        int n = 0;
        for (AbstractInsnNode insn : method.instructions.toArray()) {
            if (!(insn instanceof LdcInsnNode)) {
                continue;
            }
            Object cst = ((LdcInsnNode) insn).cst;
            if (cst instanceof Double && (Double) cst == BootsJumpBoostPatch.BOOST_CONSTANT) {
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

    // ---- helpers: the synthetic Thaumcraft shape ---------------------------

    /** The handler bodies this patch keys on, and the ones it must refuse. Shared with the transformer test. */
    enum Shape {

        /** The shipped form: the event field is dup'ed, then motionY is read. */
        EVENT,

        /** The player is a local, loaded straight onto the stack (no dup, no event field). */
        DIRECT,

        /** The dup is fed by a field of type Entity instead of EntityLivingBase. */
        WRONG_FIELD_TYPE,

        /** Two 0.275 literals in one method. */
        TWO_BOOSTS,

        /** No 0.275 literal at all. */
        NO_BOOST,

        /** The literal is not preceded by a motionY read. */
        NO_MOTION_READ
    }

    /** A synthetic handler of the given shape; shared with {@link BootsJumpBoostTransformerTest}. */
    static byte[] handler(String className, Shape shape) {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        writer.visit(Opcodes.V1_8, Opcodes.ACC_PUBLIC, className, null, "java/lang/Object", null);

        MethodVisitor init = writer.visitMethod(Opcodes.ACC_PUBLIC, "<init>", "()V", null, null);
        init.visitCode();
        init.visitVarInsn(Opcodes.ALOAD, 0);
        init.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false);
        init.visitInsn(Opcodes.RETURN);
        init.visitMaxs(0, 0);
        init.visitEnd();

        MethodVisitor mv = writer.visitMethod(
            Opcodes.ACC_PUBLIC,
            BootsJumpBoostPatch.METHOD_NAME,
            BootsJumpBoostPatch.METHOD_DESC,
            null,
            null);
        mv.visitCode();

        if (shape == Shape.DIRECT) {
            // aload_2 (the player local) / getfield motionY / <boost> / dadd / putfield
            mv.visitVarInsn(Opcodes.ALOAD, 2);
            mv.visitFieldInsn(Opcodes.GETFIELD, PLAYER, BootsJumpBoostPatch.MOTION_Y_FIELD, "D");
        } else {
            // aload_1 (the event) / getfield entityLiving / dup / getfield motionY
            mv.visitVarInsn(Opcodes.ALOAD, 1);
            if (shape == Shape.WRONG_FIELD_TYPE) {
                mv.visitFieldInsn(Opcodes.GETFIELD, EVENT, EVENT_FIELD, "Lnet/minecraft/entity/Entity;");
                mv.visitInsn(Opcodes.DUP);
                mv.visitFieldInsn(
                    Opcodes.GETFIELD,
                    "net/minecraft/entity/Entity",
                    BootsJumpBoostPatch.MOTION_Y_FIELD,
                    "D");
            } else {
                mv.visitFieldInsn(Opcodes.GETFIELD, EVENT, EVENT_FIELD, "L" + LIVING + ";");
                mv.visitInsn(Opcodes.DUP);
                mv.visitFieldInsn(Opcodes.GETFIELD, LIVING, BootsJumpBoostPatch.MOTION_Y_FIELD, "D");
            }
        }

        if (shape == Shape.NO_MOTION_READ) {
            mv.visitInsn(Opcodes.DUP2);
            mv.visitInsn(Opcodes.POP2);
        }

        if (shape == Shape.NO_BOOST) {
            mv.visitInsn(Opcodes.DCONST_0);
        } else if (shape == Shape.TWO_BOOSTS) {
            mv.visitLdcInsn(Double.valueOf(BootsJumpBoostPatch.BOOST_CONSTANT));
            mv.visitInsn(Opcodes.DADD);
            mv.visitLdcInsn(Double.valueOf(BootsJumpBoostPatch.BOOST_CONSTANT));
        } else {
            mv.visitLdcInsn(Double.valueOf(BootsJumpBoostPatch.BOOST_CONSTANT));
        }
        mv.visitInsn(Opcodes.DADD);
        mv.visitFieldInsn(
            Opcodes.PUTFIELD,
            shape == Shape.WRONG_FIELD_TYPE ? "net/minecraft/entity/Entity" : (shape == Shape.DIRECT ? PLAYER : LIVING),
            BootsJumpBoostPatch.MOTION_Y_FIELD,
            "D");
        mv.visitInsn(Opcodes.RETURN);
        mv.visitMaxs(0, 3);
        mv.visitEnd();

        writer.visitEnd();
        return writer.toByteArray();
    }

    // ---- helpers: the stubs the verifier test writes -----------------------

    private static void writeDefaultConstructor(ClassWriter writer, String superName) {
        MethodVisitor init = writer.visitMethod(Opcodes.ACC_PUBLIC, "<init>", "()V", null, null);
        init.visitCode();
        init.visitVarInsn(Opcodes.ALOAD, 0);
        init.visitMethodInsn(Opcodes.INVOKESPECIAL, superName, "<init>", "()V", false);
        init.visitInsn(Opcodes.RETURN);
        init.visitMaxs(0, 0);
        init.visitEnd();
    }

    /** The jump event, with the one field the handler reads. */
    private static byte[] jumpEventStub() {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        writer.visit(Opcodes.V1_8, Opcodes.ACC_PUBLIC, EVENT, null, "java/lang/Object", null);
        writer.visitField(Opcodes.ACC_PUBLIC, EVENT_FIELD, "L" + LIVING + ";", null, null)
            .visitEnd();
        writeDefaultConstructor(writer, "java/lang/Object");
        writer.visitEnd();
        return writer.toByteArray();
    }

    /** The living entity, with vanilla's vertical motion field. */
    private static byte[] livingStub() {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        writer.visit(Opcodes.V1_8, Opcodes.ACC_PUBLIC, LIVING, null, "java/lang/Object", null);
        writer.visitField(Opcodes.ACC_PUBLIC, BootsJumpBoostPatch.MOTION_Y_FIELD, "D", null, null)
            .visitEnd();
        writeDefaultConstructor(writer, "java/lang/Object");
        writer.visitEnd();
        return writer.toByteArray();
    }

    /** The player the hook call casts to. */
    private static byte[] playerStub() {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        writer.visit(Opcodes.V1_8, Opcodes.ACC_PUBLIC, PLAYER, null, LIVING, null);
        writeDefaultConstructor(writer, LIVING);
        writer.visitEnd();
        return writer.toByteArray();
    }

    /** The injected hook, with the exact name and descriptor the patch calls. */
    private static byte[] hookStub() {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        writer.visit(Opcodes.V1_8, Opcodes.ACC_PUBLIC, BootsJumpBoostPatch.HOOK_OWNER, null, "java/lang/Object", null);
        MethodVisitor hook = writer.visitMethod(
            Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC,
            BootsJumpBoostPatch.HOOK_NAME,
            BootsJumpBoostPatch.HOOK_DESC,
            null,
            null);
        hook.visitCode();
        hook.visitInsn(Opcodes.DCONST_0);
        hook.visitInsn(Opcodes.DRETURN);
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
     * the parent, so the stubs win over the dev classpath's own copies of the game classes.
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
