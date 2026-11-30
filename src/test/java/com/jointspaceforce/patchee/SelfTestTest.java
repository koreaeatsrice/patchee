package com.jointspaceforce.patchee;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.IInventory;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.jointspaceforce.patchee.asm.FishTrapShiftClickTransformer;
import com.jointspaceforce.patchee.features.FishTrapShiftClick;
import com.jointspaceforce.patchee.features.GtppFishTrapTestSwitches;

/**
 * The GT++ fish-trap self-check, driven directly through its package-private
 * seam {@link SelfTest#gtppFishTrapHealthy(Class, Class, Class)} so both
 * outcomes are proven without a server.
 *
 * <p>
 * The fixture {@code gtPlusPlus.core.container.ContainerFishTrap} (test source
 * set only) stands in for GT++: {@code FixtureInventory} is the 15-slot trap
 * inventory and {@code NoInputSlot} is the drain-only slot type. The passing
 * case runs the real transformer over the real fixture bytes first, so the
 * check proves the hook that a server would really load.
 */
class SelfTestTest {

    private static final String TARGET = FishTrapShiftClick.TARGET_CLASS;

    private static final String FIXTURE = "gtPlusPlus/core/container/ContainerFishTrap.class";

    @BeforeEach
    void resetHook() {
        GtppFishTrapTestSwitches.resetHook();
    }

    @Test
    void passesWhenTheHookLanded() {
        byte[] patched = GtppFishTrapTestSwitches
            .enabled(() -> new FishTrapShiftClickTransformer().transform(TARGET, TARGET, fixtureBytes()));
        assertNotNull(patched);
        assertTrue(FishTrapShiftClick.applied());

        assertTrue(
            SelfTest.gtppFishTrapHealthy(
                gtPlusPlus.core.container.ContainerFishTrap.class,
                gtPlusPlus.core.container.ContainerFishTrap.FixtureInventory.class,
                gtPlusPlus.core.container.ContainerFishTrap.NoInputSlot.class));
    }

    @Test
    void failsWhenTheHookIsMissing() {
        GtppFishTrapTestSwitches.resetHook();

        assertFalse(
            SelfTest.gtppFishTrapHealthy(
                gtPlusPlus.core.container.ContainerFishTrap.class,
                gtPlusPlus.core.container.ContainerFishTrap.FixtureInventory.class,
                gtPlusPlus.core.container.ContainerFishTrap.NoInputSlot.class));
    }

    @Test
    void failsWhenTheInventoryIsNotFifteen() {
        // Install the real hook first, so the false below can only come from the
        // 14-slot inventory and not from a missing hook or a reflection crash.
        byte[] patched = GtppFishTrapTestSwitches
            .enabled(() -> new FishTrapShiftClickTransformer().transform(TARGET, TARGET, fixtureBytes()));
        assertNotNull(patched);
        assertTrue(FishTrapShiftClick.applied(), "the hook must be installed for this negative case");
        assertTrue(
            FishTrapShiftClick.declaresHook(gtPlusPlus.core.container.ContainerFishTrap.class),
            "the patched fixture bytes must carry the hook for this negative case");

        assertFalse(
            SelfTest.gtppFishTrapHealthy(
                gtPlusPlus.core.container.ContainerFishTrap.class,
                FourteenSlotInventory.class,
                gtPlusPlus.core.container.ContainerFishTrap.NoInputSlot.class),
            "14 slots must fail the size check even with the hook in place");
    }

    @Test
    void failsWhenTheSlotAcceptsInput() {
        // Install the real hook first, so the false below can only come from the
        // slot taking input and not from a missing hook or a reflection crash.
        byte[] patched = GtppFishTrapTestSwitches
            .enabled(() -> new FishTrapShiftClickTransformer().transform(TARGET, TARGET, fixtureBytes()));
        assertNotNull(patched);
        assertTrue(FishTrapShiftClick.applied(), "the hook must be installed for this negative case");
        assertTrue(
            FishTrapShiftClick.declaresHook(gtPlusPlus.core.container.ContainerFishTrap.class),
            "the patched fixture bytes must carry the hook for this negative case");

        assertFalse(
            SelfTest.gtppFishTrapHealthy(
                gtPlusPlus.core.container.ContainerFishTrap.class,
                gtPlusPlus.core.container.ContainerFishTrap.FixtureInventory.class,
                AcceptingSlot.class),
            "a slot that takes fish must fail the input check even with the hook in place");
    }

    @Test
    void failsWithoutThrowing() {
        assertFalse(SelfTest.gtppFishTrapHealthy(String.class, String.class, String.class));
    }

    /** The trap inventory with one slot too few, so the size check must fail. */
    public static final class FourteenSlotInventory implements IInventory {

        public static final int INV_SIZE = 14;

        private final ItemStack[] stacks = new ItemStack[INV_SIZE];

        /** Public so the self-check can build one by reflection from its own package. */
        public FourteenSlotInventory() {}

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

    /** A slot that takes fish, unlike GT++'s drain-only output slot. */
    public static final class AcceptingSlot extends Slot {

        public AcceptingSlot(IInventory inventory, int index, int x, int y) {
            super(inventory, index, x, y);
        }

        @Override
        public boolean isItemValid(ItemStack stack) {
            return true;
        }

        @Override
        public int getSlotStackLimit() {
            return 64;
        }
    }

    /** The compiled fixture, with the broken shift-click still in place. */
    private static byte[] fixtureBytes() {
        InputStream in = SelfTestTest.class.getClassLoader()
            .getResourceAsStream(FIXTURE);
        assertNotNull(in, "missing test classpath resource: " + FIXTURE);
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            int read;
            while ((read = in.read(buffer)) >= 0) {
                out.write(buffer, 0, read);
            }
            return out.toByteArray();
        } catch (IOException failure) {
            throw new AssertionError("could not read test classpath resource: " + FIXTURE, failure);
        } finally {
            try {
                in.close();
            } catch (IOException ignored) {
                // nothing to do
            }
        }
    }
}
