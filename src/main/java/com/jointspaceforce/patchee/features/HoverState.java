package com.jointspaceforce.patchee.features;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

/**
 * Which chestplate class stores a hover flag, and under which NBT key.
 *
 * <p>
 * Five items can hold a player in the air, and each one records the state its own
 * way. The keys below are read from the shipped classes. gravisuiteneo leaves
 * both GraviSuite keys alone — its mixins touch other members of the same classes
 * — so the superclass walk covers its classes unchanged:
 *
 * <table>
 * <caption>hover state by class</caption>
 * <tr>
 * <th>Class</th>
 * <th>Key</th>
 * </tr>
 * <tr>
 * <td>{@code ic2.core.item.armor.ItemArmorQuantumSuit}</td>
 * <td>{@code hoverMode}</td>
 * </tr>
 * <tr>
 * <td>{@code ic2.core.item.armor.ItemArmorJetpack}</td>
 * <td>{@code hoverMode}</td>
 * </tr>
 * <tr>
 * <td>{@code ic2.core.item.armor.ItemArmorJetpackElectric}</td>
 * <td>{@code hoverMode}</td>
 * </tr>
 * <tr>
 * <td>{@code gravisuite.ItemGraviChestPlate}</td>
 * <td>{@code isLevitationActive}</td>
 * </tr>
 * <tr>
 * <td>{@code gravisuite.ItemAdvancedJetPack}</td>
 * <td>{@code isHoverActive}</td>
 * </tr>
 * </table>
 *
 * <p>
 * {@code ic2.core.item.armor.ItemArmorNanoSuit} is not in the table: it has no
 * hover mode and no {@code useJetpack}. A chestplate outside the table answers
 * {@code null}, which the caller reads as "not hovering".
 *
 * <p>
 * No Minecraft types here: names in, names out, so the mapping is unit-testable.
 */
public final class HoverState {

    /** IC2's Quantum Chestplate: hover mode in {@code hoverMode}. */
    public static final String IC2_QUANTUM_SUIT = "ic2.core.item.armor.ItemArmorQuantumSuit";

    /** IC2's Jetpack: hover mode in {@code hoverMode}. */
    public static final String IC2_JETPACK = "ic2.core.item.armor.ItemArmorJetpack";

    /** IC2's Electric Jetpack, which inherits {@code onArmorTick} from the Jetpack. */
    public static final String IC2_JETPACK_ELECTRIC = "ic2.core.item.armor.ItemArmorJetpackElectric";

    /** GraviSuite's GraviChestPlate: levitation in {@code isLevitationActive}. */
    public static final String GRAVI_CHESTPLATE = "gravisuite.ItemGraviChestPlate";

    /** GraviSuite's Advanced Jetpack: hover in {@code isHoverActive}. */
    public static final String GRAVI_ADVANCED_JETPACK = "gravisuite.ItemAdvancedJetPack";

    /** IC2's NBT key for its hover mode. */
    public static final String IC2_HOVER_KEY = "hoverMode";

    /** GraviSuite's GraviChestPlate NBT key for its levitation mode. */
    public static final String GRAVI_LEVITATION_KEY = "isLevitationActive";

    /** GraviSuite's Advanced Jetpack NBT key for its hover mode. */
    public static final String GRAVI_ADVANCED_HOVER_KEY = "isHoverActive";

    private static final Map<String, String> KEYS = new HashMap<String, String>();

    static {
        KEYS.put(IC2_QUANTUM_SUIT, IC2_HOVER_KEY);
        KEYS.put(IC2_JETPACK, IC2_HOVER_KEY);
        KEYS.put(IC2_JETPACK_ELECTRIC, IC2_HOVER_KEY);
        KEYS.put(GRAVI_CHESTPLATE, GRAVI_LEVITATION_KEY);
        KEYS.put(GRAVI_ADVANCED_JETPACK, GRAVI_ADVANCED_HOVER_KEY);
    }

    private HoverState() {}

    /**
     * The NBT key {@code className} stores its hover flag under, or {@code null}
     * for anything not in the table (including {@code null} and the empty string).
     * Exact class name, no hierarchy. Pure.
     */
    public static String hoverKeyFor(String className) {
        if (className == null || className.isEmpty()) {
            return null;
        }
        return KEYS.get(className);
    }

    /**
     * The first key found walking {@code classNames} in order (the item's own class,
     * then its superclasses), or {@code null} when none of them is known. Pure.
     */
    public static String hoverKeyForHierarchy(List<String> classNames) {
        if (classNames == null) {
            return null;
        }
        for (String className : classNames) {
            String key = hoverKeyFor(className);
            if (key != null) {
                return key;
            }
        }
        return null;
    }

    /**
     * The whole hover-mode decision, minus the Minecraft glue: the NBT key for this class
     * hierarchy, and that key's flag. {@link HoverStateHooks} passes the item's class names in
     * walk order and a reader for the item's NBT tag. Pure, so a hierarchy with no known class
     * answers {@code false} and never asks {@code flag}.
     *
     * @param hierarchy the item class and its superclasses, in walk order
     * @param flag      reads one NBT boolean by key
     */
    public static boolean active(List<String> hierarchy, Predicate<String> flag) {
        String key = hoverKeyForHierarchy(hierarchy);
        return key != null && flag.test(key);
    }
}
