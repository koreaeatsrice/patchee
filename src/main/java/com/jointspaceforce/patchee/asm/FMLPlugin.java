package com.jointspaceforce.patchee.asm;

import java.io.File;
import java.util.Map;

import org.apache.logging.log4j.LogManager;

import com.jointspaceforce.patchee.features.PollutionPreload;

import cpw.mods.fml.relauncher.IFMLLoadingPlugin;

/**
 * The coremod entry point: registers Patchee's class transformers with Forge's
 * class loader.
 *
 * <p>
 * Ten tweaks have to change another mod's class bytes while those bytes load,
 * which is a coremod's job: the F7 light overlay rewrites NEI's comparison
 * constants on the client, TeamChunkCap clamps ServerUtilities' team chunk
 * limits on the server, FinalCastleBreak
 * redirects Twilight Forest's castle and thorn call sites on the server,
 * ChestplateFlight raises the IC2 Quantum Chestplate's hover climb and sink to
 * the midpoint between the Advanced Nano's stock speed and creative flight, and
 * keeps a standing player from counting as flying, GraviSuiteFlight adds only
 * the shift+space hold and the ground guard
 * to GraviSuite's Advanced Jetpack (which the Advanced Nano Chestplate inherits,
 * leaving its stock 0.2 hover clamps alone), FlightGravityCancel drops
 * Galacticraft's planet pull while hover mode or creative flight holds a player
 * off the ground (the Overworld, Nether and End take the provider branch that
 * skips it), BootsJumpBoostHoverSuppress zeroes Thaumcraft's Boots of the
 * Traveler jump impulse while hover mode is on, HandshakeModList observes FML's
 * client mod-list
 * handshake step so the Super Tank fix only clears debuffs for clients that run
 * Patchee, and GtppFishTrap replaces GT++
 * {@code ContainerFishTrap}'s no-op {@code transferStackInSlot} with a working
 * shift-click. BogoSorterTeamWallet renames BogoSorter's team-wallet read to the
 * field Vending Machine 0.4.105 ships, so coin drop-off does not crash on
 * GT:NH 2.9.2; it turns itself off once BogoSorter reads the new field.
 *
 * <p>
 * {@link #injectData(Map)} also runs Patchee's one config write as early as a coremod can:
 * {@link PollutionPreload} rewrites {@code config/GregTech/Pollution.cfg}
 * (and the client render flags in {@code config/GregTech/Client.cfg}) as early as
 * a coremod can run. GregTech reads that same file in its own coremod's static
 * initializer, which FML runs before any coremod's {@code injectData}, so the file
 * change lands for the next boot; the postInit memory pass covers this one.
 *
 * <p>
 * There is deliberately no coremod config and nothing else here: each
 * transformer ignores every class except its own target(s), so an absent NEI
 * (every server), an absent ServerUtilities, an absent Twilight Forest, an absent
 * GT++, an absent IC2, or an absent BogoSorter or Vending Machine costs one string
 * comparison per class.
 */
@IFMLLoadingPlugin.MCVersion("1.7.10")
@IFMLLoadingPlugin.TransformerExclusions({ "com.jointspaceforce.patchee." })
public class FMLPlugin implements IFMLLoadingPlugin {

    @Override
    public String[] getASMTransformerClass() {
        return new String[] { "com.jointspaceforce.patchee.asm.LightOverlayTransformer",
            "com.jointspaceforce.patchee.asm.TeamChunkCapTransformer",
            "com.jointspaceforce.patchee.asm.FinalCastleBreakTransformer",
            "com.jointspaceforce.patchee.asm.FishTrapShiftClickTransformer",
            "com.jointspaceforce.patchee.asm.ChestplateFlightTransformer",
            "com.jointspaceforce.patchee.asm.GraviSuiteFlightTransformer",
            "com.jointspaceforce.patchee.asm.FlightGravityTransformer",
            "com.jointspaceforce.patchee.asm.BootsJumpBoostTransformer",
            "com.jointspaceforce.patchee.asm.HandshakeModListTransformer",
            "com.jointspaceforce.patchee.asm.BogoSorterTeamWalletTransformer" };
    }

    @Override
    public String getModContainerClass() {
        return null;
    }

    @Override
    public String getSetupClass() {
        return null;
    }

    @Override
    public void injectData(Map<String, Object> data) {
        Object location = data == null ? null : data.get("mcLocation");
        File gameDirectory;
        if (location instanceof File) {
            gameDirectory = (File) location;
        } else if (location instanceof String) {
            gameDirectory = new File((String) location);
        } else {
            gameDirectory = new File(".");
        }
        try {
            PollutionPreload.run(gameDirectory);
        } catch (Throwable failure) {
            LogManager.getLogger("patchee")
                .warn(
                    "[PollutionNoNegatives] preload pass crashed ({}) - GregTech's pollution files left as they are",
                    failure.toString());
        }
    }

    @Override
    public String getAccessTransformerClass() {
        return null;
    }
}
