package com.jointspaceforce.patchee.asm;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import net.minecraft.launchwrapper.IClassTransformer;

import org.junit.jupiter.api.Test;

/**
 * The transformer registry: the one list Forge reads, and the classes it must name.
 *
 * <p>
 * {@code FMLPlugin.getASMTransformerClass()} is a string array, so a typo or a forgotten
 * entry fails silently at runtime — FML either loads a class that is not there or never
 * calls the transformer at all. These tests read the same array FML reads and pin its shape:
 * exactly ten names, both flight-gravity transformers and the BogoSorter hotfix among them,
 * no duplicates, and every name resolvable through {@link Class#forName(String)} on the test
 * classpath.
 */
class TransformerRegistryTest {

    /** The ten tweaks {@link FMLPlugin} registers, as the coremod Javadoc lists them. */
    private static final int TRANSFORMER_COUNT = 10;

    private static final String FLIGHT_GRAVITY = "com.jointspaceforce.patchee.asm.FlightGravityTransformer";

    private static final String BOOTS_JUMP_BOOST = "com.jointspaceforce.patchee.asm.BootsJumpBoostTransformer";

    private static final String BOGOSORTER_TEAM_WALLET = "com.jointspaceforce.patchee.asm.BogoSorterTeamWalletTransformer";

    private static List<String> registered() {
        String[] names = new FMLPlugin().getASMTransformerClass();
        assertNotNull(names, "getASMTransformerClass() must never return null");
        return Arrays.asList(names);
    }

    @Test
    void exactlyTenTransformersAreRegistered() {
        assertEquals(TRANSFORMER_COUNT, registered().size(), "the registry must hold ten names: " + registered());
    }

    @Test
    void bothFlightTransformersAreRegistered() {
        List<String> names = registered();
        assertTrue(names.contains(FLIGHT_GRAVITY), FLIGHT_GRAVITY + " is missing from " + names);
        assertTrue(names.contains(BOOTS_JUMP_BOOST), BOOTS_JUMP_BOOST + " is missing from " + names);
    }

    @Test
    void theBogoSorterTeamWalletHotfixIsRegistered() {
        List<String> names = registered();
        assertTrue(names.contains(BOGOSORTER_TEAM_WALLET), BOGOSORTER_TEAM_WALLET + " is missing from " + names);
    }

    @Test
    void everyRegisteredNameLoads() throws ClassNotFoundException {
        for (String name : registered()) {
            // A typo cannot hide: a name that is not a class on the classpath throws here.
            Class<?> type = Class.forName(name, false, TransformerRegistryTest.class.getClassLoader());
            assertNotNull(type, "Class.forName answered null for " + name);
            assertTrue(
                IClassTransformer.class.isAssignableFrom(type),
                name + " must implement IClassTransformer, or FML cannot call it");
        }
    }

    @Test
    void noNameIsRegisteredTwice() {
        List<String> names = registered();
        Set<String> unique = new HashSet<String>(names);
        assertEquals(names.size(), unique.size(), "a transformer is registered twice: " + names);
    }

    @Test
    void everyNameIsInThisPackageAndEndsWithTransformer() {
        for (String name : registered()) {
            assertTrue(
                name.startsWith("com.jointspaceforce.patchee.asm."),
                name + " must live in com.jointspaceforce.patchee.asm");
            assertTrue(name.endsWith("Transformer"), name + " must be named *Transformer");
        }
    }
}
