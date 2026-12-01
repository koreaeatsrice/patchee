package com.jointspaceforce.patchee.features;

import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;

/**
 * The one method Galacticraft's patched {@code WorldUtil.getGravityForEntity}
 * calls.
 *
 * <p>
 * The injection sits <b>inside</b> the {@code instanceof IGalacticraftWorldProvider}
 * branch of that method, after its {@code ifeq}. The Overworld, the Nether and the
 * End take the {@code ifeq} and return {@value FlightGravity#STOCK_GRAVITY} without
 * ever reaching this method, so those three dimensions are unchanged by
 * construction.
 *
 * <p>
 * It answers true only when the entity is a player, is off the ground, and has
 * flight engaged: hover mode on in the chest slot, or creative flight. The patched
 * method then subtracts the Overworld pull {@value FlightGravity#STOCK_GRAVITY}
 * instead of the planet pull, which is the same double the stock path subtracts in
 * that tick. Null-safe, and a {@link Throwable} answers {@code false}, which leaves
 * the planet pull in place.
 */
public final class FlightGravityHooks {

    private FlightGravityHooks() {}

    /** The injected entry point: true when {@code entity} takes the Overworld pull instead. */
    public static boolean overworldPull(Entity entity) {
        try {
            if (!(entity instanceof EntityPlayer)) {
                return false;
            }
            EntityPlayer player = (EntityPlayer) entity;
            return FlightGravity
                .replacesFor(player.onGround, HoverStateHooks.isActive(player), player.capabilities.isFlying);
        } catch (Throwable broken) {
            return false;
        }
    }
}
