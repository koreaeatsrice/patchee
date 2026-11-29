package com.jointspaceforce.patchee.features;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import net.minecraft.block.Block;

import com.jointspaceforce.patchee.core.Feature;
import com.jointspaceforce.patchee.core.Outcome;
import com.jointspaceforce.patchee.core.Step;
import com.jointspaceforce.patchee.core.Steps;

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
 * {@code player.canHarvestBlock(block)} an unset tool took. The same level is
 * what {@code ForgeHooks.canHarvestBlock} compares, so the read-back asserts
 * both the tool and the level.
 *
 * <p>
 * Every metadata variant is marked, meta 0 (Albus) included. The block is
 * resolved once, by {@link Block#getBlockFromName(String)}, and the resolved
 * class must be {@code BlockGreenScreen}; a different block holding that name is
 * reported and left alone. Patchee links nothing against ExtraUtilities. The
 * arm step reads each meta's tool and level back and reports what really took,
 * never what was written: every variant that did not take is named with its
 * cause in one WARN line, and a partial take says {@code ARMED (partial)}.
 */
public final class GreenscreenHammerFeature implements Feature {

    public static final String ID = "GreenscreenHammer";

    /** The full registry name; the mod-id case matters. */
    public static final String REGISTRY_NAME = "ExtraUtilities:greenscreen";

    private static final String TARGET_CLASS = "com.rwtema.extrautils.block.BlockGreenScreen";

    /** The tool the Tinkers' Construct hammer's 3x3 pass tests for. */
    public static final String PICKAXE = "pickaxe";

    /** Any pickaxe qualifies; the level is also what the drop gate compares. */
    public static final int PICKAXE_LEVEL = 0;

    /** Lapis Caelestis has 16 metadata variants; meta 0 is Albus. */
    public static final int META_COUNT = 16;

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
     * Step one: resolve the block once, by registry name, and refuse anything
     * that is not the block this patch was written for. Patching a different
     * block that happens to hold the name would be a silent mispatch, so it is
     * an ERROR and the feature fails.
     */
    private Step resolveBlock(Block[] target) {
        return ctx -> {
            Block block = Block.getBlockFromName(REGISTRY_NAME);
            if (block == null) {
                ctx.log()
                    .error("[GreenscreenHammer] {} is missing - not arming", REGISTRY_NAME);
                return Outcome.FAILED;
            }
            if (!TARGET_CLASS.equals(
                block.getClass()
                    .getName())) {
                ctx.log()
                    .error(
                        "[GreenscreenHammer] {} resolves to {} instead of {} - not arming",
                        REGISTRY_NAME,
                        block.getClass()
                            .getName(),
                        TARGET_CLASS);
                return Outcome.FAILED;
            }
            target[0] = block;
            return Outcome.APPLIED;
        };
    }

    /**
     * Step two: mark every metadata variant pickaxe-harvestable, read the tool
     * and level back, and report one ARMED line. Every variant that did not take
     * gets its own WARN with the cause. Zero variants taking the tool is a hard
     * failure with no ARMED line; a partial take says {@code ARMED (partial)} so
     * a skimmed log cannot read it as full success.
     */
    private Step armBlock(Block[] target) {
        return ctx -> {
            Block block = target[0];
            ArmResult result = markBlock(block);
            for (MetaFailure failure : result.failures()) {
                ctx.log()
                    .warn(
                        "[GreenscreenHammer] meta {} not marked pickaxe-harvestable - {}",
                        failure.meta(),
                        failure.cause());
            }
            Outcome outcome = outcomeFor(result.marked());
            String armed = armedLine(result.marked(), materialName(block));
            if (outcome == Outcome.FAILED) {
                ctx.log()
                    .error("[GreenscreenHammer] no meta of {} took the pickaxe tool - not armed", REGISTRY_NAME);
                return outcome;
            }
            if (result.replaced() > 0) {
                ctx.log()
                    .info(
                        "[GreenscreenHammer] replaced an existing harvest tool or level on {}/{} metas",
                        result.replaced(),
                        META_COUNT);
            }
            ctx.log()
                .info(armed);
            return outcome;
        };
    }

    /** The three calls the arm step makes on a block; no game types, so the loop is unit-tested. */
    interface MetaHarvest {

        void setHarvestLevel(String tool, int level, int meta);

        String getHarvestTool(int meta);

        int getHarvestLevel(int meta);
    }

    /** One metadata variant that did not take the tool, and why. */
    static final class MetaFailure {

        private final int meta;
        private final String cause;

        MetaFailure(int meta, String cause) {
            this.meta = meta;
            this.cause = cause;
        }

        int meta() {
            return meta;
        }

        /** The exception's class and message, or what the read-back actually saw. */
        String cause() {
            return cause;
        }
    }

    /** What the arm loop really achieved: the read-back count plus every variant that failed. */
    static final class ArmResult {

        private final int marked;
        private final int replaced;
        private final List<MetaFailure> failures;

        ArmResult(int marked, int replaced, List<MetaFailure> failures) {
            this.marked = marked;
            this.replaced = replaced;
            this.failures = Collections.unmodifiableList(new ArrayList<>(failures));
        }

        /** Metas that read back as tool=pickaxe AND level=0 after the write. */
        int marked() {
            return marked;
        }

        /** Metas whose prior harvest value differed from pickaxe level 0 and was overwritten. */
        int replaced() {
            return replaced;
        }

        List<MetaFailure> failures() {
            return failures;
        }
    }

    /**
     * Marks all {@link #META_COUNT} variants and returns what actually took:
     * a variant counts only when it reads back as {@link #PICKAXE} at
     * {@link #PICKAXE_LEVEL}. A variant whose prior read, write or read-back
     * throws, or whose read-back disagrees, is reported in the failure list and
     * never stops the other variants.
     */
    static ArmResult markAllMetas(MetaHarvest harvest) {
        int marked = 0;
        int replaced = 0;
        List<MetaFailure> failures = new ArrayList<>();
        for (int meta = 0; meta < META_COUNT; meta++) {
            try {
                String previousTool = harvest.getHarvestTool(meta);
                int previousLevel = harvest.getHarvestLevel(meta);
                boolean hadHarvest = ((previousTool != null && !previousTool.isEmpty()) || previousLevel > 0)
                    && !(PICKAXE.equals(previousTool) && previousLevel == PICKAXE_LEVEL);
                harvest.setHarvestLevel(PICKAXE, PICKAXE_LEVEL, meta);
                String tool = harvest.getHarvestTool(meta);
                int level = harvest.getHarvestLevel(meta);
                if (PICKAXE.equals(tool) && level == PICKAXE_LEVEL) {
                    marked++;
                    if (hadHarvest) {
                        replaced++;
                    }
                } else {
                    failures.add(new MetaFailure(meta, "read back tool=" + tool + " level=" + level + " after write"));
                }
            } catch (Throwable unsupported) {
                failures.add(
                    new MetaFailure(
                        meta,
                        unsupported.getClass()
                            .getName() + ": "
                            + unsupported.getMessage()));
            }
        }
        return new ArmResult(marked, replaced, failures);
    }

    /** The real-block adapter for {@link #markAllMetas(MetaHarvest)}. */
    static ArmResult markBlock(final Block block) {
        return markAllMetas(new MetaHarvest() {

            @Override
            public void setHarvestLevel(String tool, int level, int meta) {
                block.setHarvestLevel(tool, level, meta);
            }

            @Override
            public String getHarvestTool(int meta) {
                return block.getHarvestTool(meta);
            }

            @Override
            public int getHarvestLevel(int meta) {
                return block.getHarvestLevel(meta);
            }
        });
    }

    /** Zero marked metas cannot be armed; anything else is a take, full or partial. */
    static Outcome outcomeFor(int marked) {
        return marked == 0 ? Outcome.FAILED : Outcome.APPLIED;
    }

    /**
     * The one ARMED line, or {@code null} when nothing took. A partial take is
     * labelled {@code ARMED (partial)} and says how many metas keep the old rule.
     */
    static String armedLine(int marked, String material) {
        if (marked == 0) {
            return null;
        }
        if (marked < META_COUNT) {
            return String.format(
                "[GreenscreenHammer] ARMED (partial) - %s is marked pickaxe-harvestable on %d/%d metas (material=%s); "
                    + "the Tinkers' Construct hammer's 3x3 area-mine still skips %d meta(s)",
                REGISTRY_NAME,
                marked,
                META_COUNT,
                material,
                META_COUNT - marked);
        }
        return String.format(
            "[GreenscreenHammer] ARMED - %s is marked pickaxe-harvestable on %d/%d metas (material=%s) so the "
                + "Tinkers' Construct hammer's 3x3 area-mine works",
            REGISTRY_NAME,
            marked,
            META_COUNT,
            material);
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
