package com.jointspaceforce.patchee.features;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import net.minecraft.block.Block;
import net.minecraft.entity.Entity;
import net.minecraft.init.Blocks;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import cpw.mods.fml.common.Loader;

/**
 * The only class that touches Hardcore Ender Expansion, and it does so purely
 * through reflection so Patchee compiles with no HEE dependency.
 *
 * <p>
 * The reset is deliberately small: it clears the saved exit-portal footprint,
 * rebuilds the crystals on the bedrock anchors the world generator left behind,
 * resets {@code DragonSavefile} and spawns one fresh dragon at 0 128 0. It
 * never deletes chunks, region files or the dimension. Every lookup failure is
 * reported as an {@link IllegalStateException} with a clear message; nothing is
 * swallowed.
 */
public final class HeeEndFightBackend implements EndFightResetBackend {

    private static final String DRAGON = "chylex.hee.entity.boss.EntityBossDragon";
    private static final String CRYSTAL = "chylex.hee.entity.block.EntityBlockEnderCrystal";
    private static final String SAVEFILE = "chylex.hee.system.savedata.types.DragonSavefile";
    private static final String DATA = "chylex.hee.system.savedata.WorldDataHandler";
    private static final String HEE_MODID = "HardcoreEnderExpansion";

    private static final int ANCHOR_RADIUS = 120;
    private static final int ANCHOR_MIN_Y = 70;
    private static final int ANCHOR_MAX_Y = 110;
    /** Crystal anchors within 4 blocks of the egg belong to the exit portal, whose own disc is only 3.5. */
    private static final int PORTAL_CLEAR_RADIUS_SQ = 16;
    /**
     * Portal size 4 means a 9x9 footprint around the centre; the disc radius is 3.5 (distSq <= 12.25); the scan box is
     * 4.
     */
    private static final int PORTAL_SCAN_RADIUS = 4;
    private static final int[][] TORCH_OFFSETS = { { 1, 0 }, { -1, 0 }, { 0, 1 }, { 0, -1 } };

    private static final Logger LOG = LogManager.getLogger("EndFightReset");

    @Override
    public boolean heePresent() {
        return Loader.isModLoaded(HEE_MODID) && classPresent(DRAGON);
    }

    @Override
    public boolean dragonAlive() {
        WorldServer world = dim1();
        if (world == null) {
            return false;
        }
        // Chunk 0,0 owns the spawn; loading it makes the dragon's presence real.
        world.getChunkFromChunkCoords(0, 0);
        for (Entity entity : world.loadedEntityList) {
            if (entity != null && entity.getClass()
                .getName()
                .equals(DRAGON) && !entity.isDead) {
                return true;
            }
        }
        return false;
    }

    @Override
    public EndFightReset.Report reset() throws Exception {
        WorldServer world = dim1();
        if (world == null) {
            throw new IllegalStateException("there is no DIM1 (the End) on this server");
        }

        Class<?> saveClass = mustClass(SAVEFILE, "HEE's DragonSavefile");
        Class<?> dataClass = mustClass(DATA, "HEE's WorldDataHandler");
        Class<?> dragonClass = mustClass(DRAGON, "HEE's EntityBossDragon");

        Object save = dragonSave(dataClass, saveClass);
        int[] egg = portalEgg(saveClass, save);

        // Scan first: an empty anchor list must abort before ANY block or entity changes.
        List<int[]> anchors = scanAnchors(world, egg[0], egg[2]);
        if (anchors.isEmpty()) {
            throw new IllegalStateException("no crystal anchors found in DIM1");
        }
        LOG.info("[EndFightReset] found {} crystal anchor(s) around egg {}", anchors.size(), egg[1]);

        int portalBlocks = clearPortal(world, egg[0], egg[1], egg[2]);

        // Crystal keys first: rebuildCrystals() calls addCrystal() for every new
        // crystal, and resetCrystals() clears the whole map, so it must run
        // before the rebuild or the fresh keys would be wiped straight away.
        invoke(saveClass, save, "resetCrystals");
        int crystals = rebuildCrystals(world, saveClass, save, anchors);

        // Order matters: then the temple/End flags, then mark a death and
        // un-dead the dragon so HEE treats this as a new fight.
        invoke(saveClass, save, "resetPlayersInTemple");
        invokeWith(saveClass, save, "setDestroyEnd", new Class<?>[] { boolean.class }, Boolean.FALSE);
        invokeWith(saveClass, save, "setPreventTempleDestruction", new Class<?>[] { boolean.class }, Boolean.FALSE);
        invoke(saveClass, save, "addDragonDeath");
        invokeWith(saveClass, save, "setDragonDead", new Class<?>[] { boolean.class }, Boolean.FALSE);
        invokeWith(saveClass, save, "setLastDragonChunk", new Class<?>[] { int.class, int.class }, 0, 0);

        world.getChunkFromChunkCoords(0, 0);
        Entity dragon;
        try {
            Constructor<?> constructor = dragonClass.getConstructor(World.class);
            dragon = (Entity) constructor.newInstance(world);
        } catch (ReflectiveOperationException broken) {
            throw new IllegalStateException("could not create HEE's dragon: " + broken, broken);
        }
        dragon.setLocationAndAngles(0D, 128D, 0D, world.rand.nextFloat() * 360F, 0F);
        boolean spawned = world.spawnEntityInWorld(dragon);
        if (!spawned) {
            throw new IllegalStateException("DIM1 refused the new dragon entity");
        }

        invoke(dataClass, null, "forceSave");

        LOG.info(
            "[EndFightReset] rebuilt {} crystal(s), cleared {} portal block(s), spawned a dragon at 0 128 0",
            crystals,
            portalBlocks);
        return new EndFightReset.Report(crystals, portalBlocks, true);
    }

    // ---- saved state -------------------------------------------------------

    private static Object dragonSave(Class<?> dataClass, Class<?> saveClass) {
        try {
            Object save = dataClass.getMethod("get", Class.class)
                .invoke(null, saveClass);
            if (save == null) {
                throw new IllegalStateException("HEE returned no DragonSavefile for DIM1");
            }
            return save;
        } catch (ReflectiveOperationException broken) {
            throw new IllegalStateException("could not read HEE's dragon save file: " + broken, broken);
        }
    }

    /** The saved egg position; HEE's own default of 0 100 0 means "no portal exists". */
    private static int[] portalEgg(Class<?> saveClass, Object save) {
        try {
            Object egg = saveClass.getMethod("getPortalEggLocation")
                .invoke(save);
            if (egg == null) {
                return new int[] { 0, 100, 0 };
            }
            Class<?> eggClass = egg.getClass();
            return new int[] { eggClass.getField("x")
                .getInt(egg),
                eggClass.getField("y")
                    .getInt(egg),
                eggClass.getField("z")
                    .getInt(egg) };
        } catch (ReflectiveOperationException broken) {
            throw new IllegalStateException("could not read HEE's saved portal egg position: " + broken, broken);
        }
    }

    // ---- portal ------------------------------------------------------------

    private static int clearPortal(WorldServer world, int eggX, int eggY, int eggZ) {
        if (!EndFightReset.plausiblePortalEggY(eggY)) {
            return 0;
        }
        int bottomY = eggY - 4;
        if (!isPortalPresent(world, eggX, bottomY, eggZ)) {
            // No footprint: change nothing, not even one block.
            return 0;
        }
        int removed = 0;
        for (int dx = -PORTAL_SCAN_RADIUS; dx <= PORTAL_SCAN_RADIUS; dx++) {
            for (int dz = -PORTAL_SCAN_RADIUS; dz <= PORTAL_SCAN_RADIUS; dz++) {
                int x = eggX + dx;
                int z = eggZ + dz;
                boolean plug = EndFightReset.insidePortalPlug(dx, dz);
                if (plug && removeIf(world, x, bottomY - 1, z, Blocks.bedrock)) {
                    removed++;
                }
                if (plug) {
                    if (removeIf(world, x, bottomY, z, Blocks.end_portal)) {
                        removed++;
                    }
                } else if (EndFightReset.insidePortalDisc(dx, dz) && removeIf(world, x, bottomY, z, Blocks.bedrock)) {
                    removed++;
                }
            }
        }
        for (int y = bottomY; y <= bottomY + 3; y++) {
            if (removeIf(world, eggX, y, eggZ, Blocks.bedrock)) {
                removed++;
            }
        }
        for (int[] offset : TORCH_OFFSETS) {
            if (removeIf(world, eggX + offset[0], bottomY + 2, eggZ + offset[1], Blocks.torch)) {
                removed++;
            }
        }
        if (removeIf(world, eggX, eggY, eggZ, Blocks.dragon_egg)) {
            removed++;
        }
        return removed;
    }

    /** True when any part of the saved portal footprint is still there. */
    private static boolean isPortalPresent(World world, int eggX, int bottomY, int eggZ) {
        for (int dx = -PORTAL_SCAN_RADIUS; dx <= PORTAL_SCAN_RADIUS; dx++) {
            for (int dz = -PORTAL_SCAN_RADIUS; dz <= PORTAL_SCAN_RADIUS; dz++) {
                int x = eggX + dx;
                int z = eggZ + dz;
                boolean plug = EndFightReset.insidePortalPlug(dx, dz);
                if (plug && world.getBlock(x, bottomY - 1, z) == Blocks.bedrock) {
                    return true;
                }
                Block at = world.getBlock(x, bottomY, z);
                if (plug && at == Blocks.end_portal) {
                    return true;
                }
                if (!plug && EndFightReset.insidePortalDisc(dx, dz) && at == Blocks.bedrock) {
                    return true;
                }
            }
        }
        for (int y = bottomY; y <= bottomY + 3; y++) {
            if (world.getBlock(eggX, y, eggZ) == Blocks.bedrock) {
                return true;
            }
        }
        for (int[] offset : TORCH_OFFSETS) {
            if (world.getBlock(eggX + offset[0], bottomY + 2, eggZ + offset[1]) == Blocks.torch) {
                return true;
            }
        }
        return world.getBlock(eggX, bottomY + 4, eggZ) == Blocks.dragon_egg;
    }

    // ---- crystals ----------------------------------------------------------

    /**
     * Bedrock left on top of each obsidian spike marks where a crystal belongs.
     * A column counts once, at its highest bedrock cap with air directly above;
     * the portal area is skipped so the exit portal's own bedrock is never
     * mistaken for an anchor.
     */
    private static List<int[]> scanAnchors(World world, int eggX, int eggZ) {
        List<int[]> anchors = new ArrayList<int[]>();
        Set<Long> seen = new HashSet<Long>();
        for (int x = -ANCHOR_RADIUS; x <= ANCHOR_RADIUS; x++) {
            for (int z = -ANCHOR_RADIUS; z <= ANCHOR_RADIUS; z++) {
                int dx = x - eggX;
                int dz = z - eggZ;
                if (dx * dx + dz * dz <= PORTAL_CLEAR_RADIUS_SQ) {
                    continue;
                }
                for (int y = ANCHOR_MAX_Y; y >= ANCHOR_MIN_Y; y--) {
                    if (world.getBlock(x, y, z) != Blocks.bedrock || world.getBlock(x, y + 1, z) != Blocks.air) {
                        continue;
                    }
                    if (seen.add(((long) x << 32) ^ (z & 0xFFFFFFFFL))) {
                        anchors.add(new int[] { x, y, z });
                    }
                    break;
                }
            }
        }
        return anchors;
    }

    private static int rebuildCrystals(WorldServer world, Class<?> saveClass, Object save, List<int[]> anchors)
        throws Exception {
        Class<?> crystalClass = mustClass(CRYSTAL, "HEE's EntityBlockEnderCrystal");
        Method addCrystal;
        Method setType;
        Method setKey;
        Field typeField;
        Constructor<?> constructor;
        try {
            addCrystal = saveClass.getMethod("addCrystal", int.class, int.class, int.class);
            setType = crystalClass.getMethod("setCrystalType", byte.class);
            setKey = crystalClass.getMethod("setCrystalKey", String.class);
            constructor = crystalClass.getConstructor(World.class);
            typeField = crystalClass.getDeclaredField("crystalType");
            typeField.setAccessible(true);
        } catch (ReflectiveOperationException broken) {
            throw new IllegalStateException("HEE's crystal API does not look like 1.12.32-GTNH: " + broken, broken);
        }

        int rebuilt = 0;
        for (int[] anchor : anchors) {
            int x = anchor[0];
            int y = anchor[1];
            int z = anchor[2];
            world.getChunkFromChunkCoords(x >> 4, z >> 4);

            // A still-loaded crystal keeps its break type; only the entity knows it.
            Byte captured = removeCrystalsAt(world, x, y, z, typeField);
            boolean bars = hasBars(world, x, y, z);
            byte type = captured != null ? captured : EndFightReset.crystalType(bars);

            Entity crystal;
            try {
                crystal = (Entity) constructor.newInstance(world);
            } catch (ReflectiveOperationException broken) {
                throw new IllegalStateException("could not create HEE's ender crystal: " + broken, broken);
            }
            crystal.setLocationAndAngles(x + 0.5D, y, z + 0.5D, world.rand.nextFloat() * 360F, 0F);
            setType.invoke(crystal, type);
            boolean spawned = world.spawnEntityInWorld(crystal);
            if (!spawned) {
                throw new IllegalStateException("DIM1 refused a rebuilt crystal at " + x + " " + y + " " + z);
            }

            String key = (String) addCrystal.invoke(save, x, y, z);
            setKey.invoke(crystal, key);
            rebuilt++;
        }
        return rebuilt;
    }

    /** Removes loaded crystals at one anchor and returns the first one's break type, if any. */
    private static Byte removeCrystalsAt(World world, int x, int y, int z, Field typeField) {
        Byte captured = null;
        List<Entity> doomed = new ArrayList<Entity>();
        for (Entity entity : world.loadedEntityList) {
            if (entity == null || !entity.getClass()
                .getName()
                .equals(CRYSTAL)) {
                continue;
            }
            if ((int) Math.floor(entity.posX) != x || (int) Math.floor(entity.posY) != y
                || (int) Math.floor(entity.posZ) != z) {
                continue;
            }
            if (captured == null) {
                try {
                    captured = typeField.getByte(entity);
                } catch (IllegalAccessException unreadable) {
                    // Keep going: a lost break type only changes the break effect.
                    LOG.debug("[EndFightReset] could not read a crystal's type", unreadable);
                }
            }
            doomed.add(entity);
        }
        for (Entity entity : doomed) {
            world.removeEntity(entity);
        }
        return captured;
    }

    private static boolean hasBars(World world, int x, int y, int z) {
        return world.getBlock(x + 1, y, z) == Blocks.iron_bars || world.getBlock(x - 1, y, z) == Blocks.iron_bars
            || world.getBlock(x, y, z + 1) == Blocks.iron_bars
            || world.getBlock(x, y, z - 1) == Blocks.iron_bars;
    }

    // ---- small helpers -----------------------------------------------------

    private static WorldServer dim1() {
        MinecraftServer server = MinecraftServer.getServer();
        if (server == null) {
            return null;
        }
        return server.worldServerForDimension(1);
    }

    private static boolean classPresent(String name) {
        try {
            Class.forName(name, false, HeeEndFightBackend.class.getClassLoader());
            return true;
        } catch (ClassNotFoundException | LinkageError absent) {
            return false;
        }
    }

    private static Class<?> mustClass(String name, String what) {
        try {
            return Class.forName(name, true, HeeEndFightBackend.class.getClassLoader());
        } catch (ClassNotFoundException | LinkageError absent) {
            throw new IllegalStateException(what + " is missing (" + name + ")", absent);
        }
    }

    private static boolean removeIf(World world, int x, int y, int z, Block expected) {
        if (world.getBlock(x, y, z) != expected) {
            return false;
        }
        world.setBlockToAir(x, y, z);
        return true;
    }

    private static void invoke(Class<?> owner, Object target, String name) {
        invokeWith(owner, target, name, new Class<?>[0]);
    }

    private static void invokeWith(Class<?> owner, Object target, String name, Class<?>[] types, Object... args) {
        try {
            owner.getMethod(name, types)
                .invoke(target, args);
        } catch (ReflectiveOperationException broken) {
            throw new IllegalStateException("HEE call failed: " + name + ": " + broken, broken);
        }
    }
}
