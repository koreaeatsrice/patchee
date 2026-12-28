package com.jointspaceforce.patchee.features;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.IntInsnNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;

/**
 * Proves, against a real GregTech jar, the facts the Super Tank docs rest on:
 * GregTech's {@code ItemMachines.onUpdate} applies the four debuff potions, uses
 * the {@code 64000} mB / {@code mItemCount} carry rule, checks for the Super Tank
 * and Super Chest types, and uses the durations the docs quote.
 *
 * <p>
 * GregTech is not on the test classpath, so this reads the jar's class files
 * with ASM instead of loading them. Set {@code PATCHEE_GREGTECH_JAR} to a real
 * GregTech jar to run it; unset, the test is skipped with an assumption, so a
 * plain build never needs the jar.
 *
 * <p>
 * The same file also proves Patchee's own matcher no longer reads contents while
 * GT's {@code onUpdate} still does: that check reads Patchee's own compiled class
 * and always runs.
 */
class SuperTankRealJarTest {

    /** Set to a real GregTech jar to run these checks; skipped otherwise. */
    private static final String REAL_JAR_ENV = "PATCHEE_GREGTECH_JAR";

    private static final String ITEM_MACHINES_CLASS = "gregtech/common/blocks/ItemMachines";

    private static final String META_ID_ENUM = "gregtech/api/enums/MetaTileEntityIDs";

    private static final String ENUM_INIT_DESC = "(Ljava/lang/String;II)V";

    private static final String ON_UPDATE_DESC = "(Lnet/minecraft/item/ItemStack;Lnet/minecraft/world/World;Lnet/minecraft/entity/Entity;IZ)V";

    private static final String POTION_DESC = "Lnet/minecraft/potion/Potion;";

    private static final String SUPER_TANK = "gregtech/common/tileentities/storage/MTESuperTank";
    private static final String SUPER_CHEST = "gregtech/common/tileentities/storage/MTESuperChest";

    /** GregTech applies four debuffs: hunger, slowness, mining fatigue, weakness. */
    private static final int DEBUFF_CALLS = 4;

    /** And loads four Potion constants to do it. */
    private static final int POTION_FIELDS = 4;

    /** The methods a 1.7.10 mob can be asked for a potion effect on, all living-base. */
    private static final Set<String> LIVING_BASE_RECEIVERS = new HashSet<String>(
        Arrays.asList(
            "net/minecraft/entity/EntityLivingBase",
            "net/minecraft/entity/player/EntityPlayer",
            "net/minecraft/entity/player/EntityPlayerMP"));

    @Test
    void theRealJarCarriesTheTankShapeTheFixDocuments() throws Exception {
        String jar = System.getenv(REAL_JAR_ENV);
        Assumptions.assumeTrue(
            jar != null && Files.isRegularFile(Paths.get(jar)),
            "set " + REAL_JAR_ENV + " to a real GregTech jar to run the Super Tank real-jar checks");

        MethodNode onUpdate = onUpdate(readClass(jar, ITEM_MACHINES_CLASS), jar);
        Facts facts = Facts.of(onUpdate);

        assertEquals(
            DEBUFF_CALLS,
            facts.potionCalls.size(),
            jar + ": "
                + ITEM_MACHINES_CLASS
                + ".onUpdate must call addPotionEffect "
                + DEBUFF_CALLS
                + " times, found "
                + facts.potionCalls.size()
                + " ("
                + facts.potionCalls
                + ")");
        for (String owner : facts.potionCalls) {
            assertTrue(
                LIVING_BASE_RECEIVERS.contains(owner),
                jar + ": onUpdate calls addPotionEffect on "
                    + owner
                    + " - expected EntityLivingBase or a subclass, so the fix can mirror it");
        }

        assertTrue(
            facts.ints.contains(Integer.valueOf(64000)),
            jar + ": "
                + ITEM_MACHINES_CLASS
                + ".onUpdate has no 64000 constant - the mB carry threshold "
                + "the fix and the docs name is gone");
        assertTrue(
            facts.ints.contains(Integer.valueOf(1200)),
            jar + ": "
                + ITEM_MACHINES_CLASS
                + ".onUpdate has no 1200 constant - a debuff duration the docs quote "
                + "is gone");
        assertTrue(
            facts.ints.contains(Integer.valueOf(12000)),
            jar + ": "
                + ITEM_MACHINES_CLASS
                + ".onUpdate has no 12000 constant - a debuff duration the docs quote "
                + "is gone");
        assertTrue(
            facts.doubles.contains(Double.valueOf(4096000.0)),
            jar + ": "
                + ITEM_MACHINES_CLASS
                + ".onUpdate has no 4096000.0 constant - a debuff duration the docs "
                + "quote is gone");
        assertTrue(
            facts.doubles.contains(Double.valueOf(2000000.0)),
            jar + ": "
                + ITEM_MACHINES_CLASS
                + ".onUpdate has no 2000000.0 constant - a debuff duration the docs "
                + "quote is gone");

        assertTrue(
            facts.strings.contains("mFluid"),
            jar + ": "
                + ITEM_MACHINES_CLASS
                + ".onUpdate never loads \"mFluid\" - the fluid carry rule the fix "
                + "mirrors is gone");
        assertTrue(
            facts.strings.contains("mItemCount"),
            jar + ": "
                + ITEM_MACHINES_CLASS
                + ".onUpdate never loads \"mItemCount\" - the item carry rule the fix "
                + "mirrors is gone");

        assertTrue(
            facts.instanceOf.contains(SUPER_TANK),
            jar + ": "
                + ITEM_MACHINES_CLASS
                + ".onUpdate has no instanceof "
                + SUPER_TANK
                + " - the fix's tank gate no longer matches GregTech");
        assertTrue(
            facts.instanceOf.contains(SUPER_CHEST),
            jar + ": "
                + ITEM_MACHINES_CLASS
                + ".onUpdate has no instanceof "
                + SUPER_CHEST
                + " - the fix's chest gate no longer matches GregTech");

        assertEquals(
            POTION_FIELDS,
            facts.potionFields.size(),
            jar + ": "
                + ITEM_MACHINES_CLASS
                + ".onUpdate must load "
                + POTION_FIELDS
                + " GETSTATIC "
                + POTION_DESC
                + " fields, found "
                + facts.potionFields.size()
                + " ("
                + facts.potionFields
                + ")");
    }

    /**
     * Pins the metas the fix gates on to GT's own numbers: 130-139 must be exactly
     * the Super Tank LV..IV and the Super Chest LV..IV, and nothing else. Without
     * this, a GT bump that renumbers them would leave the fix clearing for whatever
     * machine lands on that range — the over-clear failure the matcher's javadoc
     * warns about.
     */
    @Test
    void theRealJarPutsOnlyTheSuperStorageOnTheGateRange() throws Exception {
        String jar = System.getenv(REAL_JAR_ENV);
        Assumptions.assumeTrue(
            jar != null && Files.isRegularFile(Paths.get(jar)),
            "set " + REAL_JAR_ENV + " to a real GregTech jar to run the Super Tank real-jar checks");

        Map<String, Integer> idByName = enumIds(readClass(jar, META_ID_ENUM));
        assertEquals(
            Integer.valueOf(130),
            idByName.get("SUPER_TANK_LV"),
            jar + ": " + META_ID_ENUM + " no longer puts SUPER_TANK_LV at 130 - the fix's lower meta gate is stale");
        assertEquals(
            Integer.valueOf(134),
            idByName.get("SUPER_TANK_IV"),
            jar + ": " + META_ID_ENUM + " no longer puts SUPER_TANK_IV at 134 - the Super Tank tiers moved");
        assertEquals(
            Integer.valueOf(135),
            idByName.get("SUPER_CHEST_LV"),
            jar + ": " + META_ID_ENUM + " no longer puts SUPER_CHEST_LV at 135 - the Super Chest tiers moved");
        assertEquals(
            Integer.valueOf(139),
            idByName.get("SUPER_CHEST_IV"),
            jar + ": " + META_ID_ENUM + " no longer puts SUPER_CHEST_IV at 139 - the fix's upper meta gate is stale");
        for (Map.Entry<String, Integer> entry : idByName.entrySet()) {
            int id = entry.getValue()
                .intValue();
            if (id < 130 || id > 139) continue;
            String name = entry.getKey();
            assertTrue(
                name.startsWith("SUPER_TANK_") || name.startsWith("SUPER_CHEST_"),
                jar + ": "
                    + META_ID_ENUM
                    + " puts "
                    + name
                    + " at "
                    + id
                    + ", inside the 130-139 range the fix treats as Super Tank / Super Chest - the fix would "
                    + "clear the four debuffs for that machine's holder");
        }
    }

    /** Every enum constant's id, read from the enum's own {@code <clinit>} constructor calls. */
    private static Map<String, Integer> enumIds(ClassNode node) {
        Map<String, Integer> ids = new LinkedHashMap<String, Integer>();
        for (MethodNode method : node.methods) {
            if (!"<clinit>".equals(method.name)) continue;
            String name = null;
            int lastInt = Integer.MIN_VALUE;
            for (AbstractInsnNode insn : method.instructions.toArray()) {
                if (insn instanceof LdcInsnNode && ((LdcInsnNode) insn).cst instanceof String) {
                    name = (String) ((LdcInsnNode) insn).cst;
                } else if (insn instanceof IntInsnNode) {
                    lastInt = ((IntInsnNode) insn).operand;
                } else if (insn instanceof MethodInsnNode) {
                    MethodInsnNode call = (MethodInsnNode) insn;
                    if ("<init>".equals(call.name) && ENUM_INIT_DESC.equals(call.desc) && name != null) {
                        ids.put(name, Integer.valueOf(lastInt));
                        name = null;
                        lastInt = Integer.MIN_VALUE;
                    }
                }
            }
        }
        assertFalse(
            ids.isEmpty(),
            META_ID_ENUM + ": no enum constructor calls found - the parser or the class shape is stale");
        return ids;
    }

    /**
     * Proves the other half of the empty-tank fix: Patchee's own matcher no longer
     * reads contents while GT's {@code onUpdate} still does. Reads Patchee's own
     * compiled class from the test classpath — no GregTech jar needed, so this
     * always runs.
     */
    @Test
    void ourMatcherNoLongerRequiresContents() throws Exception {
        ClassNode node = new ClassNode();
        InputStream in = SuperTankRealJarTest.class
            .getResourceAsStream("/com/jointspaceforce/patchee/features/SuperTankFeature.class");
        if (in == null) {
            fail(
                "SuperTankFeature.class is not on the test classpath — the empty Super Tank fix's own matcher "
                    + "cannot be checked");
        }
        try {
            new ClassReader(in).accept(node, ClassReader.SKIP_DEBUG);
        } finally {
            in.close();
        }

        Set<String> strings = new LinkedHashSet<String>();
        Set<Integer> ints = new LinkedHashSet<Integer>();
        List<String> contentsGates = new ArrayList<String>();
        List<String> nbtCalls = new ArrayList<String>();
        for (MethodNode method : node.methods) {
            for (AbstractInsnNode insn : method.instructions.toArray()) {
                if (insn instanceof IntInsnNode) {
                    ints.add(Integer.valueOf(((IntInsnNode) insn).operand));
                } else if (insn instanceof LdcInsnNode) {
                    Object constant = ((LdcInsnNode) insn).cst;
                    if (constant instanceof Integer) {
                        ints.add((Integer) constant);
                    } else if (constant instanceof String) {
                        String text = (String) constant;
                        strings.add(text);
                        if ("mItemCount".equals(text) || "mFluid".equals(text)) {
                            contentsGates.add(method.name + " loads \"" + text + "\"");
                        }
                    }
                } else if (insn instanceof MethodInsnNode) {
                    MethodInsnNode call = (MethodInsnNode) insn;
                    if ("net/minecraft/nbt/NBTTagCompound".equals(call.owner)
                        || "net/minecraftforge/fluids/FluidStack".equals(call.owner)) {
                        nbtCalls.add(method.name + " calls " + call.owner + "." + call.name);
                    } else if ("getTagCompound".equals(call.name)) {
                        nbtCalls.add(method.name + " calls getTagCompound on " + call.owner);
                    }
                }
            }
        }

        assertTrue(
            contentsGates.isEmpty(),
            "the empty Super Tank fix must not read contents any more, but SuperTankFeature still loads the "
                + "GT content keys: "
                + contentsGates
                + " — an emptied tank would be skipped and the debuff would stay");
        assertTrue(
            nbtCalls.isEmpty(),
            "the empty Super Tank fix must not inspect NBT or fluid any more, but SuperTankFeature still does: "
                + nbtCalls
                + " — the matcher must key off the item class and meta only");
        assertTrue(
            ints.contains(Integer.valueOf(130)),
            "SuperTankFeature has no 130 constant — the GT Super Tank meta gate the empty-tank fix needs is gone");
        assertTrue(
            ints.contains(Integer.valueOf(139)),
            "SuperTankFeature has no 139 constant — the GT Super Chest meta gate the empty-tank fix needs is gone");
        assertTrue(
            strings.contains("gregtech.common.blocks.ItemMachines"),
            "SuperTankFeature never loads \"gregtech.common.blocks.ItemMachines\" — the fix no longer recognises "
                + "the carried Super Tank or Super Chest item");
    }

    /**
     * The jar's {@code ItemMachines.onUpdate}, or the only method with that
     * descriptor, or a failure naming the jar and the missing method. Production
     * jars carry the SRG name {@code func_77663_a}.
     */
    private static MethodNode onUpdate(ClassNode node, String jar) {
        MethodNode method = MethodLookup.find(node, "onUpdate", ON_UPDATE_DESC);
        if (method != null) {
            return method;
        }
        return fail(
            jar + ": "
                + ITEM_MACHINES_CLASS
                + " has no onUpdate"
                + ON_UPDATE_DESC
                + " method and no single method with that descriptor (the SRG name is accepted too) - "
                + "the Super Tank fix would find nothing to mirror");
    }

    /** The class node from the jar, reading code (only debug info is skipped). */
    private static ClassNode readClass(String jar, String internalName) throws IOException {
        try (ZipFile zip = new ZipFile(jar)) {
            ZipEntry entry = zip.getEntry(internalName + ".class");
            if (entry == null) {
                return fail(jar + ": no " + internalName + ".class - the Super Tank fix's class name is stale");
            }
            try (InputStream in = zip.getInputStream(entry)) {
                ClassNode node = new ClassNode();
                new ClassReader(in).accept(node, ClassReader.SKIP_DEBUG);
                return node;
            }
        }
    }

    /** Everything the assertions read, collected in one pass over the method. */
    private static final class Facts {

        /**
         * One entry per addPotionEffect (func_70690_d in production SRG jars) call, holding the receiver's owner class.
         */
        final List<String> potionCalls = new ArrayList<String>();

        /** Integer constants from SIPUSH/BIPUSH/LDC and LDC'd longs that fit an int. */
        final Set<Integer> ints = new LinkedHashSet<Integer>();

        /** Double constants from LDC. */
        final Set<Double> doubles = new LinkedHashSet<Double>();

        /** String constants from LDC. */
        final Set<String> strings = new LinkedHashSet<String>();

        /** The type of every instanceof check. */
        final Set<String> instanceOf = new LinkedHashSet<String>();

        /** owner.name of every GETSTATIC whose type is a Potion. */
        final List<String> potionFields = new ArrayList<String>();

        static Facts of(MethodNode method) {
            Facts facts = new Facts();
            for (AbstractInsnNode insn : method.instructions.toArray()) {
                if (insn instanceof IntInsnNode) {
                    facts.ints.add(Integer.valueOf(((IntInsnNode) insn).operand));
                } else if (insn instanceof LdcInsnNode) {
                    Object constant = ((LdcInsnNode) insn).cst;
                    if (constant instanceof Integer) {
                        facts.ints.add((Integer) constant);
                    } else if (constant instanceof Long) {
                        facts.ints.add(Integer.valueOf(((Long) constant).intValue()));
                    } else if (constant instanceof Double) {
                        facts.doubles.add((Double) constant);
                    } else if (constant instanceof String) {
                        facts.strings.add((String) constant);
                    }
                } else if (insn instanceof TypeInsnNode && insn.getOpcode() == Opcodes.INSTANCEOF) {
                    facts.instanceOf.add(((TypeInsnNode) insn).desc);
                } else if (insn instanceof MethodInsnNode) {
                    MethodInsnNode call = (MethodInsnNode) insn;
                    // GT dev jars name it addPotionEffect; production jars carry the SRG name func_70690_d.
                    if ("addPotionEffect".equals(call.name) || "func_70690_d".equals(call.name)) {
                        facts.potionCalls.add(call.owner);
                    }
                } else if (insn instanceof FieldInsnNode) {
                    FieldInsnNode field = (FieldInsnNode) insn;
                    if (field.getOpcode() == Opcodes.GETSTATIC && POTION_DESC.equals(field.desc)) {
                        facts.potionFields.add(field.owner + "." + field.name);
                    }
                }
            }
            return facts;
        }
    }
}
