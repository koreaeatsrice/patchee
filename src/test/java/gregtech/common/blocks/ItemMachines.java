package gregtech.common.blocks;

import net.minecraft.item.Item;

/**
 * Test stand-in for GregTech's machine ItemBlock.
 *
 * <p>
 * The Super Tank fix recognises a carried tank or chest by the item class name
 * ({@code gregtech.common.blocks.ItemMachines}) and its damage meta, so the unit
 * tests need a class with exactly that name. GregTech is not on the test
 * classpath; this stub stands in for it and never ships.
 */
public class ItemMachines extends Item {
}
