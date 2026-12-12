package com.jointspaceforce.patchee;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.SidedProxy;
import cpw.mods.fml.common.event.FMLPostInitializationEvent;
import cpw.mods.fml.common.event.FMLPreInitializationEvent;
import cpw.mods.fml.common.event.FMLServerStartedEvent;
import cpw.mods.fml.common.event.FMLServerStartingEvent;

/**
 * Patchee — a small GTNH 1.7.10 addon that fixes twenty-five cross-mod annoyances
 * without editing any other mod's jar. The fixes are registered in one place,
 * {@link com.jointspaceforce.patchee.features.PatcheeFeatures}.
 *
 * <p>
 * 1. <b>JABBA Dolly × bee housings.</b> The Dolly refuses to pick up the
 * single-block crafted bee housings (Forestry Apiary, Gendustry Industrial
 * Apiary, MagicBees Magic Apiary) because Jabba's movable-class list is a
 * hardcoded static that is built once at class-init. Patchee appends those
 * classes to it at postInit ({@link com.jointspaceforce.patchee.features.DollyFeature}).
 *
 * <p>
 * 2. <b>Tinkers' Construct Mattock.</b> The mattock's shovel-material list
 * lacks sand/snow, so it digs them at hand speed. Patchee extends the static
 * array ({@link com.jointspaceforce.patchee.features.MattockFeature}). The Forge
 * "shovel" tool class is deliberately NOT claimed, so no other mod's
 * behaviour changes.
 *
 * <p>
 * 3. <b>GregTech Super Tanks and Super Chests.</b> A tank or chest with contents applies four
 * potion effects to whoever carries it, and GregTech's potion outlives the contents by up to ten
 * minutes, so Patchee clears them while the item is carried, empty or full. The server clears them
 * only for a player whose client also listed Patchee in the FML handshake; Patchee's client half
 * clears them locally. A stock client is never touched and keeps GregTech's own debuff and timer
 * ({@link com.jointspaceforce.patchee.features.SuperTankFeature}).
 *
 * <p>
 * 4. <b>VeinMiner.</b> Patchee rewrites VeinMiner's own settings at every
 * server start so only sand, clay and gravel can be vein-mined, up to 64 blocks
 * ({@link com.jointspaceforce.patchee.features.VeinConfigFeature}).
 *
 * <p>
 * 5. <b>NEI's F7 light overlay.</b> On a client that has Patchee installed the
 * overlay marks only blocks with no block light (block light 0)
 * ({@link com.jointspaceforce.patchee.features.LightOverlayFeature}).
 *
 * <p>
 * 6. <b>Twilight Forest break speeds.</b> The aurora blocks and the arctic fur
 * block get the modern break speed as a floor
 * ({@link com.jointspaceforce.patchee.features.AuroraBreakFeature},
 * {@link com.jointspaceforce.patchee.features.ArcticFurBreakFeature}).
 *
 * <p>
 * 7. <b>ServerUtilities team chunk limits.</b> ServerUtilities adds a team's
 * members' limits together, so a bigger team would be allowed more land than
 * any one member; Patchee reads a team's limit from its members' per-rank
 * settings instead — the best member's own limit becomes the team max, member
 * limits are never added up — so a team of ordinary players gets one player's
 * total and a member whose rank carries higher numbers (the admin rank) keeps
 * them; a solo player is untouched
 * ({@link com.jointspaceforce.patchee.features.TeamChunkCapFeature}).
 *
 * <p>
 * 8. <b>CropsNH enriched fertilizer.</b> The old 4-fertilizer recipe for
 * enriched fertilizer was dropped from the pack; Patchee adds it back next to
 * the pack's newer one, in the Chemical Reactor and the Large Chemical Reactor
 * ({@link com.jointspaceforce.patchee.features.EnrichedFertilizerRecipeFeature}).
 *
 * <p>
 * 9. <b>Pam's HarvestCraft Fish Trap.</b> InventoryBogoSorter's hotkeys only
 * work in containers it knows by exact class, and the Fish Trap is not one of
 * them, so space/alt/ctrl-click and middle-click sort did nothing there; Patchee
 * registers the trap's output grid as one sort group and sends bait into slot 18
 * on a move ({@link com.jointspaceforce.patchee.features.FishTrapMovesFeature}).
 * The move hotkeys (space/alt/ctrl-click) work from the server jar alone;
 * sorting the trap's output with middle-click (and the sorter's sort button in
 * that GUI) needs Patchee on the client too. Plain shift-click already works in
 * Pam's trap; GT++'s fish trap has its own broken shift-click stub, which
 * Patchee rewrites at class load
 * ({@link com.jointspaceforce.patchee.features.GtppFishTrapFeature}).
 *
 * <p>
 * 10. <b>GregTech pollution visuals.</b> On by default
 * ({@code enablePollutionNoVisuals}): the server always sends the real pollution
 * numbers, and on a client that runs Patchee GregTech's two render flags
 * (Pollution Fog and Pollution Dirt) are turned off and its five block-tint
 * tables are kept empty, so no smog, no fog, no fog colour shift, no smoke
 * particles and no grass/leaf/water/flower tints are drawn
 * ({@link com.jointspaceforce.patchee.features.PollutionVisualsFeature}). A
 * dedicated server does nothing. A client without Patchee still draws
 * GregTech's own smog when pollution is high enough, because the real number
 * reaches it.
 *
 * <p>
 * 11. <b>GregTech pollution settings.</b> Pollution stays on, but has no
 * downsides and no smog: Patchee rewrites {@code config/GregTech/Pollution.cfg}
 * ({@code Activate Pollution=true}, the four effect limits at 2147483647) and
 * forces those values in memory after load; the file change lands on the next
 * boot, because GregTech reads that file in its own coremod first, and the
 * in-memory pass is what covers the current one; on a client it also turns off
 * the Pollution Fog and Pollution Dirt render flags
 * ({@link com.jointspaceforce.patchee.features.PollutionConfigFeature}).
 *
 * <p>
 * 12. <b>ServerUtilities display ranks.</b> A player can pick which of their
 * own earned rank tags is shown in chat with {@code /pickrank} (aliases
 * {@code /title} and {@code /ranktag}); the list comes from the ranks the
 * player has actually earned, so an admin or staff tag cannot be picked by
 * someone who does not have it
 * ({@link com.jointspaceforce.patchee.features.PickRankFeature}).
 *
 * <p>
 * 13. <b>Primordial pearl seed.</b> One Thaumcraft Primordial Pearl (the
 * Eldritch Object at metadata 3) crafts into one 1/1/1 CropsNH Primordial Berry
 * seed, already scanned. The recipe is added only when both mods are present
 * ({@link com.jointspaceforce.patchee.features.PrimordialPearlSeedRecipeFeature}).
 *
 * <p>
 * 14. <b>Flint block compressor.</b> Chisel registers its Block of Flint but
 * no recipe for it, so the block could not be made. Patchee adds a Compressor
 * recipe: 9 flint -> 1 block at 2 EU/t for 300 ticks
 * ({@link com.jointspaceforce.patchee.features.FlintBlockCompressorRecipeFeature}).
 *
 * <p>
 * 15. <b>End fight reset.</b> Server operators can run {@code /resetendfight} to put
 * Hardcore Ender Expansion's dragon fight back in the End without deleting DIM1: the
 * exit portal is cleared, the healing crystals are rebuilt on their bedrock anchors, a
 * fresh dragon spawns at 0 128 0, and HEE's fight save state is reset and saved. See
 * {@link com.jointspaceforce.patchee.features.EndFightResetFeature}.
 *
 * <p>
 * Most fixes are reflection-based against verified runtime names. Ten of them
 * cannot be, because the thing to change lives inside another mod's compiled
 * method with no hook and no config key: the F7 overlay comparison constant
 * (NEI), ServerUtilities' team-limit return value, Twilight Forest's castle and
 * thorn call sites, IC2's Quantum Chestplate flight edits, GraviSuite's
 * Advanced Jetpack flight edits, Galacticraft's planet pull (which cancels
 * flight gravity), Thaumcraft's Boots of the Traveler jump impulse, the GT++
 * fish-trap shift-click stub, the entry of FML's handshake mod-list step (for
 * the Super Tank fix) and BogoSorter's team-wallet field read. For those ten,
 * Patchee's coremod rewrites the class bytes as they load — see
 * {@link com.jointspaceforce.patchee.asm.FMLPlugin} and
 * {@code tools/matcher-check}. Four fixes are partly seen on the client (the F7
 * overlay, the break speeds, the Fish Trap's middle-click sort and the Super
 * Tank debuff clear); the rest act on the server, so clients need nothing
 * installed to join ({@code acceptableRemoteVersions = "*"}). Pollution visuals
 * are hidden only on clients that run Patchee; the server keeps sending the real
 * numbers.
 */
@Mod(
    modid = Patchee.MODID,
    version = Tags.VERSION,
    name = "Patchee",
    acceptedMinecraftVersions = "[1.7.10]",
    acceptableRemoteVersions = "*",
    dependencies = "before:VeinMiner")
public class Patchee {

    public static final String MODID = "patchee";
    public static final Logger LOG = LogManager.getLogger(MODID);

    @SidedProxy(
        clientSide = "com.jointspaceforce.patchee.ClientProxy",
        serverSide = "com.jointspaceforce.patchee.CommonProxy")
    public static CommonProxy proxy;

    @Mod.EventHandler
    public void preInit(FMLPreInitializationEvent event) {
        proxy.preInit(event);
    }

    @Mod.EventHandler
    public void postInit(FMLPostInitializationEvent event) {
        proxy.postInit(event);
    }

    @Mod.EventHandler
    public void serverStarting(FMLServerStartingEvent event) {
        proxy.serverStarting(event);
    }

    @Mod.EventHandler
    public void serverStarted(FMLServerStartedEvent event) {
        proxy.serverStarted(event);
    }
}
