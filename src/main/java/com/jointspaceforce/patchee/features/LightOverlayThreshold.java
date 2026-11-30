package com.jointspaceforce.patchee.features;

/**
 * The pure decision behind the F7 light-overlay tweak: which light level the
 * overlay still marks.
 *
 * <p>
 * NEI marks a block where its block light is <b>below</b> a comparison
 * constant, and its constant is the hardcoded {@code 8} (block light 0-7 are
 * marked). Block light is the only gate: a torch or any other block light stops
 * a mark, and a block under open sky (block light 0) is still marked. The same
 * constant also sets the sky-light level at which the X, CONNECTED and SQUARE
 * styles draw a marked block in yellow rather than red: at or above it the block
 * is yellow, below it the block is red (PUFFERFISH uses its own white and pink
 * pair for the same split). The owner speaks in the level the overlay should mark <b>at</b>, so this
 * class exposes the owner's number {@code N} and converts it with {@code N + 1}:
 * N = 0 &rArr; 1 (only blocks with block light 0), N = 7 &rArr; 8 (NEI's own
 * default).
 *
 * <p>
 * Values are clamped to the light range Minecraft actually has (0-15), so a
 * typo in the config keeps the constant inside 1-16: 1 marks only blocks with
 * block light 0, 16 marks every block.
 *
 * <p>
 * This class has no Minecraft or Patchee dependencies on purpose, so the
 * decision can be unit-tested without a running game.
 */
public final class LightOverlayThreshold {

    /** NEI's stock comparison constant. */
    public static final int NEI_DEFAULT_CONSTANT = 8;

    /** The lowest light level Minecraft has. */
    public static final int MIN_LIGHT = 0;

    /** The highest light level Minecraft has. */
    public static final int MAX_LIGHT = 15;

    private LightOverlayThreshold() {}

    /** {@code level} forced into the range Minecraft can actually report. */
    public static int clampMaxLight(int level) {
        if (level < MIN_LIGHT) {
            return MIN_LIGHT;
        }
        if (level > MAX_LIGHT) {
            return MAX_LIGHT;
        }
        return level;
    }

    /**
     * The comparison constant NEI should use for the owner's light level {@code N}.
     *
     * @param maxLight the highest light level the overlay should still mark
     * @return {@code N + 1}, clamped to the light range
     */
    public static int constantFor(int maxLight) {
        return clampMaxLight(maxLight) + 1;
    }
}
