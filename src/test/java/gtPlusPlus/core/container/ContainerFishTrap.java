package gtPlusPlus.core.container;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.IInventory;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;

/**
 * TEST FIXTURE ONLY — not shipped code.
 *
 * <p>
 * A stand-in for GT++'s {@code gtPlusPlus.core.container.ContainerFishTrap}. The
 * real GT++ classes are {@code compileOnly} and never reach the test classpath,
 * so this copy lives in the test source set only and exists so the shift-click
 * transformer and hook can be tested against a container with the trap's real
 * shape:
 *
 * <ul>
 * <li>15 output slots (indices 0-14, three rows of five) backed by
 * {@link NoInputSlot}, which mimics {@code gtPlusPlus.core.slots.SlotNoInput}
 * ({@code isItemValid} false, {@code getSlotStackLimit} 0), so the trap is
 * drain-only;</li>
 * <li>27 main-inventory slots (indices 15-41) mapping player inventory slots
 * 9-35, then 9 hotbar slots (indices 42-50) mapping player inventory slots
 * 0-8;</li>
 * <li>the same broken {@code transferStackInSlot} body GT++ ships: it copies the
 * clicked stack, marks the slot changed and returns {@code null} when the size
 * did not change — it never moves anything, which is the bug under test;</li>
 * <li>that body inside a {@code try}/{@code catch}, with a {@code @Marker} and
 * a {@code @MarkerClass} type annotation on the return type and on two local
 * variables' types, so the compiled method carries a try/catch block, an
 * exception-handler frame, local variables, runtime-visible and runtime-invisible
 * type annotations at both {@code METHOD_RETURN} and {@code LOCAL_VARIABLE} —
 * every shape the transformer must clear;</li>
 * <li>{@link FixtureInventory}, a 15-slot inventory with {@code INV_SIZE}, so
 * the real self-check can run against it without GT++ on the classpath.</li>
 * </ul>
 *
 * <p>
 * The broken body is kept on purpose: it carries branches and stack-map frames,
 * so the transformer is exercised on bytes shaped like the real thing. Do not
 * "fix" it here — the fix belongs to the transformer.
 */
public class ContainerFishTrap extends Container {

    /** For tests that only need an instance to attach slots to. */
    public ContainerFishTrap() {
        super();
    }

    /** The trap layout: 15 no-input output slots, then the player's main inventory and hotbar. */
    public ContainerFishTrap(IInventory trapInventory, IInventory playerInventory) {
        super();
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 5; col++) {
                addSlotToContainer(new NoInputSlot(trapInventory, row * 5 + col, 44 + col * 18, 15 + row * 18));
            }
        }
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlotToContainer(new Slot(playerInventory, col + row * 9 + 9, 8 + col * 18, 84 + row * 18));
            }
        }
        for (int col = 0; col < 9; col++) {
            addSlotToContainer(new Slot(playerInventory, col, 8 + col * 18, 142));
        }
    }

    @Override
    public boolean canInteractWith(EntityPlayer player) {
        return true;
    }

    /**
     * GT++'s broken shift-click, kept as-is in behaviour: it never merges the
     * stack into the other half of the container, so a shift-click moves nothing.
     *
     * <p>
     * The slot lookup sits in a {@code try}/{@code catch} and the return type
     * carries {@link Marker} and {@link MarkerClass}, while two locals' types
     * carry one each, so the compiled method really holds a try/catch block, an
     * exception-handler frame, local variables, and runtime-visible and
     * runtime-invisible type annotations at both {@code METHOD_RETURN} and
     * {@code LOCAL_VARIABLE} — the shapes the transformer must clear when it
     * replaces the body. Nothing is thrown on the normal path and the two
     * strings are never empty, so the early return is dead and the behaviour is
     * the same as GT++'s.
     */
    @Override
    public @Marker @MarkerClass ItemStack transferStackInSlot(EntityPlayer player, int index) {
        ItemStack copy = null;
        try {
            @Marker
            String visibleLocal = "patchee";
            @MarkerClass
            String hiddenLocal = "patchee";
            if (visibleLocal.isEmpty() && hiddenLocal.isEmpty()) {
                return null;
            }
            Slot slot = (Slot) inventorySlots.get(index);
            if (slot != null && slot.getHasStack()) {
                ItemStack stack = slot.getStack();
                copy = stack.copy();
                if (stack.stackSize == 0) {
                    slot.putStack(null);
                } else {
                    slot.onSlotChanged();
                }
                if (stack.stackSize == copy.stackSize) {
                    return null;
                }
                slot.onPickupFromSlot(player, stack);
            }
        } catch (RuntimeException ignored) {
            return null;
        }
        return copy;
    }

    /** Mimics {@code gtPlusPlus.core.slots.SlotNoInput}: takes nothing, holds nothing. */
    public static final class NoInputSlot extends Slot {

        public NoInputSlot(IInventory inventory, int index, int x, int y) {
            super(inventory, index, x, y);
        }

        @Override
        public boolean isItemValid(ItemStack stack) {
            return false;
        }

        @Override
        public int getSlotStackLimit() {
            return 0;
        }
    }

    /**
     * Mimics {@code gtPlusPlus.core.inventories.InventoryFishTrap}: a plain
     * 15-slot inventory with {@code INV_SIZE}, so the real self-check can run
     * against it without GT++ on the test classpath.
     */
    public static final class FixtureInventory implements IInventory {

        /** The trap's output slot count, as GT++ declares it. */
        public static final int INV_SIZE = 15;

        private final ItemStack[] stacks = new ItemStack[INV_SIZE];

        @Override
        public int getSizeInventory() {
            return stacks.length;
        }

        @Override
        public ItemStack getStackInSlot(int index) {
            return stacks[index];
        }

        @Override
        public ItemStack decrStackSize(int index, int count) {
            ItemStack stack = stacks[index];
            if (stack == null) {
                return null;
            }
            if (stack.stackSize <= count) {
                stacks[index] = null;
                return stack;
            }
            ItemStack split = stack.splitStack(count);
            if (stack.stackSize == 0) {
                stacks[index] = null;
            }
            return split;
        }

        @Override
        public ItemStack getStackInSlotOnClosing(int index) {
            return null;
        }

        @Override
        public void setInventorySlotContents(int index, ItemStack stack) {
            stacks[index] = stack;
        }

        @Override
        public int getInventoryStackLimit() {
            return 64;
        }

        @Override
        public void markDirty() {
            // no-op: nothing to persist in a fixture
        }

        @Override
        public boolean isUseableByPlayer(EntityPlayer player) {
            return true;
        }

        @Override
        public void openInventory() {
            // no-op
        }

        @Override
        public void closeInventory() {
            // no-op
        }

        @Override
        public boolean isItemValidForSlot(int index, ItemStack stack) {
            return true;
        }

        @Override
        public String getInventoryName() {
            return "fixture";
        }

        @Override
        public boolean hasCustomInventoryName() {
            return false;
        }
    }
}
