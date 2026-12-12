package com.jointspaceforce.patchee.features;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.entity.Entity;
import net.minecraft.init.Blocks;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.ChunkCoordIntPair;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.IChunkProvider;
import net.minecraft.world.chunk.storage.AnvilChunkLoader;
import net.minecraft.world.chunk.storage.IChunkLoader;
import net.minecraft.world.gen.ChunkProviderServer;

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

    /**
     * HEE places a spike when its chunk-corner distance is under 120, then offsets it up to 23 blocks, so the anchor
     * can sit near 143 blocks from the centre.
     */
    private static final int ANCHOR_RADIUS = 144;
    private static final int ANCHOR_MIN_Y = 40;
    private static final int ANCHOR_MAX_Y = 120;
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
        // The dragon may be far from spawn, so HEE's saved chunk is loaded too.
        // A mid-fight restart leaves that save stale, so 0,0 — the arena the
        // fight always starts in — is loaded from disk regardless.
        Boolean dead = savedDragonDead();
        int[] last = savedDragonChunk();
        loadChunksAround(world, 0, 0, 6);
        if (last != null) {
            loadChunksAround(world, last[0], last[1], 1);
        }
        if (hasLiveDragon(world)) {
            return true;
        }
        if (Boolean.FALSE.equals(dead)) {
            // HEE says the fight is running but the entity was not in the first
            // pass: widen the arena once before refusing, never spawning a second.
            loadChunksAround(world, 0, 0, 10);
            if (hasLiveDragon(world)) {
                return true;
            }
            LOG.warn("[EndFightReset] HEE says the dragon is alive but no entity was found; refusing");
            return true;
        }
        return false;
    }

    /** True when a live HEE dragon is in the loaded entity list. */
    private static boolean hasLiveDragon(WorldServer world) {
        for (Entity entity : world.loadedEntityList) {
            if (entity != null && entity.getClass()
                .getName()
                .equals(DRAGON) && !entity.isDead) {
                return true;
            }
        }
        return false;
    }

    /** {@code DragonSavefile.isDragonDead()}, or {@code null} when the save cannot be read. */
    private static Boolean savedDragonDead() {
        try {
            Class<?> saveClass = mustClass(SAVEFILE, "HEE's DragonSavefile");
            Class<?> dataClass = mustClass(DATA, "HEE's WorldDataHandler");
            return (Boolean) saveClass.getMethod("isDragonDead")
                .invoke(dragonSave(dataClass, saveClass));
        } catch (ReflectiveOperationException | RuntimeException | LinkageError unreadable) {
            LOG.warn("[EndFightReset] could not read HEE's dragon dead flag; falling back", unreadable);
            return null;
        }
    }

    /**
     * HEE's saved last dragon chunk, in chunk coordinates, or {@code null} when
     * the save cannot be read — presence is then decided around spawn only.
     */
    private static int[] savedDragonChunk() {
        try {
            Class<?> saveClass = mustClass(SAVEFILE, "HEE's DragonSavefile");
            Class<?> dataClass = mustClass(DATA, "HEE's WorldDataHandler");
            return lastDragonChunk(saveClass, dragonSave(dataClass, saveClass));
        } catch (RuntimeException | LinkageError unreadable) {
            LOG.debug("[EndFightReset] could not read HEE's dragon save; scanning around 0,0", unreadable);
            return null;
        }
    }

    /** {@code DragonSavefile.getLastDragonChunk()}, as {@code {chunkX, chunkZ}}, or {@code null}. */
    private static int[] lastDragonChunk(Class<?> saveClass, Object save) {
        try {
            Object chunk = saveClass.getMethod("getLastDragonChunk")
                .invoke(save);
            if (chunk == null) {
                return null;
            }
            // Compile-time cast: the reobfuscator rewrites chunkXPos/chunkZPos to
            // the srg field names, which a reflective lookup by MCP name misses.
            ChunkCoordIntPair pair = (ChunkCoordIntPair) chunk;
            return new int[] { pair.chunkXPos, pair.chunkZPos };
        } catch (ReflectiveOperationException | RuntimeException broken) {
            LOG.warn("[EndFightReset] could not read HEE's last dragon chunk; falling back", broken);
            return null;
        }
    }

    /** True when the chunk is loaded or on disk; never generates terrain. */
    private static boolean chunkExistsOnDisk(WorldServer world, int cx, int cz) {
        IChunkProvider provider = world.getChunkProvider();
        // A chunk that is loaded but not yet saved has no Anvil entry, so ask
        // the provider first; only then fall through to the on-disk check.
        if (provider.chunkExists(cx, cz)) {
            return true;
        }
        if (provider instanceof ChunkProviderServer) {
            IChunkLoader loader = ((ChunkProviderServer) provider).currentChunkLoader;
            if (loader instanceof AnvilChunkLoader) {
                return ((AnvilChunkLoader) loader).chunkExists(world, cx, cz);
            }
        }
        return provider.chunkExists(cx, cz);
    }

    /** Force-loads the (2r+1)^2 chunks around one chunk, but only those already on disk. */
    private static void loadChunksAround(WorldServer world, int chunkX, int chunkZ, int radius) {
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                int cx = chunkX + dx;
                int cz = chunkZ + dz;
                if (chunkExistsOnDisk(world, cx, cz)) {
                    world.getChunkFromChunkCoords(cx, cz);
                }
            }
        }
    }

    /** Force-loads one chunk and its 3x3 neighbours. */
    private static void loadChunksAround(WorldServer world, int chunkX, int chunkZ) {
        loadChunksAround(world, chunkX, chunkZ, 1);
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

        // Every reflective handle is resolved before the first block or entity
        // changes, so a shape mismatch cannot leave the fight half rebuilt.
        CrystalApi crystalApi = CrystalApi.resolve(saveClass);
        SaveApi saveApi = SaveApi.resolve(saveClass);
        if (saveApi.destroyingEnd(save)) {
            throw new IllegalStateException("HEE is already destroying DIM1; wait for it to finish");
        }
        Constructor<?> dragonConstructor;
        try {
            dragonConstructor = dragonClass.getConstructor(World.class);
        } catch (ReflectiveOperationException broken) {
            throw new IllegalStateException("could not create HEE's dragon: " + broken, broken);
        }
        Method forceSave;
        try {
            forceSave = dataClass.getMethod("forceSave");
        } catch (ReflectiveOperationException broken) {
            throw new IllegalStateException("HEE's WorldDataHandler has no forceSave: " + broken, broken);
        }

        boolean portalPresent = EndFightReset.plausiblePortalEggY(egg[1])
            && isPortalPresent(world, egg[0], egg[1] - 4, egg[2]);

        // Scan first: an empty anchor list must abort before ANY block or entity changes.
        List<int[]> anchors = scanAnchors(world, egg[0], egg[2], portalPresent);
        if (anchors.isEmpty()) {
            throw new IllegalStateException("no crystal anchors found in DIM1");
        }
        LOG.info("[EndFightReset] found {} crystal anchor(s) around egg {}", anchors.size(), egg[1]);

        int portalBlocks = clearPortal(world, egg[0], egg[1], egg[2]);

        // Crystal keys first: rebuildCrystals() calls addCrystal() for every new
        // crystal, and resetCrystals() clears the whole map, so it must run
        // before the rebuild or the fresh keys would be wiped straight away.
        call(saveApi.resetCrystals, save);
        int crystals = rebuildCrystals(world, crystalApi, save, anchors);

        // Order matters: then the temple/End flags, then mark a death and
        // un-dead the dragon so HEE treats this as a new fight.
        call(saveApi.resetPlayers, save);
        call(saveApi.setDestroyEnd, save, Boolean.FALSE);
        call(saveApi.setPreventTempleDestruction, save, Boolean.FALSE);
        call(saveApi.addDragonDeath, save);
        call(saveApi.setDragonDead, save, Boolean.FALSE);
        call(saveApi.setLastDragonChunk, save, 0, 0);

        world.getChunkFromChunkCoords(0, 0);
        Entity dragon;
        try {
            dragon = (Entity) dragonConstructor.newInstance(world);
        } catch (ReflectiveOperationException broken) {
            throw new IllegalStateException("could not create HEE's dragon: " + broken, broken);
        }
        dragon.setLocationAndAngles(0D, 128D, 0D, world.rand.nextFloat() * 360F, 0F);
        boolean spawned = world.spawnEntityInWorld(dragon);
        if (!spawned) {
            throw new IllegalStateException("DIM1 refused the new dragon entity");
        }

        call(forceSave, null);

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
     *
     * <p>
     * Only chunks that already exist on disk are walked (a scan never generates
     * terrain), and only the columns inside {@link #ANCHOR_RADIUS} of the island
     * centre.
     */
    private static List<int[]> scanAnchors(WorldServer world, int eggX, int eggZ, boolean portalPresent) {
        List<int[]> anchors = new ArrayList<int[]>();
        for (int cx = -9; cx <= 9; cx++) {
            for (int cz = -9; cz <= 9; cz++) {
                if (!chunkExistsOnDisk(world, cx, cz)) {
                    // Never generate terrain to look for an anchor.
                    continue;
                }
                Chunk chunk = world.getChunkFromChunkCoords(cx, cz);
                for (int localX = 0; localX < 16; localX++) {
                    int worldX = (cx << 4) + localX;
                    if (worldX > ANCHOR_RADIUS || worldX < -ANCHOR_RADIUS) {
                        continue;
                    }
                    for (int localZ = 0; localZ < 16; localZ++) {
                        int worldZ = (cz << 4) + localZ;
                        if (worldZ > ANCHOR_RADIUS || worldZ < -ANCHOR_RADIUS) {
                            continue;
                        }
                        int dx = worldX - eggX;
                        int dz = worldZ - eggZ;
                        if (portalPresent && dx * dx + dz * dz <= PORTAL_CLEAR_RADIUS_SQ) {
                            continue;
                        }
                        for (int y = ANCHOR_MAX_Y; y >= ANCHOR_MIN_Y; y--) {
                            boolean bedrock = chunk.getBlock(localX, y, localZ) == Blocks.bedrock;
                            boolean airAbove = chunk.getBlock(localX, y + 1, localZ) == Blocks.air;
                            // HEE's spike is obsidian_falling, a custom block, so
                            // air or end stone below marks something that is not an anchor.
                            boolean endStoneBelow = chunk.getBlock(localX, y - 1, localZ) == Blocks.end_stone;
                            if (EndFightReset.isAnchorCandidate(bedrock, airAbove, endStoneBelow)) {
                                anchors.add(new int[] { worldX, y, worldZ });
                                break;
                            }
                        }
                    }
                }
            }
        }
        return anchors;
    }

    private static int rebuildCrystals(WorldServer world, CrystalApi api, Object save, List<int[]> anchors)
        throws Exception {
        int rebuilt = 0;
        for (int[] anchor : anchors) {
            int x = anchor[0];
            int y = anchor[1];
            int z = anchor[2];
            world.getChunkFromChunkCoords(x >> 4, z >> 4);

            // A still-loaded crystal keeps its break type; only the entity knows it.
            Byte captured = removeCrystalsAt(world, x, y, z, api.typeField);
            boolean bars = hasBars(world, x, y, z);
            byte type = captured != null ? captured : EndFightReset.crystalType(bars);

            Entity crystal;
            try {
                crystal = (Entity) api.constructor.newInstance(world);
            } catch (ReflectiveOperationException broken) {
                throw new IllegalStateException("could not create HEE's ender crystal: " + broken, broken);
            }
            crystal.setLocationAndAngles(x + 0.5D, y, z + 0.5D, world.rand.nextFloat() * 360F, 0F);
            api.setType.invoke(crystal, type);
            boolean spawned = world.spawnEntityInWorld(crystal);
            if (!spawned) {
                throw new IllegalStateException("DIM1 refused a rebuilt crystal at " + x + " " + y + " " + z);
            }

            String key = (String) api.addCrystal.invoke(save, x, y, z);
            api.setKey.invoke(crystal, key);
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
            if (captured == null && typeField != null) {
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

    /** True when any part of the spike's iron-bar rim survives at the cap height. */
    private static boolean hasBars(World world, int x, int y, int z) {
        for (int dx = -4; dx <= 4; dx++) {
            for (int dz = -4; dz <= 4; dz++) {
                if (world.getBlock(x + dx, y, z + dz) == Blocks.iron_bars) {
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * Every reflective handle the crystal rebuild needs, resolved once before the
     * first block or entity changes. A missing {@code crystalType} field only
     * costs the cosmetic break-type capture, so it is a warning, never a failure.
     */
    private static final class CrystalApi {

        final Method addCrystal;
        final Method setType;
        final Method setKey;
        /** {@code null} when HEE's crystal has no readable type field. */
        final Field typeField;
        final Constructor<?> constructor;

        private CrystalApi(Method addCrystal, Method setType, Method setKey, Field typeField,
            Constructor<?> constructor) {
            this.addCrystal = addCrystal;
            this.setType = setType;
            this.setKey = setKey;
            this.typeField = typeField;
            this.constructor = constructor;
        }

        static CrystalApi resolve(Class<?> saveClass) {
            Class<?> crystalClass = mustClass(CRYSTAL, "HEE's EntityBlockEnderCrystal");
            Method addCrystal;
            Method setType;
            Method setKey;
            Constructor<?> constructor;
            try {
                addCrystal = saveClass.getMethod("addCrystal", int.class, int.class, int.class);
                setType = crystalClass.getMethod("setCrystalType", byte.class);
                setKey = crystalClass.getMethod("setCrystalKey", String.class);
                constructor = crystalClass.getConstructor(World.class);
            } catch (ReflectiveOperationException broken) {
                throw new IllegalStateException("HEE's crystal API does not look like 1.12.32-GTNH: " + broken, broken);
            }
            Field typeField = null;
            try {
                typeField = crystalClass.getDeclaredField("crystalType");
                typeField.setAccessible(true);
            } catch (ReflectiveOperationException | RuntimeException missing) {
                // Cosmetic only: a rebuilt crystal falls back to BLAST/BARS.
                LOG.warn("[EndFightReset] HEE's crystal has no crystalType field; captured break types are skipped");
            }
            return new CrystalApi(addCrystal, setType, setKey, typeField, constructor);
        }
    }

    /**
     * Every {@code DragonSavefile} method the reset calls, resolved before the
     * first mutation. {@code shouldDestroyEnd} is the guard: HEE's own wipe and
     * this command must never overlap.
     */
    private static final class SaveApi {

        final Method resetCrystals;
        final Method resetPlayers;
        final Method setDestroyEnd;
        final Method setPreventTempleDestruction;
        final Method addDragonDeath;
        final Method setDragonDead;
        final Method setLastDragonChunk;
        final Method shouldDestroyEnd;

        private SaveApi(Method resetCrystals, Method resetPlayers, Method setDestroyEnd,
            Method setPreventTempleDestruction, Method addDragonDeath, Method setDragonDead, Method setLastDragonChunk,
            Method shouldDestroyEnd) {
            this.resetCrystals = resetCrystals;
            this.resetPlayers = resetPlayers;
            this.setDestroyEnd = setDestroyEnd;
            this.setPreventTempleDestruction = setPreventTempleDestruction;
            this.addDragonDeath = addDragonDeath;
            this.setDragonDead = setDragonDead;
            this.setLastDragonChunk = setLastDragonChunk;
            this.shouldDestroyEnd = shouldDestroyEnd;
        }

        static SaveApi resolve(Class<?> saveClass) {
            try {
                return new SaveApi(
                    saveClass.getMethod("resetCrystals"),
                    saveClass.getMethod("resetPlayersInTemple"),
                    saveClass.getMethod("setDestroyEnd", boolean.class),
                    saveClass.getMethod("setPreventTempleDestruction", boolean.class),
                    saveClass.getMethod("addDragonDeath"),
                    saveClass.getMethod("setDragonDead", boolean.class),
                    saveClass.getMethod("setLastDragonChunk", int.class, int.class),
                    saveClass.getMethod("shouldDestroyEnd"));
            } catch (ReflectiveOperationException broken) {
                throw new IllegalStateException(
                    "HEE's DragonSavefile API does not look like 1.12.32-GTNH: " + broken,
                    broken);
            }
        }

        /** True when HEE is already wiping DIM1, so this reset must not start. */
        boolean destroyingEnd(Object save) {
            try {
                return Boolean.TRUE.equals(shouldDestroyEnd.invoke(save));
            } catch (ReflectiveOperationException broken) {
                throw new IllegalStateException("HEE call failed: shouldDestroyEnd: " + broken, broken);
            }
        }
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

    /** Calls a handle already resolved into {@link SaveApi}. */
    private static void call(Method method, Object target, Object... args) {
        try {
            method.invoke(target, args);
        } catch (ReflectiveOperationException broken) {
            throw new IllegalStateException("HEE call failed: " + method.getName() + ": " + broken, broken);
        }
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
