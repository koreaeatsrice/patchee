package com.jointspaceforce.patchee.features;

/**
 * The hover vertical ladder: three speeds, lowest first.
 *
 * <p>
 * The ladder runs from the lowest hover speed to the highest:
 *
 * <ol>
 * <li><b>GraviSuite Advanced Nano</b> — climbs at 0.2 blocks a tick and sinks at
 * 0.2 blocks a tick. That is GraviSuite's own stock literal; Patchee no longer
 * changes it. {@link #ADVANCED_NANO_HOVER_ASCENT} names it so the rungs above can
 * be written against it instead of as free literals.</li>
 * <li><b>IC2 Quantum</b> — climbs at 0.2875 blocks a tick and sinks at 0.2875
 * blocks a tick. That is the midpoint between the Advanced Nano's 0.2 and
 * vanilla creative flight's {@link #CREATIVE_FLIGHT_CLIMB} (0.375): 4 and 7.5
 * blocks a second, so the Quantum sits at 5.75. {@link #QUANTUM_HOVER_ASCENT} is
 * that midpoint, a product of the two rungs, not a free literal.</li>
 * <li><b>Vanilla creative flight</b> — climbs at {@link #CREATIVE_FLIGHT_CLIMB}
 * (0.375 blocks a tick, 7.5 blocks a second). It is the top of the ladder and
 * the reference the Quantum is measured against; nothing here changes it.</li>
 * </ol>
 *
 * <p>
 * Order matters: the ladder must <b>ascend</b>. The Quantum is the better suit:
 * faster than the Advanced Nano and slower than creative flight. It must never
 * fall outside that pair.
 *
 * <p>
 * {@code ItemGraviChestPlate} is a different item with its own creative-flight
 * path ({@code PlayerCapabilities}). It is not part of this ladder and nothing
 * here applies to it.
 *
 * <p>
 * Horizontal speeds are untouched by the ladder: IC2 Quantum keeps its own
 * 0.0889 blocks a tick sideways and GraviSuite keeps its own 0.1156. Only the
 * up/down hover clamps differ.
 */
public final class FlightTiers {

    /** The Advanced Nano's stock hover climb, as GraviSuite stores it ({@code ldc2_w 0.2d}). */
    public static final float ADVANCED_NANO_HOVER_ASCENT = 0.2f;

    /**
     * Vanilla creative flight's climb, as 1.7.10 reaches it: {@code flySpeed} 0.05
     * times 3.0 adds 0.15 a tick on top of {@code motionY}, which is damped x0.6
     * each tick, so the terminal travel is {@code 0.15 / (1 - 0.6) = 0.375} blocks
     * a tick (7.5 blocks a second).
     */
    public static final float CREATIVE_FLIGHT_CLIMB = 0.375f;

    /**
     * The Quantum's hover climb: the midpoint of the Advanced Nano's 0.2 and
     * creative's 0.375, so 0.2875 (5.75 blocks a second). Written as the midpoint
     * so the rung cannot drift to a free literal.
     */
    public static final float QUANTUM_HOVER_ASCENT = (ADVANCED_NANO_HOVER_ASCENT + CREATIVE_FLIGHT_CLIMB) / 2.0f;

    private FlightTiers() {}
}
