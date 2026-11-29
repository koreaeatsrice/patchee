package com.jointspaceforce.patchee.features;

import java.util.Collections;
import java.util.List;

import net.minecraft.block.Block;

import com.jointspaceforce.patchee.core.Feature;
import com.jointspaceforce.patchee.core.Outcome;
import com.jointspaceforce.patchee.core.Step;
import com.jointspaceforce.patchee.core.Steps;

import cpw.mods.fml.common.registry.GameRegistry;

/**
 * Makes the ExtraUtilities Lapis Caelestis block ({@code ExtraUtilities:greenscreen},
 * metas 0-15) harvestable by the Tinkers' Construct hammer's 3x3 area-mine.
 *
 * <p>
 * Tinkers' Construct 1.14.123-GTNH {@code HarvestTool.isEffective(Block,int)}
 * first tests {@code getHarvestType().equals(block.getHarvestTool(meta))} and
 * only otherwise falls back to a material identity match against the hammer's
 * own material list. {@code BlockGreenScreen} sets no harvest tool and its
 * material is not on that list, so the hammer's 3x3 pass skipped it.
 * {@code Block.setHarvestLevel("pickaxe", 0, meta)} makes the first test true.
 * Level {@code 0} accepts any pickaxe and changes no drop rule for a stack that
 * is not a pickaxe: the harvest check then falls back to the very same
 * {@code player.canHarvestBlock(block)} an unset tool took.
 *
 * <p>
 * Every metadata variant is marked, meta 0 (Albus) included. The block is
 * resolved by its registry name, with the split
 * {@code GameRegistry.findBlock("ExtraUtilities", "greenscreen")} lookup as the
 * fallback, so Patchee links nothing against ExtraUtilities. The arm step reads
 * each meta's tool back and reports what really took, never what was written.
 */
public final class GreenscreenHammerFeature implements Feature {

    public static final String ID = "GreenscreenHammer";

    /** The full registry name; the mod-id case matters. */
    public static final String REGISTRY_NAME = "ExtraUtilities:greenscreen";

    /** The fallback lookup, split the way {@code GameRegistry.findBlock} wants it. */
    static final String MOD_ID = "ExtraUtilities";
    static final String BLOCK_NAME = "greenscreen";

    private static final String TARGET_CLASS = "com.rwtema.extrautils.block.BlockGreenScreen";

    /** The tool the Tinkers' Construct hammer's 3x3 pass tests for. */
    static final String PICKAXE = "pickaxe";

    /** Any pickaxe qualifies; the level only has to exist so the tool is reported. */
    static final int PICKAXE_LEVEL = 0;

    /** Lapis Caelestis has 16 metadata variants; meta 0 is Albus. */
    static final int META_COUNT = 16;

    @Override
    public String id() {
        return ID;
    }

    @Override
    public String configKey() {
        return "enableGreenscreenHammer";
    }

    @Override
    public boolean defaultEnabled() {
        return true;
    }

    @Override
    public String description() {
        return "Feature: the ExtraUtilities Lapis Caelestis block (greenscreen, all 16 variants, Albus included) "
            + "is marked pickaxe-harvestable so the Tinkers' Construct hammer's 3x3 area-mine works on it. Level 0 "
            + "accepts any pickaxe and changes no drop rule for a stack that is not a pickaxe. false = the hammer "
            + "skips it again.";
    }

    @Override
    public String disabledMessage() {
        return "[GreenscreenHammer] disabled in config - Lapis Caelestis left as it is";
    }

    @Override
    public String failureMessage() {
        return "[GreenscreenHammer] failed - Lapis Caelestis left as it is";
    }

    @Override
    public String targetClass() {
        return TARGET_CLASS;
    }

    @Override
    public String missingTargetMessage() {
        return "[GreenscreenHammer] ExtraUtilities is not installed - Lapis Caelestis hammer fix skipped";
    }

    @Override
    public List<Step> steps() {
        Block[] block = new Block[1];
        return Collections.singletonList(Steps.sequence(resolveBlock(block), armBlock(block)));
    }

    /**
     * Step one: resolve the block by registry name, then by the split mod-id/name
     * lookup. Nothing found means there is nothing to arm, and a boot line
     * claiming otherwise would be wrong, so the feature fails loudly.
     */
    private Step resolveBlock(Block[] target) {
        return ctx -> {
            Block block = Block.getBlockFromName(REGISTRY_NAME);
            if (block == null) {
                block = GameRegistry.findBlock(MOD_ID, BLOCK_NAME);
            }
            if (block == null) {
                ctx.log()
                    .error("[GreenscreenHammer] {} is missing - not arming", REGISTRY_NAME);
                return Outcome.FAILED;
            }
            target[0] = block;
            return Outcome.APPLIED;
        };
    }

    /**
     * Step two: mark every metadata variant pickaxe-harvestable, read the tool
     * back, and report one ARMED line. Zero variants taking the tool is a hard
     * failure; a partial take is a warning and the rest is left uncovered, which
     * the ARMED counts make visible.
     */
    private Step armBlock(Block[] target) {
        return ctx -> {
            Block block = target[0];
            int marked = markBlock(block);
            if (marked == 0) {
                ctx.log()
                    .error("[GreenscreenHammer] no meta of {} took the pickaxe tool - not armed", REGISTRY_NAME);
                return Outcome.FAILED;
            }
            if (marked < META_COUNT) {
                ctx.log()
                    .warn(
                        "[GreenscreenHammer] only {}/{} metas of {} took the pickaxe tool - the Tinkers' hammer "
                            + "will skip the rest",
                        marked,
                        META_COUNT,
                        REGISTRY_NAME);
            }
            ctx.log()
                .info(
                    "[GreenscreenHammer] ARMED - {} marked pickaxe-harvestable on {}/{} metas (material={}) so the "
                        + "Tinkers' Construct hammer's 3x3 area-mine works",
                    REGISTRY_NAME,
                    marked,
                    META_COUNT,
                    materialName(block));
            return Outcome.APPLIED;
        };
    }

    /** The two calls the arm step makes on a block; no game types, so the loop is unit-tested. */
    interface MetaHarvest {

        void setHarvestLevel(String tool, int level, int meta);

        String getHarvestTool(int meta);
    }

    /**
     * Marks all {@link #META_COUNT} variants with the pickaxe tool and returns
     * how many <b>read back</b> as pickaxe-harvestable. A variant whose write or
     * read throws is not counted, but it never stops the other variants.
     */
    static int markAllMetas(MetaHarvest harvest) {
        int marked = 0;
        for (int meta = 0; meta < META_COUNT; meta++) {
            try {
                harvest.setHarvestLevel(PICKAXE, PICKAXE_LEVEL, meta);
            } catch (Throwable unsupported) {
                continue; // the read-back below cannot count a write that never landed
            }
            try {
                if (PICKAXE.equals(harvest.getHarvestTool(meta))) {
                    marked++;
                }
            } catch (Throwable unreadable) {
                // a variant that cannot report its tool is not covered
            }
        }
        return marked;
    }

    /** The real-block adapter for {@link #markAllMetas(MetaHarvest)}. */
    static int markBlock(final Block block) {
        return markAllMetas(new MetaHarvest() {

            @Override
            public void setHarvestLevel(String tool, int level, int meta) {
                block.setHarvestLevel(tool, level, meta);
            }

            @Override
            public String getHarvestTool(int meta) {
                return block.getHarvestTool(meta);
            }
        });
    }

    /** The material's class name, as the ARMED line reports it; never throws. */
    private static String materialName(Block block) {
        try {
            return block.getMaterial() == null ? "unknown"
                : block.getMaterial()
                    .getClass()
                    .getSimpleName();
        } catch (Throwable unreadable) {
            return "unknown";
        }
    }
}
