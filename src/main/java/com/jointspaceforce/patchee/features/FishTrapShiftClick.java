package com.jointspaceforce.patchee.features;

import java.io.InputStream;
import java.lang.reflect.Method;
import java.util.List;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * The GT++ fish-trap shift-click hook: what
 * {@link com.jointspaceforce.patchee.asm.FishTrapShiftClickTransformer} puts in
 * place of the broken {@code ContainerFishTrap.transferStackInSlot}.
 *
 * <p>
 * Vanilla shift-click means: move the clicked slot's stack into the other half
 * of the same container, then tell the source slot what happened —
 * {@code Container.mergeItemStack} does the moving, and the source slot gets
 * {@code putStack(null)} (or {@code onSlotChanged()} when part of the stack is
 * left) followed by {@code onPickupFromSlot}. GT++'s
 * {@code func_82846_b}/{@code transferStackInSlot} in
 * {@code gtPlusPlus.core.container.ContainerFishTrap} copies the stack, calls
 * {@code onSlotChanged}/{@code putStack} and returns {@code null} when the size
 * did not change; it never calls {@code Container.mergeItemStack} at all, so a
 * plain shift-click moves nothing out of a full trap.
 *
 * <p>
 * The trap is <b>drain-only</b>: its 15 output slots (indices 0-14, three rows
 * of five) are {@code gtPlusPlus.core.slots.SlotNoInput} with
 * {@code isItemValid} false and {@code getSlotStackLimit} 0, so nothing may
 * ever be put back into them — not even the sorter's own move hotkeys. So a
 * shift-click on a trap slot only ever drains into the player's inventory
 * (hotbar first, then main inventory), and a shift-click in the player
 * inventory never puts anything back: the trap takes no input, and 1.7.10's
 * {@code mergeItemStack} ignores the slot's {@code isItemValid} and stack
 * limit, so the hook guards the player-to-trap direction itself.
 *
 * <p>
 * The hook is static and owned by Patchee, never by GT++: GT++'s jar is not
 * touched on disk, so the fix disappears cleanly when this mod is removed. The
 * merge call is made by reflection for <b>both</b> names — {@code func_75135_a}
 * on the SRG server jar and {@code mergeItemStack} on an MCP dev jar — because
 * the method is protected and the two environments name it differently. The
 * reflection lookup is done once and cached; a lookup that fails logs one ERROR
 * and leaves the fish in the trap rather than moving them by hand.
 *
 * <p>
 * Never throws: this runs inside {@code Container.slotClick} on the server, so
 * a {@link Throwable} here must not take an inventory click down. Every failure
 * logs once and answers {@code null} — the same as "nothing was moved".
 * {@link #declaresHook(Class)} is a diagnostic helper that reads class bytes and
 * never throws either, so it is safe to call from a self-check at boot.
 */
public final class FishTrapShiftClick {

    /** The GT++ container this hook serves. */
    public static final String TARGET_CLASS = GtppFishTrap.TARGET_CLASS;

    /** {@code (EntityPlayer, int) -> ItemStack}: the method the patch replaces. */
    public static final String TRANSFER_DESC = "(Lnet/minecraft/entity/player/EntityPlayer;I)Lnet/minecraft/item/ItemStack;";

    /** The method name on the SRG server jar. */
    public static final String METHOD_NAME_SRG = "func_82846_b";

    /** The method name on an MCP dev jar. */
    public static final String METHOD_NAME_MCP = "transferStackInSlot";

    /** This class, as the JVM names it, for the injected {@code INVOKESTATIC}. */
    public static final String HOOK_OWNER = "com/jointspaceforce/patchee/features/FishTrapShiftClick";

    /** The injected method's name. */
    public static final String HOOK_NAME = "transfer";

    /** {@code (Container, EntityPlayer, int) -> ItemStack}. */
    public static final String HOOK_DESC = "(Lnet/minecraft/inventory/Container;"
        + "Lnet/minecraft/entity/player/EntityPlayer;I)Lnet/minecraft/item/ItemStack;";

    /** How many output slots the trap has (indices 0-14, five per row). */
    public static final int TRAP_SLOTS = 15;

    private static final Logger LOG = LogManager.getLogger("patchee");

    /** Vanilla's own slot-moving helper, found once and reused. */
    private static volatile Method mergeMethod;

    /** True once the lookup above has run, so a failure is not retried on every click. */
    private static volatile boolean mergeLookupDone = false;

    /** True when the transformer really rewrote the container's shift-click. */
    private static volatile boolean applied = false;

    /**
     * The bytes the transformer handed back for the trap this boot, so
     * {@link #declaresHook(Class)} can prove the hook call is really in them.
     * The class-loader resource is the untouched jar, not the rewritten class.
     */
    private static volatile byte[] patchedClassBytes;

    /** True when the transformer saw a shape it did not know and refused to touch it. */
    private static volatile boolean refused = false;

    /** Log the first hook failure only — a broken environment must not spam. */
    private static volatile boolean warned = false;

    private FishTrapShiftClick() {}

    /** True when the class-load shift-click rewrite is in place this boot. */
    public static boolean applied() {
        return applied;
    }

    /** True when the class-load rewrite was refused this boot (unknown shape). */
    public static boolean refused() {
        return refused;
    }

    /**
     * Publish that the rewrite is in place and keep the class bytes the loader was
     * given (called by the transformer), so {@link #declaresHook(Class)} can check
     * the real output instead of the untouched jar resource.
     */
    public static void markApplied(byte[] rewrittenBytes) {
        patchedClassBytes = rewrittenBytes;
        applied = true;
        refused = false;
    }

    /** Test seam: publish the applied flag without bytes. Package-private; the game never calls it. */
    static void markAppliedForTest() {
        applied = true;
        refused = false;
    }

    /** Publish that the rewrite was refused (called by the transformer). */
    public static void markRefused() {
        refused = true;
        applied = false;
        patchedClassBytes = null;
    }

    /**
     * True when the loaded container class really carries the hook call in its
     * transfer method: the class-load rewrite landed and was not undone. Reads the
     * bytes the transformer wrote, or the class-loader resource when nothing was
     * recorded, instead of building a container — GT++'s constructor needs a live
     * world.
     */
    public static boolean declaresHook(Class<?> containerClass) {
        if (containerClass == null || !TARGET_CLASS.equals(containerClass.getName())) {
            return false;
        }
        byte[] written = patchedClassBytes;
        if (written != null) {
            return carriesHook(written);
        }
        try (InputStream in = containerClass.getResourceAsStream("/" + TARGET_CLASS.replace('.', '/') + ".class")) {
            if (in == null) {
                return false;
            }
            ClassNode node = new ClassNode();
            new ClassReader(in).accept(node, 0);
            return carriesHook(node);
        } catch (Throwable ignored) {
            // Never throw from a diagnostic helper.
        }
        return false;
    }

    /** True when {@code classBytes} holds a call to the hook in the transfer method. */
    private static boolean carriesHook(byte[] classBytes) {
        try {
            ClassNode node = new ClassNode();
            new ClassReader(classBytes).accept(node, 0);
            return carriesHook(node);
        } catch (Throwable ignored) {
            // Never throw from a diagnostic helper.
            return false;
        }
    }

    /** True when the parsed class holds a call to the hook in the transfer method. */
    private static boolean carriesHook(ClassNode node) {
        // Stale bytes for another class must never answer true, even when they
        // happen to carry a same-shaped method.
        if (!TARGET_CLASS.equals(node.name.replace('/', '.'))) {
            return false;
        }
        for (MethodNode method : node.methods) {
            if (!TRANSFER_DESC.equals(method.desc)) {
                continue;
            }
            if (!METHOD_NAME_SRG.equals(method.name) && !METHOD_NAME_MCP.equals(method.name)) {
                continue;
            }
            for (AbstractInsnNode insn : method.instructions.toArray()) {
                if (insn instanceof MethodInsnNode) {
                    MethodInsnNode call = (MethodInsnNode) insn;
                    if (HOOK_OWNER.equals(call.owner) && HOOK_NAME.equals(call.name) && HOOK_DESC.equals(call.desc)) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    /**
     * Test seam: return the hook to the state a fresh boot has. Package-private
     * and called only by tests; the game never calls it.
     */
    static void resetForTest() {
        applied = false;
        refused = false;
        warned = false;
        mergeMethod = null;
        mergeLookupDone = false;
        patchedClassBytes = null;
    }

    /**
     * The injected shift-click: vanilla {@code transferStackInSlot} semantics for
     * the GT++ fish trap.
     *
     * @param container the container the click happened in
     * @param player    the player who shift-clicked
     * @param index     the slot that was shift-clicked
     * @return the stack that was moved, or {@code null} when nothing moved
     */
    public static ItemStack transfer(Container container, EntityPlayer player, int index) {
        try {
            if (container == null || !TARGET_CLASS.equals(
                container.getClass()
                    .getName())) {
                return null;
            }
            List slots = container.inventorySlots;
            if (slots == null || index < 0 || index >= slots.size()) {
                return null;
            }
            Slot slot = (Slot) slots.get(index);
            if (slot == null || !slot.getHasStack()) {
                return null;
            }
            ItemStack stack = slot.getStack();
            if (stack == null || stack.stackSize <= 0) {
                return null;
            }
            ItemStack copy = stack.copy();
            int size = slots.size();
            boolean moved;
            if (index < TRAP_SLOTS) {
                // A trap slot drains into the player half; an empty player half
                // means there is nowhere to put the fish.
                if (size <= TRAP_SLOTS) {
                    return null;
                }
                moved = merge(container, stack, TRAP_SLOTS, size, true);
            } else {
                // 1.7.10's mergeItemStack does not consult Slot.isItemValid or the slot
                // limit, so a player-to-trap merge would happily fill a SlotNoInput output
                // slot. The trap takes no input: only merge when some trap slot really
                // accepts this stack (for GT++ that is never true).
                if (!trapAccepts(container, stack)) {
                    return null;
                }
                moved = merge(container, stack, 0, TRAP_SLOTS, false);
            }
            if (!moved) {
                return null;
            }
            if (stack.stackSize == 0) {
                slot.putStack(null);
            } else {
                slot.onSlotChanged();
            }
            slot.onPickupFromSlot(player, stack);
            return copy;
        } catch (Throwable failure) {
            // Runs inside Container.slotClick: never take a click down.
            if (!warned) {
                warned = true;
                LOG.error("[GtppFishTrap] the shift-click hook failed once - the fish stay in the trap");
            }
            return null;
        }
    }

    /**
     * True when at least one trap output slot would really accept {@code stack}:
     * {@code isItemValid} true and a stack limit above zero. GT++'s SlotNoInput
     * answers false and 0, so the trap takes no input.
     */
    private static boolean trapAccepts(Container container, ItemStack stack) {
        List slots = container.inventorySlots;
        int end = Math.min(TRAP_SLOTS, slots.size());
        for (int i = 0; i < end; i++) {
            Slot slot = (Slot) slots.get(i);
            if (slot != null && slot.isItemValid(stack) && slot.getSlotStackLimit() > 0) {
                return true;
            }
        }
        return false;
    }

    /**
     * Ask vanilla to move {@code stack} inside {@code container}, the same call
     * the stock {@code transferStackInSlot} makes. A missing helper answers
     * {@code false} (nothing moved) rather than moving items by hand.
     */
    private static boolean merge(Container container, ItemStack stack, int start, int end, boolean reverse) {
        Method method = mergeMethod();
        if (method == null) {
            return false;
        }
        try {
            return Boolean.TRUE
                .equals(method.invoke(container, stack, Integer.valueOf(start), Integer.valueOf(end), reverse));
        } catch (ReflectiveOperationException | RuntimeException failure) {
            return false;
        }
    }

    /**
     * Find {@code Container.mergeItemStack} once: {@code func_75135_a} on the SRG
     * server jar, {@code mergeItemStack} on an MCP dev jar. The whole lookup runs
     * once, under a lock, and the result (found or not) is cached — a missing
     * method must not cost an exception on every click.
     */
    private static Method mergeMethod() {
        Method cached = mergeMethod;
        if (cached != null) {
            return cached;
        }
        synchronized (FishTrapShiftClick.class) {
            if (mergeLookupDone) {
                return mergeMethod;
            }
            mergeLookupDone = true;
            try {
                Method found;
                try {
                    found = Container.class
                        .getDeclaredMethod("func_75135_a", ItemStack.class, int.class, int.class, boolean.class);
                } catch (NoSuchMethodException srg) {
                    found = Container.class
                        .getDeclaredMethod("mergeItemStack", ItemStack.class, int.class, int.class, boolean.class);
                }
                found.setAccessible(true);
                mergeMethod = found;
            } catch (ReflectiveOperationException | RuntimeException failure) {
                mergeMethod = null;
                LOG.error(
                    "[GtppFishTrap] could not reach Container.mergeItemStack/func_75135_a by reflection - "
                        + "shift-click moves nothing (the fish stay in the trap)");
            }
            return mergeMethod;
        }
    }
}
