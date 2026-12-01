package com.jointspaceforce.patchee.features;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.InsnList;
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
 * The handler adds its jump boost only when the boot slot holds
 * {@code thaumcraft.common.items.armor.ItemBootsTraveller}, and the write is additive. The
 * real class in {@code Thaumcraft-1.7.10-4.2.3.5.jar} reads:
 *
 * <pre>
 * 50: aload_1
 * 51: getfield #637  // LivingEvent$LivingJumpEvent.entityLiving : Lnet/minecraft/entity/EntityLivingBase;
 * 54: dup
 * 55: getfield #643  // net/minecraft/entity/EntityLivingBase.field_70181_x : D
 * 58: ldc2_w  #644   // double 0.2750000059604645d
 * 61: dadd
 * 62: putfield #643  // field_70181_x : D
 * </pre>
 *
 * <p>
 * The patch replaces the {@code ldc2_w} with a call to
 * {@code BootsJumpBoostHooks.jumpBoost(player)}, so the impulse is {@code 0.0} while
 * hover mode is on and {@value BootsJumpBoost#STOCK_BOOST} otherwise:
 *
 * <pre>
 * aload &lt;player&gt;
 * checkcast net/minecraft/entity/player/EntityPlayer
 * invokestatic BootsJumpBoostHooks.jumpBoost
 * </pre>
 *
 * <p>
 * The player is reached through the event's own {@code entityLiving} field. The instruction
 * before {@code ldc2_w} is that field's {@code dup} in this class, so the patch walks back
 * over the {@code dup}, takes the {@code getfield} that fed it, requires its descriptor to be
 * exactly {@code Lnet/minecraft/entity/EntityLivingBase;}, and copies that exact
 * owner/name/descriptor from the class. The field name is never hardcoded: Thaumcraft's handler
 * is free to read a differently named field of that type. The load of the event local that
 * sits before the {@code getfield} is copied too, then the result is checked. A handler whose
 * literal is fed directly by an {@code aload} of a player local (no {@code dup}) is handled
 * the same way, one instruction at a time.
 *
 * <p>
 * The stack shape is unchanged: one double in, one double out, so the {@code dadd} and
 * {@code putfield} that follow are untouched. No label, no jump and no frame is added,
 * so {@code COMPUTE_MAXS} is enough.
 *
 * <p>
 * Only the {@code +0.275} impulse is gated. The boots keep their step height, their
 * forward push, their jump factor and their fall-distance trim; those live elsewhere
 * and this patch does not reach them.
 *
 * <p>
 * The site is found by shape, never by position: exactly one {@code ldc2_w} of
 * {@value #BOOST_CONSTANT} in that method, immediately after a
 * {@code getfield field_70181_x}. The instruction before that {@code getfield} must be
 * either an {@code aload} of a player local, or a {@code dup} of a
 * {@code Lnet/minecraft/entity/EntityLivingBase;} getfield that an {@code aload} of the event
 * local produced. Anything else is reported as {@link State#UNEXPECTED_SHAPE} and handed
 * back unchanged.
 *
 * <p>
 * Idempotent: the hook is looked for first. A patched class no longer carries the
 * constant at that site, so finding the constant and the hook together is not a case
 * that can arise; a class that already calls the hook reports
 * {@link State#ALREADY_PATCHED} with its bytes unchanged.
 */
public final class BootsJumpBoostPatch {

    /** The class Thaumcraft ships, as the class loader names it. */
    public static final String TARGET_CLASS = "thaumcraft.common.lib.events.EventHandlerEntity";

    /** The same class, in internal (slash) form. */
    public static final String TARGET_INTERNAL_NAME = "thaumcraft/common/lib/events/EventHandlerEntity";

    /** The one method this patch touches. */
    public static final String METHOD_NAME = "playerJumps";

    /** {@code (LivingJumpEvent) -> void}. */
    public static final String METHOD_DESC = "(Lnet/minecraftforge/event/entity/living/LivingEvent$LivingJumpEvent;)V";

    /** The Patchee class holding the injected method. */
    public static final String HOOK_OWNER = "com/jointspaceforce/patchee/features/BootsJumpBoostHooks";

    /** The injected impulse supplier. */
    public static final String HOOK_NAME = "jumpBoost";

    /** {@code (EntityPlayer) -> double}. */
    public static final String HOOK_DESC = "(Lnet/minecraft/entity/player/EntityPlayer;)D";

    /** The player class the injected call casts to. */
    public static final String PLAYER_INTERNAL_NAME = "net/minecraft/entity/player/EntityPlayer";

    /** Vanilla's vertical motion field. */
    public static final String MOTION_Y_FIELD = "field_70181_x";

    /** The type of the event field the handler reads before the {@code dup}. */
    public static final String ENTITY_LIVING_DESC = "Lnet/minecraft/entity/EntityLivingBase;";

    /** Thaumcraft's boost as the class stores it: {@code (double) 0.275f}. */
    public static final double BOOST_CONSTANT = 0.2750000059604645d;

    /** How many boost literals a healthy class has. */
    public static final int SITE_COUNT = 1;

    /** What {@link #apply} found and did. */
    public enum State {

        /** The constant was replaced; {@link Result#bytes()} is the patched class. */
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

    private BootsJumpBoostPatch() {}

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
        // The hook is asked first: a patched class no longer carries the constant here.
        if (hasHook(method)) {
            return new Result(State.ALREADY_PATCHED, original, 0, "");
        }

        LdcInsnNode site = null;
        int literals = 0;
        for (AbstractInsnNode insn : method.instructions.toArray()) {
            if (!(insn instanceof LdcInsnNode)) {
                continue;
            }
            Object cst = ((LdcInsnNode) insn).cst;
            if (!(cst instanceof Double) || ((Double) cst).doubleValue() != BOOST_CONSTANT) {
                continue;
            }
            literals++;
            site = (LdcInsnNode) insn;
        }
        if (literals != SITE_COUNT) {
            return fail(
                original,
                "expected exactly " + SITE_COUNT
                    + " boost literal ("
                    + BOOST_CONSTANT
                    + ") in "
                    + METHOD_NAME
                    + ", found "
                    + literals);
        }

        AbstractInsnNode motion = previousReal(site);
        if (!(motion instanceof FieldInsnNode) || motion.getOpcode() != Opcodes.GETFIELD
            || !MOTION_Y_FIELD.equals(((FieldInsnNode) motion).name)) {
            return fail(
                original,
                "the boost literal is not preceded by getfield " + MOTION_Y_FIELD
                    + ", so this is not Thaumcraft's motionY boost");
        }

        InsnList playerLoad = new InsnList();
        AbstractInsnNode before = previousReal(motion);
        if (before == null) {
            return fail(
                original,
                "there is no instruction before the getfield " + MOTION_Y_FIELD + ", so the player cannot be located");
        }
        if (before.getOpcode() == Opcodes.ALOAD) {
            // DIRECT: the player local is already on the stack under the double.
            playerLoad.add(new VarInsnNode(Opcodes.ALOAD, ((VarInsnNode) before).var));
        } else if (before.getOpcode() == Opcodes.DUP) {
            // VIA_EVENT: dup of the event's entityLiving, so the player is that field.
            AbstractInsnNode living = previousReal(before);
            if (!(living instanceof FieldInsnNode) || living.getOpcode() != Opcodes.GETFIELD) {
                return fail(
                    original,
                    "the dup before getfield " + MOTION_Y_FIELD
                        + " is not fed by a getfield, so the player cannot be located");
            }
            FieldInsnNode entityLiving = (FieldInsnNode) living;
            if (!ENTITY_LIVING_DESC.equals(entityLiving.desc)) {
                return fail(
                    original,
                    "the dup before getfield " + MOTION_Y_FIELD
                        + " is fed by getfield "
                        + entityLiving.owner
                        + "."
                        + entityLiving.name
                        + " of type "
                        + entityLiving.desc
                        + ", not "
                        + ENTITY_LIVING_DESC
                        + ", so the event's entityLiving cannot be identified");
            }
            AbstractInsnNode eventLoad = previousReal(living);
            if (eventLoad == null || eventLoad.getOpcode() != Opcodes.ALOAD) {
                return fail(
                    original,
                    "the getfield " + entityLiving.name
                        + " is not preceded by an aload, so the event local cannot be located");
            }
            // Copy the load and the exact field the class itself used; never a literal name.
            playerLoad.add(new VarInsnNode(Opcodes.ALOAD, ((VarInsnNode) eventLoad).var));
            playerLoad
                .add(new FieldInsnNode(Opcodes.GETFIELD, entityLiving.owner, entityLiving.name, entityLiving.desc));
        } else {
            return fail(
                original,
                "the getfield " + MOTION_Y_FIELD
                    + " is preceded by opcode "
                    + before.getOpcode()
                    + ", not an aload of a player local or a dup of the event's entityLiving, "
                    + "so the player cannot be located");
        }

        replaceWithHook(method, site, playerLoad);
        return new Result(
            State.PATCHED,
            write(node),
            1,
            "jump impulse " + BOOST_CONSTANT + " replaced by BootsJumpBoostHooks.jumpBoost");
    }

    private static Result fail(byte[] original, String detail) {
        return new Result(State.UNEXPECTED_SHAPE, original, 0, detail);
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

    /** Replace the boost constant with the hook call, leaving the stack as it was. */
    private static void replaceWithHook(MethodNode method, LdcInsnNode site, InsnList playerLoad) {
        InsnList hook = new InsnList();
        hook.add(playerLoad);
        hook.add(new TypeInsnNode(Opcodes.CHECKCAST, PLAYER_INTERNAL_NAME));
        hook.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK_OWNER, HOOK_NAME, HOOK_DESC, false));
        method.instructions.insertBefore(site, hook);
        method.instructions.remove(site);
    }

    /** The one {@code playerJumps(LivingJumpEvent)} method. */
    private static MethodNode findTarget(ClassNode node) {
        for (MethodNode method : node.methods) {
            if (METHOD_NAME.equals(method.name) && METHOD_DESC.equals(method.desc)) {
                return method;
            }
        }
        return null;
    }

    /** The previous instruction that is more than a label or line number. */
    private static AbstractInsnNode previousReal(AbstractInsnNode insn) {
        AbstractInsnNode cursor = insn.getPrevious();
        while (cursor != null && cursor.getOpcode() < 0) {
            cursor = cursor.getPrevious();
        }
        return cursor;
    }

    // COMPUTE_MAXS, never COMPUTE_FRAMES: no label, jump or frame is added, and the
    // stack depth at every existing label is unchanged.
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

    /** One line per instruction of {@code playerJumps}, for the fail-loud dump. */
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
        if (insn instanceof FieldInsnNode) {
            FieldInsnNode field = (FieldInsnNode) insn;
            return field.owner + "." + field.name;
        }
        if (insn instanceof TypeInsnNode) {
            return "checkcast " + ((TypeInsnNode) insn).desc;
        }
        if (insn instanceof VarInsnNode) {
            return Opcodes.ALOAD == insn.getOpcode() ? "aload_" + ((VarInsnNode) insn).var
                : String.valueOf(insn.getOpcode());
        }
        if (insn instanceof LdcInsnNode) {
            return "#" + ((LdcInsnNode) insn).cst;
        }
        return String.valueOf(insn.getOpcode());
    }
}
