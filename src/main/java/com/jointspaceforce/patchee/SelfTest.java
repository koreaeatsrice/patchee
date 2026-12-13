package com.jointspaceforce.patchee;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.init.Items;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.IInventory;
import net.minecraft.inventory.Slot;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.management.ItemInWorldManager;
import net.minecraft.stats.Achievement;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.tileentity.TileEntityFurnace;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.config.Configuration;

import com.jointspaceforce.patchee.core.Toggles;
import com.jointspaceforce.patchee.core.reflect.Reflective;
import com.jointspaceforce.patchee.features.ArcticFurBreakFeature;
import com.jointspaceforce.patchee.features.AuroraBreakFeature;
import com.jointspaceforce.patchee.features.ChestplateFlight;
import com.jointspaceforce.patchee.features.DollyFeature;
import com.jointspaceforce.patchee.features.EndFightReset;
import com.jointspaceforce.patchee.features.EndFightResetFeature;
import com.jointspaceforce.patchee.features.EnrichedFertilizerRecipeFeature;
import com.jointspaceforce.patchee.features.FinalCastleBreak;
import com.jointspaceforce.patchee.features.FinalCastleBreakFeature;
import com.jointspaceforce.patchee.features.FishTrapMovesFeature;
import com.jointspaceforce.patchee.features.FishTrapShiftClick;
import com.jointspaceforce.patchee.features.FlightGravity;
import com.jointspaceforce.patchee.features.FlintBlockCompressorRecipeFeature;
import com.jointspaceforce.patchee.features.GlassBreak;
import com.jointspaceforce.patchee.features.GlassBreakFeature;
import com.jointspaceforce.patchee.features.GraviSuiteFlightPatch;
import com.jointspaceforce.patchee.features.GreenscreenHammerFeature;
import com.jointspaceforce.patchee.features.GtppFishTrapFeature;
import com.jointspaceforce.patchee.features.PickRank;
import com.jointspaceforce.patchee.features.PickRankFeature;
import com.jointspaceforce.patchee.features.PrimordialPearlSeedRecipe;
import com.jointspaceforce.patchee.features.PrimordialPearlSeedRecipeFeature;
import com.jointspaceforce.patchee.features.ServerUtilitiesRankBackend;
import com.jointspaceforce.patchee.features.SuperTankDecision;
import com.jointspaceforce.patchee.features.SuperTankFeature;
import com.jointspaceforce.patchee.features.TeamChunkCapFeature;
import com.jointspaceforce.patchee.features.VeinConfigFeature;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Loader;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import cpw.mods.fml.common.registry.GameRegistry;
import cpw.mods.fml.relauncher.Side;

/**
 * One-shot behavioural self-check for the patched decisions, run at server start when
 * {@code runSelfTest=true} in the config.
 *
 * <p>
 * This is deliberately stronger than checking that the patches "loaded": it
 * invokes the patched decisions with real instances and a control group —
 *
 * <ul>
 * <li>JABBA's pickup gate {@code ItemBarrelMover.isTEMovable(TileEntity)} must
 * return {@code true} for each installed bee housing, {@code false} for a
 * natural hive ({@code TileSwarm}) and for a plain furnace.</li>
 * <li>Tinkers' Construct's {@code Mattock.isEffective(Material)} must return
 * {@code true} for sand and for wood (its axe behaviour, control) and
 * {@code false} for stone (control).</li>
 * <li>The Super Tank rule must clear the four effects for a Patchee client and
 * for the player's own client, and leave a stock client, a player carrying
 * nothing and a player without the effects alone.</li>
 * </ul>
 *
 * Every check fails soft: results are logged, nothing is thrown. Enable it for
 * one boot after an install or a pack update, then turn it off again.
 */
public final class SelfTest {

    private int passed;
    private int failed;

    private SelfTest() {}

    /**
     * Runs the checks once, on the first server tick.
     *
     * <p>
     * Not at {@code FMLServerStartedEvent} directly: some of the live state the
     * checks read is built by the mod being checked while the universe loads,
     * which happens at the same instant that event fires — ServerUtilities
     * creates its claimed-chunks state there, and the order of two mods' handlers
     * for one event is arbitrary. Waiting for the first tick means the world is
     * fully up, and every check sees the state a running server actually has.
     */
    public static void schedule(Toggles toggles, File configDirectory) {
        FMLCommonHandler.instance()
            .bus()
            .register(new FirstTick(toggles, configDirectory));
    }

    /** The one-shot listener that defers the checks to the first server tick. */
    public static final class FirstTick {

        private final Toggles toggles;
        private final File configDirectory;

        private FirstTick(Toggles toggles, File configDirectory) {
            this.toggles = toggles;
            this.configDirectory = configDirectory;
        }

        // public, and the class public: FML builds an ASM event handler in another
        // package, which cannot reach a private nested class.
        @SubscribeEvent
        public void onServerTick(TickEvent.ServerTickEvent event) {
            if (event.phase != TickEvent.Phase.START) {
                return;
            }
            FMLCommonHandler.instance()
                .bus()
                .unregister(this);
            SelfTest.run(toggles, configDirectory);
        }
    }

    public static void run(Toggles toggles, File configDirectory) {
        new SelfTest().runChecks(toggles, configDirectory);
    }

    private void runChecks(Toggles toggles, File configDirectory) {
        Patchee.LOG.info("[SelfTest] running patched-decision checks (runSelfTest=true)");

        checkDollyGate();
        checkMattock();
        checkSuperTankDecision();
        checkVeinConfig(toggles, configDirectory);
        checkAuroraBreak(toggles);
        checkGreenscreenHammer(toggles);
        checkArcticFurBreak(toggles);
        checkTeamChunkCap(toggles);
        checkFinalCastleBreak(toggles);
        checkEnrichedFertilizerRecipe(toggles);
        checkFlintBlockCompressorRecipe(toggles);
        checkFishTrapMoves(toggles);
        checkGtppFishTrap(toggles);
        checkGlassBreak(toggles);
        checkPickRank(toggles);
        checkEndFightReset(toggles);
        checkPrimordialPearlSeedRecipe(toggles);
        checkFlightHoldAltitude();

        Patchee.LOG.info("[SelfTest] result: {} passed, {} failed", passed, failed);
    }

    /** One PASS/FAIL line, counted. */
    private void check(String what, boolean ok) {
        if (ok) {
            passed++;
            Patchee.LOG.info("[SelfTest] PASS  {}", what);
        } else {
            failed++;
            Patchee.LOG.error("[SelfTest] FAIL  {}", what);
        }
    }

    // ---- 1. JABBA dolly gate ----------------------------------------------

    private void checkDollyGate() {
        List<Class<?>> movable;
        try {
            Class<?> moverClass = Class.forName("mcp.mobius.betterbarrels.common.items.dolly.ItemBarrelMover");
            Field field = moverClass.getDeclaredField("classExtensions");
            field.setAccessible(true);
            Object raw = field.get(null);
            if (!(raw instanceof List)) {
                failed++;
                Patchee.LOG.error("[SelfTest] FAIL dolly gate — classExtensions is not a List");
                return;
            }
            @SuppressWarnings("unchecked")
            List<Class<?>> cast = (List<Class<?>>) raw;
            movable = cast;
        } catch (ClassNotFoundException | LinkageError e) {
            Patchee.LOG.info("[SelfTest] SKIP dolly gate — JABBA is not installed ({})", e.toString());
            return;
        } catch (Exception e) {
            failed++;
            Patchee.LOG.error("[SelfTest] FAIL dolly gate setup crashed", e);
            return;
        }

        // NOTE: isTEMovable() itself is not invoked here. It is a private instance
        // method, and building its Method handle was observed to die on a
        // dedicated server: Class.getDeclaredMethod() resolves every declared
        // signature, reaches the client-only class
        // net.minecraft.client.renderer.texture.IIconRegister, and throws
        // NoClassDefFoundError (hit live during development). Instead, the
        // check below runs the gate's own final loop against JABBA's live
        // classExtensions list:
        // `for (Class c : classExtensions) if (c.isInstance(te))`.
        for (String name : DollyFeature.beeHousingClassNames()) {
            Class<?> clazz;
            try {
                clazz = Class.forName(name);
            } catch (ClassNotFoundException | NoClassDefFoundError e) {
                Patchee.LOG.info("[SelfTest] SKIP {} — mod not installed", name);
                continue;
            }
            if (Modifier.isAbstract(clazz.getModifiers())) {
                Patchee.LOG.info("[SelfTest] SKIP {} — abstract base, covered by its subclasses", name);
                continue;
            }
            TileEntity instance;
            try {
                instance = (TileEntity) clazz.getDeclaredConstructor()
                    .newInstance();
            } catch (Exception | LinkageError e) {
                Patchee.LOG.warn("[SelfTest] SKIP {} — cannot instantiate: {}", name, e.toString());
                continue;
            }
            expectGate(movable, instance, true);
        }

        // controls that must stay refused
        expectGate(movable, forestrySwarmOrNull(), false);
        expectGate(movable, new TileEntityFurnace(), false);
    }

    private void expectGate(List<Class<?>> movable, TileEntity candidate, boolean expected) {
        if (candidate == null) return;
        String what = candidate.getClass()
            .getName();
        boolean accepted = false;
        for (Class<?> c : movable) {
            if (c != null && c.isInstance(candidate)) {
                accepted = true;
                break;
            }
        }
        if (accepted == expected) {
            passed++;
            Patchee.LOG.info("[SelfTest] PASS  dolly gate {} {}", expected ? "accepts" : "refuses", what);
        } else {
            failed++;
            Patchee.LOG.error(
                "[SelfTest] FAIL  dolly gate {} {} (expected to be {})",
                accepted ? "accepts" : "refuses",
                what,
                expected ? "accepted" : "refused");
        }
    }

    /** The natural, world-generated hive — must stay out of scope. */
    private static TileEntity forestrySwarmOrNull() {
        try {
            Class<?> swarm = Class.forName("forestry.apiculture.tiles.TileSwarm");
            return (TileEntity) swarm.getDeclaredConstructor()
                .newInstance();
        } catch (Exception | LinkageError e) {
            return null;
        }
    }

    // ---- 2. Tinkers' Construct mattock ------------------------------------

    private void checkMattock() {
        Item mattock = GameRegistry.findItem("TConstruct", "mattock");
        if (mattock == null) {
            Patchee.LOG.info("[SelfTest] SKIP mattock — Tinkers' Construct is not installed");
            return;
        }
        try {
            Method isEffective = mattock.getClass()
                .getMethod("isEffective", Material.class);
            // sand: the patched material; wood: axe control (must be true);
            // rock: control (must be false — it is in neither list)
            checkEffective(isEffective, mattock, Material.sand, "sand", true);
            checkEffective(isEffective, mattock, Material.wood, "wood", true);
            checkEffective(isEffective, mattock, Material.rock, "rock", false);
        } catch (Exception | LinkageError e) {
            failed++;
            Patchee.LOG.error("[SelfTest] FAIL mattock check crashed", e);
        }
    }

    private void checkEffective(Method isEffective, Item item, Material material, String label, boolean expected)
        throws Exception {
        boolean actual = (Boolean) isEffective.invoke(item, material);
        if (actual == expected) {
            passed++;
            Patchee.LOG.info("[SelfTest] PASS  mattock isEffective({}) = {}", label, actual);
        } else {
            failed++;
            Patchee.LOG.error("[SelfTest] FAIL  mattock isEffective({}) = {} (expected {})", label, actual, expected);
        }
    }

    // ---- GregTech Super Tank debuffs (SuperTankDecision) ------------------

    /**
     * The Super Tank rule, called with plain booleans: the server side of a
     * Patchee client clears, the local client clears, and a stock (or unknown)
     * client, a player carrying nothing and a player with no effects are left
     * alone — GregTech's own debuff and timer stay theirs. The carried-item rule
     * is checked with plain strings: the GT storage metas count even with no
     * contents, and another machine or another mod's item does not.
     */
    private void checkSuperTankDecision() {
        check("patchee client cleared", SuperTankDecision.shouldClear(false, true, true, true));
        check("local client cleared", SuperTankDecision.shouldClear(true, false, true, true));
        check("stock client untouched", !SuperTankDecision.shouldClear(false, false, true, true));
        check("no tank untouched", !SuperTankDecision.shouldClear(false, true, false, true));
        check("no effects untouched", !SuperTankDecision.shouldClear(false, true, true, false));
        check("empty tank counts", SuperTankFeature.isSuperStorage("gregtech.common.blocks.ItemMachines", 130));
        check("empty chest counts", SuperTankFeature.isSuperStorage("gregtech.common.blocks.ItemMachines", 139));
        check("other GT machine ignored", !SuperTankFeature.isSuperStorage("gregtech.common.blocks.ItemMachines", 100));
        check("other mod item ignored", !SuperTankFeature.isSuperStorage("net.minecraft.item.Item", 130));
    }

    // ---- 3. Patchee's VeinMiner config (VeinConfig) ------------------------

    /**
     * The VeinConfig files must have been written and must read back as
     * configured; when VeinMiner is present the live state must verify PASS, and
     * an ordinary ore must be vein-mineable with no tool type (negative
     * control). Server side only, because the files are only written there.
     */
    private void checkVeinConfig(Toggles toggles, File configDirectory) {
        if (FMLCommonHandler.instance()
            .getSide() != Side.SERVER) {
            Patchee.LOG.info("[SelfTest] SKIP veinconfig — server-side feature, this is a client");
            return;
        }
        if (!toggles.featureEnabled(VeinConfigFeature.ID)) {
            Patchee.LOG.info("[SelfTest] SKIP veinconfig — feature disabled in config");
            return;
        }
        if (!Loader.isModLoaded(VeinConfigFeature.VEINMINER_MODID)) {
            Patchee.LOG.info("[SelfTest] SKIP veinconfig — VeinMiner is not installed");
            return;
        }

        File dir = VeinConfigFeature.directory(configDirectory);
        File general = new File(dir, "general.cfg");
        File json = new File(dir, "tools-and-blocks.json");
        if (!general.isFile()) {
            check("veinconfig general.cfg written", false);
            return;
        }
        if (!json.isFile()) {
            check("veinconfig tools-and-blocks.json written", false);
            return;
        }

        try {
            Configuration generalCfg = new Configuration(general);
            generalCfg.load();
            int cap = generalCfg.get("limit", "limit.blocks", -1, "")
                .getInt(-1);
            int radius = generalCfg.get("limit", "limit.radius", -1, "")
                .getInt(-1);
            check("veinconfig general.cfg limit.blocks = " + cap, cap == toggles.veinBlockLimit());
            check("veinconfig general.cfg limit.radius = " + radius, radius == toggles.veinRadius());

            Map<String, List<String>> blocklists = VeinConfigFeature.blocklistsInJson(readUtf8(json));
            check(
                "veinconfig tools-and-blocks.json has all five tool types",
                blocklists.keySet()
                    .containsAll(Arrays.asList(VeinConfigFeature.TOOL_TYPES)));

            VeinConfigFeature.Verification live = VeinConfigFeature.verify(toggles);
            if (live.applicable()) {
                check("veinconfig live verification PASS", live.pass());
            } else {
                Patchee.LOG.info("[SelfTest] SKIP veinconfig — VeinMiner is not installed");
            }

            boolean oreFound = false;
            for (List<String> blocks : blocklists.values()) {
                if (blocks.contains("minecraft:iron_ore")) {
                    oreFound = true;
                    break;
                }
            }
            check("veinconfig minecraft:iron_ore is not vein-mineable", !oreFound);
        } catch (Exception | LinkageError e) {
            Patchee.LOG.error("[SelfTest] FAIL  veinconfig — could not read the written files", e);
            failed++;
        }
    }

    // ---- 4. Twilight Forest aurora break speed (AuroraBreak) --------------

    private void checkAuroraBreak(Toggles toggles) {
        if (!toggles.featureEnabled(AuroraBreakFeature.ID)) {
            Patchee.LOG.info("[SelfTest] SKIP aurorabreak — feature disabled in config");
            return;
        }
        if (!Loader.isModLoaded("TwilightForest")) {
            Patchee.LOG.info("[SelfTest] SKIP aurorabreak — Twilight Forest is not installed");
            return;
        }
        try {
            Class<?> tfBlocks = Class.forName("twilightforest.block.TFBlocks");
            int found = 0;
            for (String name : AuroraBreakFeature.AURORA_FIELDS) {
                if (staticBlockOrNull(tfBlocks, name) != null) {
                    found++;
                }
            }
            Class<?> page = Class.forName("twilightforest.TFAchievementPage");
            Field field = page.getDeclaredField("twilightProgressGlacier");
            field.setAccessible(true);
            boolean gateFound = field.get(null) instanceof Achievement;
            check(
                "aurora break floor: " + found
                    + "/"
                    + AuroraBreakFeature.AURORA_FIELDS.length
                    + " blocks, Glacier achievement "
                    + (gateFound ? "found" : "missing"),
                found == AuroraBreakFeature.AURORA_FIELDS.length && gateFound);
        } catch (Exception | LinkageError e) {
            Patchee.LOG.error("[SelfTest] FAIL aurora break floor setup crashed", e);
            failed++;
        }
    }

    // ---- 4b. ExtraUtilities Lapis Caelestis hammer (GreenscreenHammer) ----

    /**
     * The hammer fix: with the feature on and the block installed, every one of
     * the 16 metadata variants must read back as tool=pickaxe AND level=0. The
     * level matters as much as the tool: ForgeHooks.canHarvestBlock compares it, so
     * a pickaxe tool with a level above 0 would not let a level-0 pickaxe drop it.
     * A missing block is an honest SKIP, never a pass.
     */
    private void checkGreenscreenHammer(Toggles toggles) {
        if (!toggles.featureEnabled(GreenscreenHammerFeature.ID)) {
            Patchee.LOG.info("[SelfTest] SKIP greenscreenhammer — feature disabled in config");
            return;
        }
        Block block = Block.getBlockFromName(GreenscreenHammerFeature.REGISTRY_NAME);
        if (block == null) {
            Patchee.LOG.info("[SelfTest] SKIP greenscreenhammer — ExtraUtilities:greenscreen not found");
            return;
        }
        try {
            int marked = 0;
            StringBuilder misses = new StringBuilder();
            for (int meta = 0; meta < GreenscreenHammerFeature.META_COUNT; meta++) {
                String tool = block.getHarvestTool(meta);
                int level = block.getHarvestLevel(meta);
                if (GreenscreenHammerFeature.PICKAXE.equals(tool) && level == GreenscreenHammerFeature.PICKAXE_LEVEL) {
                    marked++;
                } else {
                    misses.append(" meta ")
                        .append(meta)
                        .append("=tool:")
                        .append(tool)
                        .append("/level:")
                        .append(level);
                }
            }
            check(
                "greenscreenhammer: " + marked
                    + "/"
                    + GreenscreenHammerFeature.META_COUNT
                    + " metas pickaxe level 0"
                    + misses,
                marked == GreenscreenHammerFeature.META_COUNT);
        } catch (Exception | LinkageError failure) {
            Patchee.LOG.error("[SelfTest] FAIL greenscreenhammer setup crashed", failure);
            failed++;
        }
    }

    // ---- 5. Twilight Forest arctic fur break speed (ArcticFurBreak) -------

    private void checkArcticFurBreak(Toggles toggles) {
        if (!toggles.featureEnabled(ArcticFurBreakFeature.ID)) {
            Patchee.LOG.info("[SelfTest] SKIP arcticfurbreak — feature disabled in config");
            return;
        }
        if (!Loader.isModLoaded("TwilightForest")) {
            Patchee.LOG.info("[SelfTest] SKIP arcticfurbreak — Twilight Forest is not installed");
            return;
        }
        try {
            Class<?> tfBlocks = Class.forName("twilightforest.block.TFBlocks");
            Block fur = staticBlockOrNull(tfBlocks, "arcticFurStorage");
            // The storage types are separate block instances, not metadata
            // variants: the field name is the arctic fur block and its class is
            // BlockTFCompressed. See ArcticFurBreakFeature for the evidence.
            check(
                "arctic fur break floor: arctic fur block found",
                fur != null && "twilightforest.block.BlockTFCompressed".equals(
                    fur.getClass()
                        .getName()));
        } catch (Exception | LinkageError e) {
            Patchee.LOG.error("[SelfTest] FAIL arctic fur break floor setup crashed", e);
            failed++;
        }
    }

    // ---- 6. FinalCastleBreak (Twilight Forest castle + thorn wall) --------

    /**
     * The castle/thorn feature: the three blocks and the Glacier achievement must
     * resolve, and the class-load behaviour patch must really have applied to
     * <b>both</b> target classes — a bare "the classes exist" probe is not enough,
     * because the transformer hands an unrecognised shape back untouched, and one
     * patched half must not stand in for the other. The break-speed handler is
     * registered by the same arm step the ARMED flag comes from.
     */
    private void checkFinalCastleBreak(Toggles toggles) {
        if (!toggles.featureEnabled(FinalCastleBreakFeature.ID)) {
            Patchee.LOG.info("[SelfTest] SKIP finalcastlebreak — feature disabled in config");
            return;
        }
        if (!Loader.isModLoaded("TwilightForest")) {
            Patchee.LOG.info("[SelfTest] SKIP finalcastlebreak — Twilight Forest is not installed");
            return;
        }
        try {
            Class<?> tfBlocks = Class.forName("twilightforest.block.TFBlocks");
            int found = 0;
            for (String name : FinalCastleBreakFeature.BLOCK_FIELDS) {
                if (staticBlockOrNull(tfBlocks, name) != null) {
                    found++;
                }
            }
            Class<?> page = Class.forName("twilightforest.TFAchievementPage");
            Field field = page.getDeclaredField("twilightProgressGlacier");
            field.setAccessible(true);
            boolean gateFound = field.get(null) instanceof Achievement;
            // Both halves are required: a boot where only one target class was
            // patched is not a working feature, so a bare patchApplied() would
            // hide the inert half.
            boolean castle = FinalCastleBreak.patchedCastle();
            boolean thorns = FinalCastleBreak.patchedThorns();
            check(
                "finalcastlebreak: " + found
                    + "/"
                    + FinalCastleBreakFeature.BLOCK_FIELDS.length
                    + " fast-break blocks, Glacier achievement "
                    + (gateFound ? "found" : "missing")
                    + ", class-load patch castle "
                    + (castle ? "applied" : "NOT applied")
                    + ", thorns "
                    + (thorns ? "applied" : "NOT applied"),
                found == FinalCastleBreakFeature.BLOCK_FIELDS.length && gateFound && castle && thorns);
        } catch (Exception | LinkageError e) {
            Patchee.LOG.error("[SelfTest] FAIL finalcastlebreak setup crashed", e);
            failed++;
        }
    }

    // ---- 8. EnrichedFertilizerRecipe (old CropsNH fertilizer recipe) ------

    /**
     * The old enriched fertilizer recipe: CropsNH and GregTech must be present,
     * the feature must be on, and the holder's own self-check must read the old
     * recipe back out of both the Chemical Reactor and the Large Chemical Reactor
     * recipe maps. The holder is reached by reflection so this class keeps no
     * GregTech linkage; a holder that is absent (GregTech missing) is a skip.
     */
    private void checkEnrichedFertilizerRecipe(Toggles toggles) {
        if (!toggles.featureEnabled(EnrichedFertilizerRecipeFeature.ID)) {
            Patchee.LOG.info("[SelfTest] SKIP enrichedfertilizerrecipe — feature disabled in config");
            return;
        }
        if (!Loader.isModLoaded("cropsnh") || !Loader.isModLoaded("gregtech")) {
            Patchee.LOG.info("[SelfTest] SKIP enrichedfertilizerrecipe — CropsNH or GregTech is not installed");
            return;
        }
        try {
            Class<?> holder = Class.forName("com.jointspaceforce.patchee.features.EnrichedFertilizerRecipe");
            Method selfTest = holder.getMethod("selfTest");
            Object result = selfTest.invoke(null);
            if (result == null) {
                Patchee.LOG.info("[SelfTest] SKIP enrichedfertilizerrecipe — CropsNH is not installed");
                return;
            }
            String line = String.valueOf(result);
            check(line, line.startsWith("PASS"));
        } catch (Exception | LinkageError e) {
            Patchee.LOG.error("[SelfTest] FAIL enrichedfertilizerrecipe setup crashed", e);
            failed++;
        }
    }

    // ---- 8b. FlintBlockCompressorRecipe (9 flint -> Chisel Block of Flint) --

    /**
     * The flint block compressor recipe: GregTech and Chisel must be present, the
     * feature must be on, and the holder's own self-check must read the
     * 9-flint -> Block of Flint recipe back out of the Compressor recipe map and
     * reports the EU/t and duration it carries. The holder is reached by reflection so this class
     * keeps no GregTech linkage; a holder that is absent (GregTech missing) is a
     * skip.
     */
    private void checkFlintBlockCompressorRecipe(Toggles toggles) {
        if (!toggles.featureEnabled(FlintBlockCompressorRecipeFeature.ID)) {
            Patchee.LOG.info("[SelfTest] SKIP flintblockcompressorrecipe - feature disabled in config");
            return;
        }
        if (!Loader.isModLoaded("chisel") || !Loader.isModLoaded("gregtech")) {
            Patchee.LOG.info("[SelfTest] SKIP flintblockcompressorrecipe - Chisel or GregTech is not installed");
            return;
        }
        try {
            Class<?> holder = Class.forName("com.jointspaceforce.patchee.features.FlintBlockCompressorRecipe");
            Method selfTest = holder.getMethod("selfTest");
            Object result = selfTest.invoke(null);
            if (result == null) {
                Patchee.LOG.info("[SelfTest] SKIP flintblockcompressorrecipe - Chisel is not installed");
                return;
            }
            String line = String.valueOf(result);
            String detail = line.indexOf(' ') >= 0 ? line.substring(line.indexOf(' ') + 1)
                .trim() : line;
            check("flintblockcompressorrecipe - " + detail, line.startsWith("PASS"));
        } catch (Exception | LinkageError e) {
            Patchee.LOG.error("[SelfTest] FAIL flintblockcompressorrecipe setup crashed", e);
            failed++;
        }
    }

    // ---- 7. TeamChunkCap (ServerUtilities team chunk limits) --------------

    /** ServerUtilities' own team-limit class and the two per-rank permission nodes it sums. */
    private static final String SU_DATA_CLASS = "serverutils.data.ServerUtilitiesTeamData";
    private static final String SU_CLAIMS_NODE = "serverutilities.claims.max_chunks";
    private static final String SU_LOADS_NODE = "serverutilities.chunkloader.max_chunks";

    /** Enough members that their per-player limits sum past one member's own number. */
    private static final int CAP_TEST_MEMBERS = 16;

    /**
     * The team-limit rule, checked against ServerUtilities' own live objects: a
     * multi-member team must be answered its best member's own per-rank limit (not
     * the members' sum), a single-player team must be answered its own number, and
     * the same server-side code that refuses a claim must refuse claims past that
     * number — with the feature switched off, the raw per-member sum must come
     * back untouched.
     *
     * <p>
     * Everything is reached by reflection (Patchee keeps no dependency on
     * ServerUtilities), and only through fields and constructors where a method
     * lookup would resolve a signature list Patchee does not own.
     */
    private void checkTeamChunkCap(Toggles toggles) {
        if (FMLCommonHandler.instance()
            .getSide() != Side.SERVER) {
            Patchee.LOG.info("[SelfTest] SKIP teamchunkcap — server-side feature, this is a client");
            return;
        }
        if (!toggles.featureEnabled(TeamChunkCapFeature.ID)) {
            Patchee.LOG.info(
                "[SelfTest] teamchunkcap — feature disabled in config, so nothing applies; ServerUtilities' own totals stand (see the line below)");
        }
        Class<?> claimedChunks;
        try {
            claimedChunks = Class.forName("serverutils.data.ClaimedChunks");
        } catch (ClassNotFoundException | LinkageError absent) {
            Patchee.LOG.info("[SelfTest] SKIP teamchunkcap — ServerUtilities is not installed");
            return;
        }

        Object instance;
        try {
            instance = claimedChunks.getField("instance")
                .get(null);
        } catch (Throwable unreachable) {
            failed++;
            Patchee.LOG.error(
                "[SelfTest] FAIL teamchunkcap — could not reach ServerUtilities' claimed-chunks state",
                unreachable);
            return;
        }
        if (instance == null) {
            Patchee.LOG.info(
                "[SelfTest] SKIP teamchunkcap — chunk claiming is switched off on this server (ClaimedChunks.instance is null)");
            return;
        }

        try {
            Object universe = claimedChunks.getField("universe")
                .get(instance);
            Class<?> universeClass = universe.getClass();
            @SuppressWarnings("unchecked")
            Map<Object, Object> players = (Map<Object, Object>) universeClass.getField("players")
                .get(universe);

            Class<?> teamTypeClass = Class.forName("serverutils.lib.data.TeamType");
            Object serverType = enumValue(teamTypeClass, "SERVER_NO_SAVE");
            Class<?> teamClass = Class.forName("serverutils.lib.data.ForgeTeam");
            Class<?> playerClass = Class.forName("serverutils.lib.data.ForgePlayer");
            Class<?> dataClass = Class.forName(SU_DATA_CLASS);
            Class<?> posClass = Class.forName("serverutils.lib.math.ChunkDimPos");

            java.lang.reflect.Constructor<?> teamCtor = teamClass
                .getConstructor(universeClass, short.class, String.class, teamTypeClass);
            java.lang.reflect.Constructor<?> playerCtor = playerClass
                .getConstructor(universeClass, java.util.UUID.class, String.class);
            java.lang.reflect.Field playerTeam = playerClass.getField("team");
            java.lang.reflect.Field playerProfile = playerClass.getField("profile");
            java.lang.reflect.Method rankConfig = playerClass.getMethod("getRankConfig", String.class);
            java.lang.reflect.Method getData = dataClass.getMethod("get", teamClass);
            java.lang.reflect.Method maxClaim = dataClass.getMethod("getMaxClaimChunks");
            java.lang.reflect.Method maxLoad = dataClass.getMethod("getMaxChunkloaderChunks");
            java.lang.reflect.Constructor<?> posCtor = posClass.getConstructor(int.class, int.class, int.class);
            java.lang.reflect.Method claimChunk = claimedChunks
                .getMethod("claimChunk", playerClass, posClass, boolean.class);

            // a lone player, and a team big enough that ServerUtilities' per-member
            // sum is past one member's own number
            ForgeTeamProbe solo = team(
                teamClass,
                teamCtor,
                universe,
                serverType,
                "captest-solo",
                1,
                players,
                playerCtor,
                playerTeam,
                playerProfile);
            ForgeTeamProbe big = team(
                teamClass,
                teamCtor,
                universe,
                serverType,
                "captest-team",
                CAP_TEST_MEMBERS,
                players,
                playerCtor,
                playerTeam,
                playerProfile);

            int soloClaims = (Integer) maxClaim.invoke(getData.invoke(null, solo.team));
            int soloLoads = (Integer) maxLoad.invoke(getData.invoke(null, solo.team));
            int bigClaims = (Integer) maxClaim.invoke(getData.invoke(null, big.team));
            int bigLoads = (Integer) maxLoad.invoke(getData.invoke(null, big.team));

            int soloRawClaims = rankValue(rankConfig, solo.firstMember, SU_CLAIMS_NODE);
            int bigRawClaims = rankValue(rankConfig, big.firstMember, SU_CLAIMS_NODE) * CAP_TEST_MEMBERS;
            int bigRawLoads = rankValue(rankConfig, big.firstMember, SU_LOADS_NODE) * CAP_TEST_MEMBERS;
            // the rule's answer for the big team: its best member's own per-rank limit
            int bestClaims = rankValue(rankConfig, big.firstMember, SU_CLAIMS_NODE);
            int bestLoads = rankValue(rankConfig, big.firstMember, SU_LOADS_NODE);

            if (soloClaims < 0) {
                Patchee.LOG.info(
                    "[SelfTest] SKIP teamchunkcap — ServerUtilities answered {} (claimed chunks are not active in this world)",
                    soloClaims);
                return;
            }

            Patchee.LOG.info(
                "[SelfTest] teamchunkcap observed: 1-member team raw {} claims, {}-member team raw {} claims / {} loaded, best member {} / {}",
                soloRawClaims,
                CAP_TEST_MEMBERS,
                bigRawClaims,
                bigRawLoads,
                bestClaims,
                bestLoads);

            if (!toggles.featureEnabled(TeamChunkCapFeature.ID)) {
                // Switched off means the class was not patched at all: the raw,
                // per-member totals are what ServerUtilities serves.
                Patchee.LOG.info(
                    "[SelfTest] SKIP teamchunkcap checks — feature off: the {}-member team is served ServerUtilities' own {} claims / {} loaded (the sums stand)",
                    CAP_TEST_MEMBERS,
                    bigClaims,
                    bigLoads);
                return;
            }

            // (c) a solo team: the sum already is the member's own number
            check(
                "teamchunkcap solo team untouched: raw " + soloRawClaims + " claims -> " + soloClaims + " claims",
                soloClaims == soloRawClaims);
            check(
                "teamchunkcap solo team untouched: raw " + rankValue(rankConfig, solo.firstMember, SU_LOADS_NODE)
                    + " loaded -> "
                    + soloLoads,
                soloLoads == rankValue(rankConfig, solo.firstMember, SU_LOADS_NODE));

            // (b) the multi-member team is answered its best member's own number
            check(
                "teamchunkcap " + CAP_TEST_MEMBERS
                    + "-member team gets its best member: raw "
                    + bigRawClaims
                    + " claims -> "
                    + bigClaims
                    + " claims (best member "
                    + bestClaims
                    + ")",
                bigClaims == bestClaims);
            check(
                "teamchunkcap " + CAP_TEST_MEMBERS
                    + "-member team gets its best member: raw "
                    + bigRawLoads
                    + " loaded -> "
                    + bigLoads
                    + " loaded (best member "
                    + bestLoads
                    + ")",
                bigLoads == bestLoads);

            // (a) the server's own claim code refuses past the team's number
            ClaimSweep sweep = sweepClaims(claimChunk, posCtor, instance, big, bestClaims);
            if (sweep.dimensionBlocked) {
                Patchee.LOG.info(
                    "[SelfTest] SKIP teamchunkcap claim sweep — claiming is blocked in the dimensions this check tried");
            } else {
                check(
                    "teamchunkcap claim sweep: " + sweep.accepted
                        + " claim(s) accepted, then "
                        + sweep.refusal
                        + " (best member "
                        + bestClaims
                        + ")",
                    sweep.accepted == bestClaims && "NO_POWER".equals(sweep.refusal));
            }
        } catch (Exception | LinkageError broken) {
            failed++;
            Patchee.LOG.error("[SelfTest] FAIL teamchunkcap — the live check crashed", broken);
        }
    }

    /** One made team, with its members registered in ServerUtilities' player map. */
    private static final class ForgeTeamProbe {

        private final Object team;
        private final Object firstMember;

        private ForgeTeamProbe(Object team, Object firstMember) {
            this.team = team;
            this.firstMember = firstMember;
        }
    }

    /** What one claim sweep saw. */
    private static final class ClaimSweep {

        private int accepted;
        private String refusal = "none";
        private boolean dimensionBlocked;

        private ClaimSweep() {}
    }

    /** Builds a team of {@code members} plain (non-op) players. */
    private static ForgeTeamProbe team(Class<?> teamClass, java.lang.reflect.Constructor<?> teamCtor, Object universe,
        Object serverType, String name, int members, Map<Object, Object> players,
        java.lang.reflect.Constructor<?> playerCtor, java.lang.reflect.Field playerTeam,
        java.lang.reflect.Field playerProfile) throws Exception {
        short uid = (short) (20000 + Math.abs(name.hashCode() % 10000));
        Object team = teamCtor.newInstance(universe, uid, name, serverType);
        Object first = null;
        for (int i = 0; i < members; i++) {
            java.util.UUID id = java.util.UUID.randomUUID();
            Object player = playerCtor.newInstance(universe, id, name + "-m" + i);
            playerTeam.set(player, team);
            players.put(universeUuid(playerProfile, player), player);
            if (first == null) {
                first = player;
            }
        }
        return new ForgeTeamProbe(team, first);
    }

    /** The player's own UUID, so the player map key and the profile agree. */
    private static Object universeUuid(java.lang.reflect.Field playerProfile, Object player) throws Exception {
        Object profile = playerProfile.get(player);
        return Class.forName("com.mojang.authlib.GameProfile")
            .getMethod("getId")
            .invoke(profile);
    }

    /** A rank config value as an int, e.g. 100 for a plain player. */
    private static int rankValue(java.lang.reflect.Method rankConfig, Object player, String node) throws Exception {
        Object value = rankConfig.invoke(player, node);
        return (Integer) value.getClass()
            .getMethod("getInt")
            .invoke(value);
    }

    /**
     * Claims chunks with ServerUtilities' own method until it refuses, and reports
     * how many it accepted. Dimensions that are blocked are skipped, so the sweep
     * runs in a dimension where claiming is allowed.
     */
    private static ClaimSweep sweepClaims(java.lang.reflect.Method claimChunk, java.lang.reflect.Constructor<?> posCtor,
        Object instance, ForgeTeamProbe probe, int cap) throws Exception {
        ClaimSweep sweep = new ClaimSweep();
        int[] dims = { 0, 1, -1, 7 };
        Object dim = null;
        for (int candidate : dims) {
            Object pos = posCtor.newInstance(0, 0, candidate);
            Object result = claimChunk.invoke(instance, probe.firstMember, pos, Boolean.TRUE);
            if ("SUCCESS".equals(String.valueOf(result))) {
                sweep.accepted = 1;
                dim = candidate;
                break;
            }
            if (!"DIMENSION_BLOCKED".equals(String.valueOf(result))) {
                sweep.refusal = String.valueOf(result);
                return sweep;
            }
        }
        if (dim == null) {
            sweep.dimensionBlocked = true;
            return sweep;
        }
        int attempted = 0;
        // Keep going one attempt past the cap: the refusal is the point of the sweep.
        while (attempted < cap + 2) {
            attempted++;
            Object pos = posCtor.newInstance(attempted * 7, 100, (Integer) dim);
            Object result = claimChunk.invoke(instance, probe.firstMember, pos, Boolean.TRUE);
            String name = String.valueOf(result);
            if ("SUCCESS".equals(name)) {
                sweep.accepted++;
            } else {
                sweep.refusal = name;
                return sweep;
            }
        }
        return sweep;
    }

    /**
     * A real player on the server world, for {@link Container#slotClick}. It is
     * not added to the player list and never ticked: the click path only needs
     * the player's own inventory and world.
     */
    private static EntityPlayer selfTestPlayer() {
        MinecraftServer server = FMLCommonHandler.instance()
            .getMinecraftServerInstance();
        if (server == null) {
            throw new IllegalStateException("no server instance");
        }
        WorldServer world = server.worldServerForDimension(0);
        return new EntityPlayerMP(
            server,
            world,
            new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(), "PatcheeSelfTest"),
            new ItemInWorldManager(world));
    }

    /**
     * The Fish Trap check: the real Container.slotClick(slot, 0, 1, player) path
     * must drive shift-click both ways — bait into slot 18 and fish out to the
     * player — and must refuse to put a non-bait stack in the bait slot. When the
     * sorter is installed the trap must be a valid sortable container with
     * exactly the 18 output slots as its one group, and the sorter's own insert
     * path must route bait into slot 18 and refuse anything else. Reflection
     * only: neither mod is a compile dependency.
     */
    private void checkFishTrapMoves(Toggles toggles) {
        Class<?> tileClass;
        try {
            tileClass = Class.forName("com.pam.harvestcraft.TileEntityPamFishTrap");
        } catch (ClassNotFoundException | LinkageError absent) {
            Patchee.LOG.info("[SelfTest] SKIP fishtrapmoves - Pam's HarvestCraft is not installed");
            return;
        }

        try {
            Object tile = tileClass.getDeclaredConstructor()
                .newInstance();
            Class<?> containerClass = Class.forName("com.pam.harvestcraft.ContainerPamFishTrap");
            // A real shift-click is a client packet that the server runs against
            // the player who sent it. The old check passed a null player straight
            // to transferStackInSlot, which is not the path a click takes; drive
            // the same Container.slotClick(slot, button=0, mode=1, player) the
            // server runs instead.
            EntityPlayer player = selfTestPlayer();
            InventoryPlayer inv = player.inventory;
            Container container = (Container) containerClass.getConstructor(InventoryPlayer.class, tileClass)
                .newInstance(inv, tile);

            Class<?> registry = Class.forName("com.pam.harvestcraft.ItemRegistry");
            Object rawBait = registry.getField("fishtrapbaitItem")
                .get(null);
            if (!(rawBait instanceof Item)) {
                check("fishtrap bait item resolves", false);
                return;
            }
            Item bait = (Item) rawBait;
            IInventory trapInventory = (IInventory) tile;

            // (a) shift-click bait from player main index 9 (slot 19) into slot 18
            inv.mainInventory[9] = new ItemStack(bait, 2);
            container.slotClick(19, 0, 1, player);
            ItemStack baitSlot = trapInventory.getStackInSlot(18);
            check(
                "fishtrap shift-click puts bait in slot 18",
                baitSlot != null && baitSlot.getItem() == bait
                    && baitSlot.stackSize == 2
                    && inv.mainInventory[9] == null);

            // (b) shift-click fish (slot 0) out to the player inventory
            trapInventory.setInventorySlotContents(0, new ItemStack(Items.apple, 3));
            container.slotClick(0, 0, 1, player);
            int apples = 0;
            for (ItemStack stack : inv.mainInventory) {
                if (stack != null && stack.getItem() == Items.apple) {
                    apples += stack.stackSize;
                }
            }
            check(
                "fishtrap shift-click moves results to the player",
                trapInventory.getStackInSlot(0) == null && apples == 3);

            // Negative control: put a non-bait stack on the cursor and click it
            // straight onto the bait slot. SlotPamFishTrap.isItemValid must
            // refuse it, so neither the slot nor the cursor may change.
            trapInventory.setInventorySlotContents(18, null);
            inv.setItemStack(new ItemStack(Items.apple, 2));
            container.slotClick(18, 0, 0, player);
            ItemStack stillOnCursor = inv.getItemStack();
            check(
                "fishtrap click refuses non-bait in slot 18",
                trapInventory.getStackInSlot(18) == null && stillOnCursor != null
                    && stillOnCursor.getItem() == Items.apple
                    && stillOnCursor.stackSize == 2);
            inv.setItemStack(null);

            if (!toggles.featureEnabled(FishTrapMovesFeature.ID)) {
                Patchee.LOG.info("[SelfTest] SKIP fishtrapmoves - feature disabled in config");
                return;
            }
            // (c) the sorter half, only when InventoryBogoSorter is installed
            Class<?> bogoApi;
            try {
                bogoApi = Class.forName("com.cleanroommc.bogosorter.BogoSortAPI");
            } catch (ClassNotFoundException | LinkageError absent) {
                Patchee.LOG.info("[SelfTest] SKIP fishtrapmoves sorter half - InventoryBogoSorter is not installed");
                return;
            }
            boolean sortable = (Boolean) bogoApi.getMethod("isValidSortable", Container.class)
                .invoke(null, container);
            Class<?> contextClass = Class.forName("com.cleanroommc.bogosorter.common.sort.GuiSortingContext");
            Object sortingContext = contextClass.getMethod("create", Container.class)
                .invoke(null, container);
            Object group = contextClass.getMethod("getNonPlayerSlotGroup")
                .invoke(sortingContext);
            int groupSize = -1;
            List<?> groupSlots = null;
            if (group != null) {
                Object slots = group.getClass()
                    .getMethod("getSlots")
                    .invoke(group);
                if (slots instanceof List) {
                    groupSlots = (List<?>) slots;
                    groupSize = groupSlots.size();
                }
            }
            check("fishtrap is sortable", sortable);
            check("fishtrap sort group has the 18 outputs", groupSize == 18);

            // The headline behaviour: BogoSorter's own static insert path must
            // route bait into slot 18 even though it is outside the sort group.
            // If the custom insertable is not registered, this check fails.
            if (groupSlots == null) {
                check("fishtrap sorter insert puts bait in slot 18", false);
                check("fishtrap sorter insert refuses non-bait", false);
                return;
            }
            Method insert = bogoApi.getMethod("insert", Container.class, List.class, ItemStack.class);

            trapInventory.setInventorySlotContents(18, null);
            Object remainder = insert.invoke(null, container, groupSlots, new ItemStack(bait, 2));
            ItemStack insertedBait = trapInventory.getStackInSlot(18);
            boolean outputsEmpty = true;
            for (int i = 0; i < 18; i++) {
                if (trapInventory.getStackInSlot(i) != null) {
                    outputsEmpty = false;
                    break;
                }
            }
            check(
                "fishtrap sorter insert puts bait in slot 18",
                remainder == null && insertedBait != null
                    && insertedBait.getItem() == bait
                    && insertedBait.stackSize == 2
                    && outputsEmpty);

            // Negative case: the insertable must refuse a non-bait stack and
            // leave the outputs alone.
            trapInventory.setInventorySlotContents(18, null);
            ItemStack refusedApples = new ItemStack(Items.apple, 2);
            Object refused = insert.invoke(null, container, groupSlots, refusedApples);
            check(
                "fishtrap sorter insert refuses non-bait",
                trapInventory.getStackInSlot(18) == null && refused instanceof ItemStack
                    && ((ItemStack) refused).getItem() == Items.apple
                    && ((ItemStack) refused).stackSize == 2);
        } catch (Exception | LinkageError failure) {
            Patchee.LOG.error("[SelfTest] FAIL fishtrapmoves check crashed", failure);
            failed++;
        }
    }

    /**
     * The GT++ fish-trap check. Builds nothing world-bound: GT++'s container
     * constructor calls openInventory() and needs a live world, so the check
     * proves the patch from the loaded class ({@link FishTrapShiftClick#applied()},
     * {@link FishTrapShiftClick#declaresHook(Class)}) plus the trap inventory
     * size and the slot type. The sorter is only noted: with GT++ but no
     * InventoryBogoSorter the shift-click half still works, so a missing sorter
     * is one log line, never a SKIP. A missing GT++ stays a SKIP; reflection
     * only, because neither mod is a compile dependency.
     */
    private void checkGtppFishTrap(Toggles toggles) {
        if (!toggles.featureEnabled(GtppFishTrapFeature.ID)) {
            Patchee.LOG.info("[SelfTest] SKIP gtppfishtrap - feature disabled in config");
            return;
        }
        Class<?> containerClass;
        try {
            containerClass = Class.forName("gtPlusPlus.core.container.ContainerFishTrap");
        } catch (ClassNotFoundException | LinkageError absent) {
            Patchee.LOG.info("[SelfTest] SKIP gtppfishtrap - GT++ is not installed");
            return;
        }
        try {
            Class.forName("com.cleanroommc.bogosorter.BogoSortAPI");
        } catch (ClassNotFoundException | LinkageError absent) {
            Patchee.LOG
                .info("[SelfTest] gtppfishtrap - InventoryBogoSorter is not installed, sorter hotkeys not checked");
        }
        try {
            Class<?> inventoryClass = Class.forName("gtPlusPlus.core.inventories.InventoryFishTrap");
            Class<?> slotClass = Class.forName("gtPlusPlus.core.slots.SlotNoInput");
            check(
                "gtppfishtrap: shift-click hook installed, trap inventory is 15 slots and its slot type refuses input",
                gtppFishTrapHealthy(containerClass, inventoryClass, slotClass));
        } catch (Exception | LinkageError failure) {
            Patchee.LOG.error("[SelfTest] FAIL gtppfishtrap check crashed", failure);
            failed++;
        }
    }

    /**
     * The GT++ fish-trap self-check. Builds nothing world-bound: GT++'s container
     * constructor calls openInventory() and needs a live world, so this checks the
     * trap inventory size and the slot type instead. Package-private so a test can
     * prove both outcomes without a server.
     */
    static boolean gtppFishTrapHealthy(Class<?> containerClass, Class<?> inventoryClass, Class<?> slotClass) {
        try {
            int size = inventoryClass.getField("INV_SIZE")
                .getInt(null);
            Object inventory = inventoryClass.getDeclaredConstructor()
                .newInstance();
            if (!(inventory instanceof IInventory)) {
                return false;
            }
            Slot slot = (Slot) slotClass.getConstructor(IInventory.class, int.class, int.class, int.class)
                .newInstance(inventory, 0, 0, 0);
            boolean refuses = !slot.isItemValid(new ItemStack(Items.fish)) && slot.getSlotStackLimit() == 0;
            return FishTrapShiftClick.applied() && FishTrapShiftClick.declaresHook(containerClass)
                && size == FishTrapShiftClick.TRAP_SLOTS
                && refuses;
        } catch (Exception | LinkageError failure) {
            Patchee.LOG.error("[SelfTest] FAIL gtppfishtrap check crashed", failure);
            return false;
        }
    }

    /**
     * The glass-cut fix: Blood Arsenal's own potion must have been read (the
     * feature is ARMED), vanilla glass must still read as glass, the armour rule
     * must both allow a bare player and suppress an armoured one, and — when
     * Chisel is installed — {@code chisel:technical2} must be a {@code BlockGlass}
     * that the rule names as non-glass. That last half is the whole point of the
     * fix, so a missing Chisel is reported as a skip instead of a pass.
     */
    private void checkGlassBreak(Toggles toggles) {
        if (!toggles.featureEnabled(GlassBreakFeature.ID)) {
            Patchee.LOG.info("[SelfTest] SKIP glassbreak - feature disabled in config");
            return;
        }
        if (FMLCommonHandler.instance()
            .getSide() != Side.SERVER) {
            Patchee.LOG.info("[SelfTest] SKIP glassbreak - server-side feature, this is a client");
            return;
        }
        if (!Loader.isModLoaded("BloodArsenal")) {
            Patchee.LOG.info("[SelfTest] SKIP glassbreak - Blood Arsenal is not installed");
            return;
        }
        try {
            String line = GlassBreak.selfCheck();
            String detail = line.indexOf(' ') >= 0 ? line.substring(line.indexOf(' ') + 1)
                .trim() : line;
            boolean ok = line.startsWith("PASS") && GlassBreak.active();
            if (line.startsWith("PASS") && !GlassBreak.active()) {
                detail = "the rule is right but the fix is not armed - " + detail;
            }
            check("glassbreak - " + detail, ok);
        } catch (Exception | LinkageError failure) {
            Patchee.LOG.error("[SelfTest] FAIL glassbreak - the check crashed", failure);
            failed++;
        }
    }

    // ---- 12. PickRank (/pickrank command) ---------------------------------

    /**
     * The command must be in the server's command map and ServerUtilities' live
     * ranks must be readable. Runs on the first tick, after FMLServerStartingEvent
     * registered it. A missing or inactive ServerUtilities is a SKIP, never a FAIL.
     */
    private void checkPickRank(Toggles toggles) {
        if (FMLCommonHandler.instance()
            .getSide() != Side.SERVER) {
            Patchee.LOG.info("[SelfTest] SKIP pickrank — server-side feature, this is a client");
            return;
        }
        if (!toggles.featureEnabled(PickRankFeature.ID)) {
            Patchee.LOG.info("[SelfTest] SKIP pickrank — feature disabled in config");
            return;
        }
        Class<?> ranksClass;
        try {
            ranksClass = Class.forName("serverutils.ranks.Ranks");
        } catch (ClassNotFoundException | LinkageError absent) {
            Patchee.LOG.info("[SelfTest] SKIP pickrank — ServerUtilities is not installed");
            return;
        }
        try {
            boolean active = Boolean.TRUE.equals(
                ranksClass.getMethod("isActive")
                    .invoke(null));
            if (!active) {
                Patchee.LOG.info("[SelfTest] SKIP pickrank — ServerUtilities ranks are not active");
                return;
            }
            Object ranks = ranksClass.getField("INSTANCE")
                .get(null);
            boolean backendReady = new ServerUtilitiesRankBackend(new Reflective()).available();
            Map<?, ?> commands = MinecraftServer.getServer()
                .getCommandManager()
                .getCommands();
            boolean registered = commands.containsKey(PickRank.COMMAND);
            int rankCount = ((java.util.Collection<?>) ranksClass.getMethod("getRankNames", boolean.class)
                .invoke(ranks, false)).size();
            Object defaultRank = ranksClass.getMethod("getDefaultPlayerRank")
                .invoke(ranks);
            String format = defaultRank == null ? ""
                : (String) Class.forName("serverutils.ranks.Rank")
                    .getMethod("getPermission", String.class)
                    .invoke(defaultRank, PickRank.NODE);
            check(
                "pickrank — /pickrank registered=" + registered
                    + ", backend="
                    + (backendReady ? "ready" : "NOT READY")
                    + ", "
                    + rankCount
                    + " rank(s), default player tag "
                    + (format == null || format.isEmpty() ? "none" : "present"),
                registered && backendReady && ranks != null && rankCount > 0);
        } catch (Exception | LinkageError broken) {
            Patchee.LOG.error("[SelfTest] FAIL pickrank — the live check crashed", broken);
            failed++;
        }
    }

    // ---- 13. EndFightReset (/resetendfight command) -----------------------

    /**
     * The command must be in the server's command map and HEE's live fight save
     * must be readable. Runs on the first tick, after FMLServerStartingEvent
     * registered it. A missing or disabled HEE is a SKIP, never a FAIL.
     */
    private void checkEndFightReset(Toggles toggles) {
        if (FMLCommonHandler.instance()
            .getSide() != Side.SERVER) {
            Patchee.LOG.info("[SelfTest] SKIP endfightreset — server-side feature, this is a client");
            return;
        }
        if (!toggles.featureEnabled(EndFightResetFeature.ID)) {
            Patchee.LOG.info("[SelfTest] SKIP endfightreset — feature disabled in config");
            return;
        }
        if (!EndFightResetFeature.heePresent()) {
            Patchee.LOG.info("[SelfTest] SKIP endfightreset — Hardcore Ender Expansion is not installed");
            return;
        }
        try {
            Map<?, ?> commands = MinecraftServer.getServer()
                .getCommandManager()
                .getCommands();
            boolean registered = commands.containsKey(EndFightReset.COMMAND);
            Object save = Class.forName("chylex.hee.system.savedata.WorldDataHandler")
                .getMethod("get", Class.class)
                .invoke(null, Class.forName("chylex.hee.system.savedata.types.DragonSavefile"));
            int tracked = (Integer) save.getClass()
                .getMethod("countCrystals")
                .invoke(save);
            check(
                "endfightreset — /resetendfight registered=" + registered
                    + ", HEE=present, "
                    + tracked
                    + " crystal key(s) tracked",
                registered);
        } catch (Exception | LinkageError broken) {
            Patchee.LOG.error("[SelfTest] FAIL endfightreset — the live check crashed", broken);
            failed++;
        }
    }

    /** One enum constant by name, or {@code null}. */
    private static Object enumValue(Class<?> type, String name) {
        for (Object constant : type.getEnumConstants()) {
            if (String.valueOf(constant)
                .equals(name)) {
                return constant;
            }
        }
        return null;
    }

    /** A declared static {@code Block} field of {@code owner}, or {@code null} when it is not one. */
    private static Block staticBlockOrNull(Class<?> owner, String name) {
        try {
            Field field = owner.getDeclaredField(name);
            field.setAccessible(true);
            Object value = field.get(null);
            return value instanceof Block ? (Block) value : null;
        } catch (NoSuchFieldException | IllegalAccessException absent) {
            return null;
        }
    }

    private static String readUtf8(File file) throws IOException {
        StringBuilder text = new StringBuilder();
        BufferedReader reader = new BufferedReader(
            new InputStreamReader(new FileInputStream(file), StandardCharsets.UTF_8));
        try {
            String line;
            while ((line = reader.readLine()) != null) {
                text.append(line)
                    .append('\n');
            }
        } finally {
            reader.close();
        }
        return text.toString();
    }

    // ---- 14. PrimordialPearlSeedRecipe (pearl -> CropsNH seed) ------------

    /**
     * The Primordial Pearl seed recipe: both mods present, the switch on, and
     * the crafting recipe list holding the one-pearl-to-seed recipe.
     */
    private void checkPrimordialPearlSeedRecipe(Toggles toggles) {
        if (!toggles.featureEnabled(PrimordialPearlSeedRecipeFeature.ID)) {
            Patchee.LOG.info("[SelfTest] SKIP primordialpearlseedrecipe - feature disabled in config");
            return;
        }
        if (!PrimordialPearlSeedRecipe.modsLoaded()) {
            Patchee.LOG.info("[SelfTest] SKIP primordialpearlseedrecipe - Thaumcraft or CropsNH is not installed");
            return;
        }
        String line = PrimordialPearlSeedRecipe.selfTest();
        if (line == null) {
            Patchee.LOG.info("[SelfTest] SKIP primordialpearlseedrecipe - Thaumcraft or CropsNH is not installed");
            return;
        }
        check(line.replaceFirst("^(PASS|FAIL)\\s+", ""), line.startsWith("PASS"));
    }

    // ---- 15. Flight hold altitude (FlightGravity / ChestplateFlight) ------

    /**
     * The flight hold rule: shift + space floors {@code motionY} at zero. The pure
     * table answers {@code 0.0}, both patches emit that store, and Galacticraft's
     * guard must give a provider declaring {@code 0.0f} the full {@code 0.08} pull
     * (GalaxySpace's Jupiter) and the Moon's {@code 0.062f} its {@code 0.018}.
     *
     * <p>
     * Zero holds because the pull is subtracted <i>after</i> the player has been moved
     * by {@code motionY}; the old hold wrote the pull at the clamp instead, and the
     * clamp can only lower the motion, so a leftover pull could still sink the player.
     *
     * <p>
     * Both patches are class-load edits, so the last line reports whether they were
     * applied or refused this boot, the same flags the boot lines read.
     */
    private void checkFlightHoldAltitude() {
        check(
            "flight hold floors motionY at 0.0: chestplate " + ChestplateFlight.hoverVerticalTarget(true, true, true)
                + ", gravisuite "
                + GraviSuiteFlightPatch.HOLD_ALTITUDE_TARGET,
            ChestplateFlight.hoverVerticalTarget(true, true, true) == 0.0f
                && ChestplateFlight.HOLD_ALTITUDE_TARGET == 0.0f
                && GraviSuiteFlightPatch.HOLD_ALTITUDE_TARGET == 0.0d);
        check(
            "flight pull, two planets (jupiter, moon): jupiter (0.0f) -> " + FlightGravity.effectivePullFor(0.0f)
                + ", moon (0.062f) -> "
                + FlightGravity.effectivePullFor(0.062f),
            flightPullCheckPasses());
        Patchee.LOG.info(
            "[SelfTest] flight hold: chestplate hold injected {}, gravity cancel patched {}, refused {}",
            ChestplateFlight.holdPatched(),
            FlightGravity.patched(),
            FlightGravity.refused());
    }

    /**
     * The predicate behind the pull line above: the zero declaration gets the full
     * {@code 0.08} and the Moon's {@code 0.062f} gets {@code 0.018}. Two planets, not
     * three — Jupiter and the Moon are what the check reads.
     *
     * <p>
     * The window is {@code 1e-6}, not {@code 1e-9}: the Moon's declaration is a
     * {@code float}, and widening {@code 0.062f} to {@code double} and subtracting it
     * from {@code 0.08} leaves {@code 0.018000001013278963}, so a 1e-9 window would
     * log FAIL on a correct build. Exposed so a test can assert the boot line and the
     * constants agree.
     */
    public static boolean flightPullCheckPasses() {
        return Math.abs(FlightGravity.effectivePullFor(0.0f) - 0.08d) < 1.0e-6
            && Math.abs(FlightGravity.effectivePullFor(0.062f) - 0.018d) < 1.0e-6;
    }
}
