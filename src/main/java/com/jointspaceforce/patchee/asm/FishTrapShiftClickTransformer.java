package com.jointspaceforce.patchee.asm;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.launchwrapper.IClassTransformer;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

import com.jointspaceforce.patchee.features.FishTrapShiftClick;
import com.jointspaceforce.patchee.features.GtppFishTrap;
import com.jointspaceforce.patchee.features.GtppFishTrapSettings;

/**
 * Rewrites GT++'s fish-trap shift-click as {@code ContainerFishTrap} loads.
 *
 * <p>
 * In {@code gtPlusPlus.core.container.ContainerFishTrap},
 * {@code func_82846_b}/{@code transferStackInSlot}
 * ({@code (EntityPlayer, int) -> ItemStack}) is a stub: it copies the clicked
 * slot's stack, calls {@code onSlotChanged}/{@code putStack} and returns
 * {@code null} when the size did not change. It never calls
 * {@code Container.mergeItemStack}, so a plain shift-click moves nothing. The
 * whole body is therefore replaced — not redirected, not wrapped — with three
 * loads and one call to {@link FishTrapShiftClick#transfer}: the container
 * ({@code aload 0}), the player ({@code aload 1}) and the slot index
 * ({@code iload 2}). The new body is straight-line and branch-free, so it needs
 * no stack-map frame.
 *
 * <p>
 * The slot layout is fixed in the trap: 15 output slots (indices 0-14, three
 * rows of five, {@code x = 44 + col * 18}, {@code y = 15 + row * 18}), then the
 * player's main inventory (15-41), then the hotbar (42-50). Every output slot is
 * a {@code gtPlusPlus.core.slots.SlotNoInput} with {@code isItemValid} false and
 * {@code getSlotStackLimit} 0, so the trap is drain-only and the hook never
 * fills it.
 *
 * <p>
 * The method is matched by descriptor plus name, and both names are accepted:
 * {@code func_82846_b} on the SRG server jar and {@code transferStackInSlot} on
 * an MCP dev jar. Exactly one method must match; anything else is refused.
 *
 * <p>
 * The hook is a static method Patchee owns, so GT++'s jar is never touched on
 * disk. The switches are read while the class loads, before Forge's config
 * exists, so {@link GtppFishTrapSettings} parses {@code config/patchee.cfg}
 * itself and seeds {@link GtppFishTrap}; Patchee's own pipeline publishes the
 * authoritative values at postInit. Every failure mode is soft and loud: a class
 * that is not the trap is skipped immediately, a trap whose shape is not
 * recognised is reported at ERROR with the instruction dump and handed back
 * untouched, and any unexpected {@link Throwable} returns the original bytes.
 * This runs inside the class loader, where throwing would take the game down, so
 * it never throws.
 */
public class FishTrapShiftClickTransformer implements IClassTransformer {

    private static final Logger LOG = LogManager.getLogger("patchee");

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        // Runs for every class the loader sees: the name check comes first.
        if (basicClass == null) {
            return null;
        }
        if (!isTarget(transformedName) && !isTarget(name)) {
            return basicClass;
        }
        try {
            return patch(transformedName != null ? transformedName : name, basicClass);
        } catch (Throwable unexpected) {
            try {
                LOG.error(
                    "[GtppFishTrap] unexpected failure while patching gtPlusPlus.core.container.ContainerFishTrap - "
                        + "GT++'s fish trap left exactly as it ships",
                    unexpected);
            } catch (Throwable ignored) {
                // logging must not be the reason a class fails to load
            }
            return basicClass;
        }
    }

    private static boolean isTarget(String className) {
        return GtppFishTrap.TARGET_CLASS.equals(className);
    }

    private byte[] patch(String className, byte[] original) {
        GtppFishTrapSettings settings = GtppFishTrapSettings.current();
        String source = settings.fromFile() ? settings.path()
            : "the built-in defaults (" + settings.path() + " not read)";
        if (!settings.masterEnabled()) {
            LOG.info(
                "[GtppFishTrap] the master switch is off in {} - GT++'s fish trap left exactly as it ships",
                source);
            return original;
        }
        if (!settings.enabled()) {
            LOG.info("[GtppFishTrap] switched off in {} - GT++'s fish trap left exactly as it ships", source);
            return original;
        }
        GtppFishTrap.seed(settings.masterEnabled(), settings.enabled());

        Result result = apply(original);
        switch (result.state()) {
            case PATCHED:
                // Publish the real outcome before the log line, so the feature's
                // armed gate reflects the rewrite and not a bare class presence.
                // The bytes go too: the self-check proves the hook from them.
                FishTrapShiftClick.markApplied(result.bytes());
                LOG.info(
                    "[GtppFishTrap] patched {} - plain shift-click drains caught fish into the player's inventory "
                        + "({}; switches from {})",
                    className,
                    result.methodName(),
                    source);
                return result.bytes();
            case ALREADY_PATCHED:
                FishTrapShiftClick.markApplied(original);
                LOG.info(
                    "[GtppFishTrap] {} already carries this patch - nothing to do (switches from {})",
                    className,
                    source);
                return original;
            default:
                FishTrapShiftClick.markRefused();
                LOG.error(
                    "[GtppFishTrap] {} does not have the shape this patch knows - GT++'s fish trap left exactly as "
                        + "it ships ({}). Expected exactly one func_82846_b or transferStackInSlot{}",
                    className,
                    result.detail(),
                    FishTrapShiftClick.TRANSFER_DESC);
                LOG.error("[GtppFishTrap] observed shape: {}", dump(original));
                return original;
        }
    }

    /** What one class looked like and what was done to it. */
    private enum State {

        /** The body was replaced; {@link Result#bytes()} is the patched class. */
        PATCHED,

        /** The class already carries the exact rewritten body; bytes are unchanged. */
        ALREADY_PATCHED,

        /** The class is not the shape this patch knows; bytes are unchanged. */
        UNEXPECTED_SHAPE
    }

    /** The outcome of one {@link #apply} call. */
    private static final class Result {

        private final State state;
        private final byte[] bytes;
        private final String methodName;
        private final String detail;

        Result(State state, byte[] bytes, String methodName, String detail) {
            this.state = state;
            this.bytes = bytes;
            this.methodName = methodName;
            this.detail = detail;
        }

        State state() {
            return state;
        }

        /** The class bytes to hand back to the loader (never null). */
        byte[] bytes() {
            return bytes;
        }

        /** The transfer method's name as the jar spells it; empty unless patched. */
        String methodName() {
            return methodName;
        }

        /** What went wrong, in one line, or the found name when nothing did. */
        String detail() {
            return detail;
        }

        static Result unexpected(String detail, byte[] original) {
            return new Result(State.UNEXPECTED_SHAPE, original, "", detail);
        }
    }

    /**
     * Replace the broken {@code transferStackInSlot} body with the hook call.
     *
     * @param original the class bytes as the loader sees them
     */
    private static Result apply(byte[] original) {
        if (original == null || original.length == 0) {
            return Result.unexpected("the class bytes are empty", original);
        }
        ClassNode node;
        try {
            node = read(original);
        } catch (RuntimeException unreadable) {
            return Result.unexpected("the class bytes could not be read: " + unreadable, original);
        }

        MethodNode transfer = null;
        int found = 0;
        for (MethodNode method : node.methods) {
            if (FishTrapShiftClick.TRANSFER_DESC.equals(method.desc) && isTransferName(method.name)) {
                transfer = method;
                found++;
            }
        }
        if (found != 1) {
            return Result.unexpected(
                "found " + found + " method(s) carrying this descriptor and name, expected exactly 1",
                original);
        }
        if (isRewritten(transfer)) {
            return new Result(State.ALREADY_PATCHED, original, transfer.name, transfer.name);
        }

        // The stock body is a no-op stub, so it is thrown away whole: no
        // instruction of it can be kept without keeping the bug.
        transfer.instructions.clear();
        if (transfer.tryCatchBlocks != null) {
            transfer.tryCatchBlocks.clear();
        }
        transfer.localVariables = null;
        transfer.visibleLocalVariableAnnotations = null;
        transfer.invisibleLocalVariableAnnotations = null;
        transfer.visibleTypeAnnotations = null;
        transfer.invisibleTypeAnnotations = null;
        // Belt-and-braces: ClassReader drops unknown method attributes without prototypes, so this cannot be reached.
        transfer.attrs = null;

        InsnList body = transfer.instructions;
        body.add(new VarInsnNode(Opcodes.ALOAD, 0));
        body.add(new VarInsnNode(Opcodes.ALOAD, 1));
        body.add(new VarInsnNode(Opcodes.ILOAD, 2));
        body.add(
            new MethodInsnNode(
                Opcodes.INVOKESTATIC,
                FishTrapShiftClick.HOOK_OWNER,
                FishTrapShiftClick.HOOK_NAME,
                FishTrapShiftClick.HOOK_DESC,
                false));
        body.add(new InsnNode(Opcodes.ARETURN));
        transfer.maxStack = 3;
        transfer.maxLocals = 3;

        // COMPUTE_MAXS, never COMPUTE_FRAMES: the new body is straight-line and
        // has no branches, so it needs no frame, and every other method is
        // re-emitted unchanged with the frames it came in with.
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        node.accept(writer);
        return new Result(State.PATCHED, writer.toByteArray(), transfer.name, transfer.name);
    }

    private static boolean isTransferName(String methodName) {
        return FishTrapShiftClick.METHOD_NAME_SRG.equals(methodName)
            || FishTrapShiftClick.METHOD_NAME_MCP.equals(methodName);
    }

    /**
     * True only when the method already holds the exact body this patch writes:
     * five real instructions in order ({@code ALOAD 0}, {@code ALOAD 1},
     * {@code ILOAD 2}, the hook call, {@code ARETURN}), with no try/catch block
     * and no local variable table. A method that calls the hook and does anything
     * else is not this body; it is rewritten whole, which is correct.
     */
    private static boolean isRewritten(MethodNode method) {
        if (!isEmpty(method.tryCatchBlocks) || !isEmpty(method.localVariables)) {
            return false;
        }
        List<AbstractInsnNode> real = new ArrayList<AbstractInsnNode>();
        for (AbstractInsnNode insn : method.instructions.toArray()) {
            if (insn.getOpcode() >= 0) {
                // Labels, line numbers and frames are not real instructions.
                real.add(insn);
            }
        }
        if (real.size() != 5) {
            return false;
        }
        return isLoad(real.get(0), Opcodes.ALOAD, 0) && isLoad(real.get(1), Opcodes.ALOAD, 1)
            && isLoad(real.get(2), Opcodes.ILOAD, 2)
            && isHookCall(real.get(3))
            && real.get(4)
                .getOpcode() == Opcodes.ARETURN;
    }

    /** True when {@code insn} is a load of {@code var} with {@code opcode}. */
    private static boolean isLoad(AbstractInsnNode insn, int opcode, int var) {
        return insn.getOpcode() == opcode && insn instanceof VarInsnNode && ((VarInsnNode) insn).var == var;
    }

    /** True when {@code insn} is the static call to {@link FishTrapShiftClick#transfer}. */
    private static boolean isHookCall(AbstractInsnNode insn) {
        if (!(insn instanceof MethodInsnNode)) {
            return false;
        }
        MethodInsnNode call = (MethodInsnNode) insn;
        return FishTrapShiftClick.HOOK_OWNER.equals(call.owner) && FishTrapShiftClick.HOOK_NAME.equals(call.name)
            && FishTrapShiftClick.HOOK_DESC.equals(call.desc);
    }

    /** True when the list is absent or holds nothing. */
    private static boolean isEmpty(List<?> list) {
        return list == null || list.isEmpty();
    }

    /** One line per instruction of each method, for the fail-loud dump. */
    public static String dump(byte[] bytes) {
        try {
            ClassNode node = read(bytes);
            StringBuilder text = new StringBuilder();
            for (MethodNode method : node.methods) {
                text.append(method.name)
                    .append(method.desc)
                    .append(": ");
                for (AbstractInsnNode insn : method.instructions.toArray()) {
                    if (insn.getOpcode() < 0) {
                        continue;
                    }
                    text.append(opcodeText(insn))
                        .append(' ');
                }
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
        return String.valueOf(insn.getOpcode());
    }

    private static ClassNode read(byte[] bytes) {
        ClassNode node = new ClassNode();
        // Expanded frames so the cleared method's stale frame nodes cannot be
        // written back; every other method keeps its frames as they were.
        new ClassReader(bytes).accept(node, ClassReader.EXPAND_FRAMES);
        return node;
    }
}
