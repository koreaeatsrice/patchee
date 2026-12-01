package com.jointspaceforce.patchee.features;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;

/**
 * The one method the two injected hooks call: is the player's chest slot holding a
 * chestplate with hover mode switched on.
 *
 * <p>
 * It runs inside the entity tick, so it does nothing but read the chest slot
 * ({@code getCurrentArmor(CHEST_SLOT)}, index 2 of {@code inventory.armorInventory}), collect
 * that item's class names and hand them to
 * {@link HoverState#active(List, java.util.function.Predicate)} with a reader for the item's
 * NBT tag. The decision itself lives in {@link HoverState}, so it is unit-tested without a
 * game. The class walk is cached per item class in a {@link ConcurrentHashMap}, so the
 * superclass chain is visited once per item class, not once per tick.
 *
 * <p>
 * Every path is null-safe and a {@link Throwable} answers {@code false}: an unreadable item is
 * treated as "not hovering", which leaves the stock behaviour in place.
 */
public final class HoverStateHooks {

    /**
     * The chest slot in 1.7.10 {@code EntityPlayer.getCurrentArmor(int)}, which reads
     * {@code inventory.armorInventory[index]}: 0 boots, 1 leggings, 2 chestplate, 3 helmet.
     */
    public static final int CHEST_SLOT = 2;

    /** Answers per item class: the class names in walk order, the item class first. */
    private static final ConcurrentHashMap<Class<?>, List<String>> HIERARCHIES = new ConcurrentHashMap<Class<?>, List<String>>();

    private HoverStateHooks() {}

    /**
     * True when the chest slot holds an item this patch knows and its NBT carries
     * its hover key set to true. An absent key reads as {@code false}.
     */
    public static boolean isActive(EntityPlayer player) {
        try {
            if (player == null) {
                return false;
            }
            ItemStack chest = player.getCurrentArmor(CHEST_SLOT);
            if (chest == null) {
                return false;
            }
            NBTTagCompound tag = chest.getTagCompound();
            if (tag == null) {
                return false;
            }
            return HoverState.active(classHierarchy(chest), key -> tag.getBoolean(key));
        } catch (Throwable broken) {
            return false;
        }
    }

    /** The stack's item class and its superclasses, in walk order, cached per item class. */
    private static List<String> classHierarchy(ItemStack stack) {
        if (stack.getItem() == null) {
            return Collections.emptyList();
        }
        Class<?> itemClass = stack.getItem()
            .getClass();
        List<String> cached = HIERARCHIES.get(itemClass);
        if (cached != null) {
            return cached;
        }
        List<String> names = new ArrayList<String>();
        for (Class<?> type = itemClass; type != null && type != Object.class; type = type.getSuperclass()) {
            names.add(type.getName());
        }
        List<String> stored = Collections.unmodifiableList(names);
        HIERARCHIES.put(itemClass, stored);
        return stored;
    }
}
