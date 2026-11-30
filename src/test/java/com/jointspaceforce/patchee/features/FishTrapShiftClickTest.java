package com.jointspaceforce.patchee.features;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.IInventory;
import net.minecraft.inventory.Slot;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import gtPlusPlus.core.container.ContainerFishTrap;

/**
 * The GT++ fish-trap shift-click hook, run against the test-only fixture
 * {@link ContainerFishTrap}:
 *
 * <ul>
 * <li>a trap slot drains its whole stack into the player's inventory, filling
 * the last empty player slot first (vanilla's reverse merge order);</li>
 * <li>a player slot moves nothing: every trap slot is
 * {@code NoInputSlot} (limit 0, {@code isItemValid} false), so the trap is
 * drain-only;</li>
 * <li>an empty or out-of-range click moves nothing;</li>
 * <li>a container that is not the trap is ignored;</li>
 * <li>the applied/refused flags follow the transformer's verdict.</li>
 * </ul>
 *
 * <p>
 * {@code null} is passed as the player: vanilla's {@code Slot.onPickupFromSlot}
 * does not read it, and the hook deliberately has no player null-guard (it runs
 * inside a real click, where the player is always there).
 */
class FishTrapShiftClickTest {

    /**
     * The stack under test. A plain {@link Item} rather than {@code Items.apple}:
     * vanilla's item registry is only filled by {@code Bootstrap}, which needs the
     * launchwrapper and cannot run in a plain unit test, so {@code Items.apple}
     * is null here. A bare item still behaves like one: stack size 64.
     */
    private static final Item APPLE = new Item();

    @BeforeEach
    void resetHook() {
        FishTrapShiftClick.resetForTest();
    }

    @Test
    void drainsTrapOutputIntoThePlayer() {
        FakeInventory trap = new FakeInventory(15);
        FakeInventory player = new FakeInventory(36);
        trap.setInventorySlotContents(0, new ItemStack(APPLE, 3));
        Container container = new ContainerFishTrap(trap, player);

        ItemStack moved = FishTrapShiftClick.transfer(container, null, 0);

        assertNotNull(moved);
        assertEquals(3, moved.stackSize);
        assertNull(trap.getStackInSlot(0));
        // Reverse merge order: the LAST container slot wins, which is hotbar
        // container slot 50 (player inventory index 8, the end of the hotbar).
        assertEquals(51, container.inventorySlots.size());
        Slot last = (Slot) container.inventorySlots.get(50);
        ItemStack landed = last.getStack();
        assertNotNull(landed);
        assertEquals(3, landed.stackSize);
        assertEquals(APPLE, landed.getItem());
        // ...and it really is the last player-mapped slot: main inventory 35 and
        // hotbar 0 are both still empty.
        assertNull(player.getStackInSlot(35));
        assertNull(player.getStackInSlot(0));
    }

    @Test
    void fullPlayerInventoryLeavesTheTrapAlone() {
        FakeInventory trap = new FakeInventory(15);
        FakeInventory player = new FakeInventory(36);
        for (int i = 0; i < 36; i++) {
            player.setInventorySlotContents(i, new ItemStack(APPLE, 64));
        }
        trap.setInventorySlotContents(0, new ItemStack(APPLE, 3));
        Container container = new ContainerFishTrap(trap, player);

        ItemStack moved = FishTrapShiftClick.transfer(container, null, 0);

        assertNull(moved);
        ItemStack stillInTrap = trap.getStackInSlot(0);
        assertNotNull(stillInTrap);
        assertEquals(3, stillInTrap.stackSize);
        for (int i = 0; i < 36; i++) {
            ItemStack held = player.getStackInSlot(i);
            assertNotNull(held);
            assertEquals(64, held.stackSize);
            assertEquals(APPLE, held.getItem());
        }
    }

    @Test
    void partialMergeKeepsEveryItem() {
        FakeInventory trap = new FakeInventory(15);
        FakeInventory player = new FakeInventory(36);
        // Container slot 50 maps to hotbar index 8: the first player slot a
        // reverse merge visits, and the only one with room — the other 35 are
        // full, so vanilla's merge cannot park the leftover in an empty slot.
        for (int i = 0; i < 36; i++) {
            player.setInventorySlotContents(i, new ItemStack(APPLE, i == 8 ? 60 : 64));
        }
        trap.setInventorySlotContents(0, new ItemStack(APPLE, 10));
        Container container = new ContainerFishTrap(trap, player);

        ItemStack moved = FishTrapShiftClick.transfer(container, null, 0);

        assertNotNull(moved);
        assertEquals(10, moved.stackSize);
        ItemStack leftInTrap = trap.getStackInSlot(0);
        assertNotNull(leftInTrap);
        assertEquals(6, leftInTrap.stackSize);
        ItemStack inHotbar = player.getStackInSlot(8);
        assertNotNull(inHotbar);
        assertEquals(64, inHotbar.stackSize);
        assertEquals(10, leftInTrap.stackSize + (inHotbar.stackSize - 60));
    }

    @Test
    void playerToTrapMovesNothing() {
        FakeInventory trap = new FakeInventory(15);
        FakeInventory player = new FakeInventory(36);
        player.setInventorySlotContents(9, new ItemStack(APPLE, 3));
        Container container = new ContainerFishTrap(trap, player);

        // Container slot 15 is the first player slot (player inventory 9). The
        // hook refuses the player-to-trap direction: the trap takes no input, and
        // 1.7.10's merge would otherwise fill a SlotNoInput output slot.
        ItemStack moved = FishTrapShiftClick.transfer(container, null, 15);

        assertNull(moved);
        ItemStack stillThere = player.getStackInSlot(9);
        assertNotNull(stillThere);
        assertEquals(3, stillThere.stackSize);
        for (int i = 0; i < 15; i++) {
            assertNull(trap.getStackInSlot(i));
        }
    }

    @Test
    void emptySlotReturnsNull() {
        FakeInventory trap = new FakeInventory(15);
        FakeInventory player = new FakeInventory(36);
        Container container = new ContainerFishTrap(trap, player);

        assertNull(FishTrapShiftClick.transfer(container, null, 1));
        assertNull(FishTrapShiftClick.transfer(container, null, -1));
        assertNull(FishTrapShiftClick.transfer(container, null, 999));
    }

    @Test
    void anotherContainerClassIsIgnored() {
        FakeInventory inventory = new FakeInventory(1);
        inventory.setInventorySlotContents(0, new ItemStack(APPLE, 3));
        Container other = new OtherContainer(inventory);

        assertNull(FishTrapShiftClick.transfer(other, null, 0));
        ItemStack untouched = inventory.getStackInSlot(0);
        assertNotNull(untouched);
        assertEquals(3, untouched.stackSize);
    }

    @Test
    void appliedFlag() {
        assertFalse(FishTrapShiftClick.applied());
        assertFalse(FishTrapShiftClick.refused());

        FishTrapShiftClick.markAppliedForTest();
        assertTrue(FishTrapShiftClick.applied());
        assertFalse(FishTrapShiftClick.refused());

        FishTrapShiftClick.markRefused();
        assertTrue(FishTrapShiftClick.refused());
        assertFalse(FishTrapShiftClick.applied());

        FishTrapShiftClick.resetForTest();
        assertFalse(FishTrapShiftClick.applied());
        assertFalse(FishTrapShiftClick.refused());
    }

    /** A container that is not the trap: the hook must leave it alone. */
    private static final class OtherContainer extends Container {

        OtherContainer(IInventory inventory) {
            addSlotToContainer(new Slot(inventory, 0, 8, 8));
        }

        @Override
        public boolean canInteractWith(EntityPlayer player) {
            return true;
        }
    }

    /** A plain in-memory inventory, enough for slots and vanilla's merge to work. */
    private static final class FakeInventory implements IInventory {

        private final ItemStack[] stacks;
        private String name = "fixture";

        FakeInventory(int size) {
            stacks = new ItemStack[size];
        }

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
            return name;
        }

        @Override
        public boolean hasCustomInventoryName() {
            return false;
        }
    }
}
