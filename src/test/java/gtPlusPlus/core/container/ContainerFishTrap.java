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
 * did not change — it never moves anything, which is the bug under test.</li>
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
     * GT++'s broken shift-click, kept as-is: it never merges the stack into the
     * other half of the container, so a shift-click moves nothing.
     */
    @Override
    public ItemStack transferStackInSlot(EntityPlayer player, int index) {
        ItemStack copy = null;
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
}
