package com.jointspaceforce.patchee.features;

import java.util.ArrayList;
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
 * ({@code getCurrentArmor(2)}), resolve the NBT key for that item class through
 * {@link HoverState#hoverKeyForHierarchy(List)} and read one boolean. The class
 * walk is cached per item class in a {@link ConcurrentHashMap}, so the superclass
 * chain is visited once per item class, not once per tick.
 *
 * <p>
 * Every path is null-safe and a {@link Throwable} answers {@code false}: an
 * unreadable item is treated as "not hovering", which leaves the stock behaviour
 * in place.
 */
public final class HoverStateHooks {

    /** Answers per item class: the NBT key, or {@link #NONE} when the class is not a hover item. */
    private static final ConcurrentHashMap<Class<?>, String> KEYS = new ConcurrentHashMap<Class<?>, String>();

    /** A {@link ConcurrentHashMap} holds no nulls, so "no key" is the empty string. */
    private static final String NONE = "";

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
            ItemStack chest = player.getCurrentArmor(2);
            if (chest == null) {
                return false;
            }
            String key = keyFor(chest);
            if (NONE.equals(key)) {
                return false;
            }
            NBTTagCompound tag = chest.getTagCompound();
            return tag != null && tag.getBoolean(key);
        } catch (Throwable broken) {
            return false;
        }
    }

    /** The cached NBT key for the stack's item class, or {@link #NONE}. */
    private static String keyFor(ItemStack stack) {
        if (stack.getItem() == null) {
            return NONE;
        }
        Class<?> itemClass = stack.getItem()
            .getClass();
        String cached = KEYS.get(itemClass);
        if (cached != null) {
            return cached;
        }
        List<String> names = new ArrayList<String>();
        for (Class<?> type = itemClass; type != null && type != Object.class; type = type.getSuperclass()) {
            names.add(type.getName());
        }
        String key = HoverState.hoverKeyForHierarchy(names);
        String stored = key == null ? NONE : key;
        KEYS.put(itemClass, stored);
        return stored;
    }
}
