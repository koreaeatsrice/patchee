package com.jointspaceforce.patchee.features;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FrameNode;
import org.objectweb.asm.tree.InsnList;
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
 * Galacticraft applies planet gravity with a mixin on vanilla's
 * {@code EntityLivingBase.moveEntityWithHeading}: {@code motionY -= 0.08} becomes
 * {@code motionY -= WorldUtil.getGravityForEntity(this)}. The helper starts with
 *
 * <pre>
 * 0: aload_0
 * 1: getfield field_70170_p            // entity.worldObj
 * 4: getfield field_73011_w            // world.provider
 * 7: instanceof IGalacticraftWorldProvider
 * 10: ifeq 244                         // not a GC dimension; 244 is the anti-grav test
 * </pre>
 *
 * and the branch taken at offset 7 returns {@code 0.08d - provider.getGravity()}.
 *
 * <p>
 * Offset 244 is <b>not</b> the stock return: in the shipped jar it is the
 * {@code instanceof IAntiGrav} branch, which returns {@code 0.0} for an anti-grav
 * entity. The non-Galacticraft fall-through is the {@code 0.08d} return at offset
 * 253, behind that branch's own {@code ifeq 253}. A player is not
 * {@code IAntiGrav}, so the Overworld, the Nether and the End reach 244 through the
 * {@code ifeq}, fail the anti-grav test and return {@code 0.08d} at 253.
 *
 * <p>
 * The patch inserts a check immediately <b>after</b> the provider test's {@code ifeq},
 * still inside the Galacticraft branch:
 *
 * <pre>
 * if (FlightGravityHooks.overworldPull(entity)) return 0.08d;
 * </pre>
 *
 * <p>
 * The literal returned there is the same {@code 0.08d} the stock path returns. The branch it
 * replaces would have returned {@code 0.08 - provider.getGravity()}: the Moon provider's
 * gravity is {@code 0.062} and the orbit provider's is {@code 0.075}, so the pull subtracted
 * there is {@code 0.018} on the Moon and {@code 0.005} in orbit, against {@code 0.08} in the
 * Overworld. In a tick where the hover clamp fires the inserted pull therefore matches the
 * Overworld's and the player is moved by the same amount in both worlds. The measured order
 * is: the chestplate writes {@code motionY}, {@code moveEntity} consumes it, then the pull is
 * subtracted and {@code motionY} is scaled by {@code 0.98}. What differs between worlds is
 * the value stored at the end of the tick, which is the value the next tick reads.
 *
 * <p>
 * With the pack's Hodgepodge hover fix (no-key hover target {@code 0.0} in
 * {@code useJetpack}) the Overworld moves {@code 0.0} every tick and stores {@code -0.0784},
 * the {@code (0 - 0.08) * 0.98} of that tick. The Moon alternates: the moved value is
 * {@code 0.0} on one tick and {@code -0.0176} on the next, an average sink of {@code 0.0088}
 * per tick, and the stored value on the odd ticks is {@code -0.0176} =
 * {@code (0 - 0.018) * 0.98}. After the patch the Moon moves {@code 0.0} every tick and
 * stores {@code -0.0784}, the same as the Overworld. The sneak ramp out of an idle hover to
 * the {@code -0.2875} sink reaches the target in 5 ticks in the Overworld, about 20 ticks on the
 * Moon, and 5 after the patch.
 *
 * <p>
 * Returning {@code 0.0} was rejected: the {@code -0.03} hover re-trigger never opens,
 * {@code motionY} then decays only by the {@code 0.98} factor from the {@code 0.2875} climb,
 * so the player coasts {@code 0.2875 / (1 - 0.98)} = about 14.4 blocks and holds that
 * altitude.
 *
 * <p>
 * Creative flight needs nothing from this patch: {@code EntityPlayer.moveEntityWithHeading}
 * saves {@code motionY}, calls super and restores {@code saved * 0.6}, so the {@code isFlying}
 * clause in the hook is defensive. While the replacement is in force the early return also
 * skips the {@code IArmorGravity} armor loop below this branch.
 *
 * <p>
 * The Overworld, the Nether and the End take the {@code ifeq}, jump past the insert and
 * never reach the hook, so the insert cannot affect them by construction and their
 * bytes are unchanged. Inside a Galacticraft dimension the
 * planet pull is replaced while the player is off the ground with flight engaged, and
 * the stock pull is returned otherwise.
 *
 * <p>
 * The insertion adds no local and no stack depth change at any existing label:
 * {@code aload_0} at offset 0 was not touched, the new {@code DRETURN} is reached only through the
 * new {@code IFEQ}, and the resume label carries {@code F_SAME} (same locals as the
 * method's entry, empty stack), which is exactly true at that offset. The writer runs
 * with {@code COMPUTE_MAXS}, never {@code COMPUTE_FRAMES}.
 *
 * <p>
 * Idempotent: a class that already calls the hook reports
 * {@link State#ALREADY_PATCHED} and its bytes are handed back unchanged.
 */
public final class FlightGravityPatch {

    /** The class Galacticraft ships, as the class loader names it. */
    public static final String TARGET_CLASS = "micdoodle8.mods.galacticraft.core.util.WorldUtil";

    /** The same class, in internal (slash) form. */
    public static final String TARGET_INTERNAL_NAME = "micdoodle8/mods/galacticraft/core/util/WorldUtil";

    /** The one method this patch touches. */
    public static final String METHOD_NAME = "getGravityForEntity";

    /** {@code (Entity) -> double}. */
    public static final String METHOD_DESC = "(Lnet/minecraft/entity/Entity;)D";

    /** The interface that marks a Galacticraft dimension. */
    public static final String PROVIDER_INTERFACE = "micdoodle8/mods/galacticraft/api/world/IGalacticraftWorldProvider";

    /** The Patchee class holding the injected method. */
    public static final String HOOK_OWNER = "com/jointspaceforce/patchee/features/FlightGravityHooks";

    /** The injected predicate. */
    public static final String HOOK_NAME = "overworldPull";

    /** {@code (Entity) -> boolean}. */
    public static final String HOOK_DESC = "(Lnet/minecraft/entity/Entity;)Z";

    /** How many provider tests a healthy method has. */
    public static final int SITE_COUNT = 1;

    /** What {@link #apply} found and did. */
    public enum State {

        /** The branch was inserted; {@link Result#bytes()} is the patched class. */
        PATCHED,

        /** The hook is already present; bytes are unchanged. */
        ALREADY_PATCHED,

        /** The class is not the shape this patch knows; bytes are unchanged. */
        UNEXPECTED_SHAPE
    }

    /** The outcome of one {@link #apply} call. */
    public static final class Result {

        private final State state;
        private final byte[] bytes;
        private final int sites;
        private final String detail;

        Result(State state, byte[] bytes, int sites, String detail) {
            this.state = state;
            this.bytes = bytes;
            this.sites = sites;
            this.detail = detail;
        }

        public State state() {
            return state;
        }

        /** The class bytes to hand back to the loader (never null). */
        public byte[] bytes() {
            return bytes;
        }

        /** How many edits this pass made (0 for an already-patched class). */
        public int sites() {
            return sites;
        }

        /** What was wrong, or what was done, in one line. */
        public String detail() {
            return detail;
        }
    }

    private FlightGravityPatch() {}

    /**
     * Apply the edit.
     *
     * @param original the class bytes as the loader sees them
     */
    public static Result apply(byte[] original) {
        if (original == null || original.length == 0) {
            return fail(original, "the class bytes are empty");
        }
        ClassNode node;
        try {
            node = read(original);
        } catch (RuntimeException unreadable) {
            return fail(original, "the class bytes could not be read: " + unreadable);
        }
        if (!TARGET_INTERNAL_NAME.equals(node.name)) {
            return fail(original, "this is " + node.name + ", not " + TARGET_INTERNAL_NAME);
        }
        MethodNode method = findTarget(node);
        if (method == null) {
            return fail(original, "no " + METHOD_NAME + METHOD_DESC + " method in " + TARGET_CLASS);
        }
        if ((method.access & Opcodes.ACC_STATIC) == 0) {
            return fail(
                original,
                METHOD_NAME + " is not static, so local 0 is not the entity and this patch cannot locate it");
        }
        if (hasHook(method)) {
            return new Result(State.ALREADY_PATCHED, original, 0, "");
        }

        int instances = 0;
        JumpInsnNode branch = null;
        for (AbstractInsnNode insn : method.instructions.toArray()) {
            if (!isProviderTest(insn)) {
                continue;
            }
            instances++;
            AbstractInsnNode next = nextReal(insn.getNext());
            if (next != null && next.getOpcode() == Opcodes.IFEQ) {
                branch = (JumpInsnNode) next;
            }
        }
        if (instances != SITE_COUNT) {
            return fail(
                original,
                "expected exactly " + SITE_COUNT
                    + " instanceof "
                    + PROVIDER_INTERFACE
                    + " test in "
                    + METHOD_NAME
                    + ", found "
                    + instances);
        }
        if (branch == null) {
            return fail(
                original,
                "the instanceof " + PROVIDER_INTERFACE
                    + " test is not followed by an IFEQ, so the Galacticraft "
                    + "branch cannot be located");
        }

        insertReplace(method, branch);
        return new Result(
            State.PATCHED,
            write(node),
            1,
            "planet gravity replaced by the Overworld pull while flight is engaged");
    }

    private static Result fail(byte[] original, String detail) {
        return new Result(State.UNEXPECTED_SHAPE, original, 0, detail);
    }

    /** True for the {@code instanceof IGalacticraftWorldProvider} test. */
    private static boolean isProviderTest(AbstractInsnNode insn) {
        if (insn.getOpcode() != Opcodes.INSTANCEOF) {
            return false;
        }
        return PROVIDER_INTERFACE.equals(((TypeInsnNode) insn).desc);
    }

    /** True when the method already calls this patch's hook. */
    static boolean hasHook(MethodNode method) {
        for (AbstractInsnNode insn : method.instructions.toArray()) {
            if (insn.getOpcode() != Opcodes.INVOKESTATIC) {
                continue;
            }
            MethodInsnNode call = (MethodInsnNode) insn;
            if (HOOK_OWNER.equals(call.owner) && HOOK_NAME.equals(call.name) && HOOK_DESC.equals(call.desc)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Insert the replace check right after the {@code ifeq}:
     *
     * <pre>
     * aload_0
     * invokestatic FlightGravityHooks.overworldPull
     * ifeq &lt;proceed&gt;
     * ldc2_w 0.08d
     * dreturn
     * &lt;proceed&gt;: frame F_SAME
     * </pre>
     *
     * <p>
     * The literal is {@value FlightGravity#STOCK_GRAVITY} — the same double the stock
     * tail returns, taken from the one constant that defines it — so the replaced path
     * returns the Overworld pull bit for bit.
     *
     * <p>
     * When the original code already carries a stack map frame at the instruction
     * this block resumes at, the new {@code IFEQ} branches to that existing label
     * instead of adding a second frame at the same offset. Both forms leave the
     * stack empty at the resume point, which is what {@code F_SAME} states.
     */
    private static void insertReplace(MethodNode method, JumpInsnNode branch) {
        LabelNode resume = existingFrameLabel(branch.getNext());
        InsnList inserted = new InsnList();
        inserted.add(new VarInsnNode(Opcodes.ALOAD, 0));
        inserted.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK_OWNER, HOOK_NAME, HOOK_DESC, false));
        if (resume != null) {
            inserted.add(new JumpInsnNode(Opcodes.IFEQ, resume));
            inserted.add(new LdcInsnNode(Double.valueOf(FlightGravity.STOCK_GRAVITY)));
            inserted.add(new InsnNode(Opcodes.DRETURN));
        } else {
            LabelNode proceed = new LabelNode();
            inserted.add(new JumpInsnNode(Opcodes.IFEQ, proceed));
            inserted.add(new LdcInsnNode(Double.valueOf(FlightGravity.STOCK_GRAVITY)));
            inserted.add(new InsnNode(Opcodes.DRETURN));
            inserted.add(proceed);
            inserted.add(new FrameNode(Opcodes.F_SAME, 0, null, 0, null));
        }
        method.instructions.insert(branch, inserted);
    }

    /**
     * The label of an existing stack map frame at or after {@code start}, or
     * {@code null} when the first real instruction there has no frame.
     */
    private static LabelNode existingFrameLabel(AbstractInsnNode start) {
        LabelNode label = null;
        for (AbstractInsnNode insn = start; insn != null; insn = insn.getNext()) {
            if (insn.getOpcode() >= 0) {
                return null;
            }
            if (insn instanceof LabelNode) {
                label = (LabelNode) insn;
            } else if (insn instanceof FrameNode) {
                return label;
            }
        }
        return null;
    }

    /** The one {@code getGravityForEntity(Entity)} method. */
    private static MethodNode findTarget(ClassNode node) {
        for (MethodNode method : node.methods) {
            if (METHOD_NAME.equals(method.name) && METHOD_DESC.equals(method.desc)) {
                return method;
            }
        }
        return null;
    }

    /** The next instruction that is more than a label, line number or frame. */
    private static AbstractInsnNode nextReal(AbstractInsnNode insn) {
        AbstractInsnNode cursor = insn;
        while (cursor != null && cursor.getOpcode() < 0) {
            cursor = cursor.getNext();
        }
        return cursor;
    }

    // COMPUTE_MAXS, never COMPUTE_FRAMES: the frames read from Galacticraft's class stay
    // as they are and ASM only moves them.
    private static byte[] write(ClassNode node) {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        node.accept(writer);
        return writer.toByteArray();
    }

    private static ClassNode read(byte[] bytes) {
        ClassNode node = new ClassNode();
        // No EXPAND_FRAMES: the StackMapTable frames must be kept in the form the
        // class carries, so the writer can move them instead of recomputing them.
        new ClassReader(bytes).accept(node, 0);
        return node;
    }

    /** One line per instruction of {@code getGravityForEntity}, for the fail-loud dump. */
    public static String dump(byte[] bytes) {
        try {
            ClassNode node = read(bytes);
            MethodNode method = findTarget(node);
            if (method == null) {
                return "no " + METHOD_NAME + METHOD_DESC + " method";
            }
            StringBuilder text = new StringBuilder();
            for (AbstractInsnNode insn : method.instructions.toArray()) {
                if (insn.getOpcode() < 0) {
                    continue;
                }
                text.append(opcodeText(insn))
                    .append(' ');
            }
            return text.toString();
        } catch (RuntimeException unreadable) {
            return "the class bytes could not be read: " + unreadable;
        }
    }

    private static String opcodeText(AbstractInsnNode insn) {
        if (insn instanceof MethodInsnNode) {
            MethodInsnNode call = (MethodInsnNode) insn;
            return call.owner + "." + call.name + call.desc;
        }
        if (insn instanceof TypeInsnNode) {
            return "instanceof " + ((TypeInsnNode) insn).desc;
        }
        if (insn instanceof LdcInsnNode) {
            return "#" + ((LdcInsnNode) insn).cst;
        }
        return String.valueOf(insn.getOpcode());
    }
}
