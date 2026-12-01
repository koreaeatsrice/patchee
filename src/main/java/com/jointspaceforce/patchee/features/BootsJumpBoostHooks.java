package com.jointspaceforce.patchee.features;

import net.minecraft.entity.player.EntityPlayer;

/**
 * The one method Thaumcraft's patched {@code EventHandlerEntity.playerJumps} calls.
 *
 * <p>
 * It replaces the {@code ldc2_w 0.2750000059604645d} in that method, so it is asked
 * for the impulse on every player jump. It does nothing but ask
 * {@link HoverStateHooks#isActive(EntityPlayer)} and answer the pure decision in
 * {@link BootsJumpBoost#boost(boolean)}.
 *
 * <p>
 * Null-safe; a {@link Throwable} answers {@value BootsJumpBoost#STOCK_BOOST}, which
 * leaves Thaumcraft's own boost in place.
 */
public final class BootsJumpBoostHooks {

    private BootsJumpBoostHooks() {}

    /** The injected entry point: the jump impulse to add, 0.0 while hover mode is on. */
    public static double jumpBoost(EntityPlayer player) {
        try {
            return BootsJumpBoost.boost(player != null && HoverStateHooks.isActive(player));
        } catch (Throwable broken) {
            return BootsJumpBoost.STOCK_BOOST;
        }
    }
}
