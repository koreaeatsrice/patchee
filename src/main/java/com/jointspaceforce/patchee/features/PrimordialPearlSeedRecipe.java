package com.jointspaceforce.patchee.features;

import java.util.Collections;
import java.util.List;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.CraftingManager;
import net.minecraft.item.crafting.ShapelessRecipes;
import net.minecraft.nbt.NBTTagCompound;

import com.jointspaceforce.patchee.core.Outcome;
import com.jointspaceforce.patchee.core.PatchContext;

import cpw.mods.fml.common.Loader;
import cpw.mods.fml.common.registry.GameRegistry;

/**
 * Adds the crafting-grid recipe that turns one Thaumcraft Primordial Pearl into
 * one 1/1/1 CropsNH Primordial Berry seed.
 *
 * <p>
 * The pearl is {@code Thaumcraft:ItemEldritchObject} at metadata 3. That item
 * has five metadata variants, so the recipe names the exact metadata; a
 * wildcard would also accept the Eldritch Eye, the Crimson Rites, the Runed
 * Tablet and the Eldritch Obelisk Placer. The seed is
 * {@code cropsnh:genericSeed} at metadata 0, and its NBT is the shape CropsNH's
 * SeedData reads: {@code crop=cropsnh:primordialBerry}, {@code gr}, {@code ga}
 * and {@code re} at 1, and {@code scan=true} so the 1/1/1 stats are visible at
 * once.
 *
 * <p>
 * Neither mod is a compile dependency. Both items are looked up by registry
 * name at postInit. A mod that is not installed is one INFO skip; a loaded mod
 * whose item is missing is an ERROR and the recipe is left out. Crafting in 1.7.10
 * is server-authoritative, so a stock client that clicks the empty result slot
 * still crafts on the server, but it sees no result and the window resyncs. A
 * client that also runs Patchee registers the same recipe for itself and sees
 * the result and the NEI page.
 */
public final class PrimordialPearlSeedRecipe {

    /** Thaumcraft's mod id. */
    public static final String THAUMCRAFT_MODID = "Thaumcraft";

    /** Thaumcraft's Eldritch Object item registry name. */
    public static final String PEARL_ITEM = "ItemEldritchObject";

    /** The Primordial Pearl metadata on that item. */
    public static final int PEARL_META = 3;

    /** CropsNH's mod id. */
    public static final String CROPS_MODID = "cropsnh";

    /** CropsNH's generic seed item registry name. */
    public static final String SEED_ITEM = "genericSeed";

    /** CropsNH's generic seed metadata. */
    public static final int SEED_META = 0;

    /** The crop card name CropsNH stores on the seed. */
    public static final String CROP_NAME = "cropsnh:primordialBerry";

    /** The growth, gain and resistance stat the seed carries. */
    public static final byte STAT = 1;

    private PrimordialPearlSeedRecipe() {}

    /** The exact NBT CropsNH's SeedData reads back. */
    public static NBTTagCompound seedTag() {
        NBTTagCompound tag = new NBTTagCompound();
        tag.setString("crop", CROP_NAME);
        tag.setByte("gr", STAT);
        tag.setByte("ga", STAT);
        tag.setByte("re", STAT);
        tag.setBoolean("scan", true);
        return tag;
    }

    /** Builds one 1/1/1, already-scanned seed stack. */
    public static ItemStack seedStack(Item seed) {
        ItemStack stack = new ItemStack(seed, 1, SEED_META);
        stack.setTagCompound(seedTag());
        return stack;
    }

    /** True when both mods are loaded, regardless of whether their items registered. */
    public static boolean modsLoaded() {
        return Loader.isModLoaded(THAUMCRAFT_MODID) && Loader.isModLoaded(CROPS_MODID);
    }

    /** True when a stack is the one 1/1/1 seed this recipe makes. */
    public static boolean hasSeedTag(ItemStack stack) {
        if (stack == null || stack.stackSize != 1 || stack.getItemDamage() != SEED_META) {
            return false;
        }
        NBTTagCompound tag = stack.getTagCompound();
        return tag != null && CROP_NAME.equals(tag.getString("crop"))
            && tag.getByte("gr") == STAT
            && tag.getByte("ga") == STAT
            && tag.getByte("re") == STAT
            && tag.getBoolean("scan");
    }

    /** True when a stack is the single Primordial Pearl the recipe consumes. */
    public static boolean isPearl(ItemStack stack, Item pearl) {
        return stack != null && pearl != null
            && stack.getItem() == pearl
            && stack.getItemDamage() == PEARL_META
            && stack.stackSize == 1;
    }

    /**
     * Adds the recipe once. A missing mod is a quiet skip, not an error.
     */
    public static Outcome apply(PatchContext ctx) {
        if (!modsLoaded()) {
            ctx.log()
                .info("[PrimordialPearlSeedRecipe] Thaumcraft or CropsNH is not installed - recipe skipped");
            return Outcome.SKIPPED;
        }
        Item pearl = GameRegistry.findItem(THAUMCRAFT_MODID, PEARL_ITEM);
        Item seed = GameRegistry.findItem(CROPS_MODID, SEED_ITEM);
        if (pearl == null || seed == null) {
            ctx.log()
                .error(
                    "[PrimordialPearlSeedRecipe] cannot add the recipe: pearl={} seed={} (a loaded mod no longer registers the expected item)",
                    pearl,
                    seed);
            return Outcome.FAILED;
        }
        if (findRecipe(pearl, seed) != null) {
            ctx.log()
                .info("[PrimordialPearlSeedRecipe] recipe is already present - nothing to add");
            return Outcome.SKIPPED;
        }
        CraftingManager.getInstance()
            .getRecipeList()
            .add(buildRecipe(pearl, seed));
        ctx.log()
            .info(
                "[PrimordialPearlSeedRecipe] armed - recipe added: 1 Primordial Pearl (metadata 3) -> 1 1/1/1 Primordial Berry seed");
        return Outcome.APPLIED;
    }

    /**
     * The post-boot self-check: read the crafting recipe list back and prove
     * the one-pearl-to-seed recipe is really there. Returns {@code null} when
     * a mod is not loaded; a loaded mod whose item is missing is a
     * {@code "FAIL "} line. Otherwise a one-line string starting with
     * {@code "PASS "} or {@code "FAIL "}. Never throws.
     */
    public static String selfTest() {
        try {
            if (!modsLoaded()) {
                return null;
            }
            Item pearl = GameRegistry.findItem(THAUMCRAFT_MODID, PEARL_ITEM);
            Item seed = GameRegistry.findItem(CROPS_MODID, SEED_ITEM);
            if (pearl == null || seed == null) {
                return "FAIL the Primordial Pearl seed recipe cannot be checked: "
                    + (pearl == null ? "Thaumcraft:ItemEldritchObject is missing" : "cropsnh:genericSeed is missing");
            }
            if (findRecipe(pearl, seed) != null) {
                return "PASS the Primordial Pearl seed recipe is present: 1 pearl (metadata 3) -> 1 1/1/1 Primordial Berry seed";
            }
            return "FAIL the Primordial Pearl seed recipe was not found in the crafting recipe list";
        } catch (Exception | LinkageError failure) {
            return "FAIL the Primordial Pearl seed recipe check crashed: " + failure;
        }
    }

    /** Builds the one-pearl shapeless recipe; kept pure so a unit test can inspect it. */
    static ShapelessRecipes buildRecipe(Item pearl, Item seed) {
        return new ShapelessRecipes(seedStack(seed), Collections.singletonList(new ItemStack(pearl, 1, PEARL_META)));
    }

    /** The matching recipe's output, or {@code null} when it is not registered. */
    private static ItemStack findRecipe(Item pearl, Item seed) {
        List<?> recipes = CraftingManager.getInstance()
            .getRecipeList();
        for (Object entry : recipes) {
            if (entry instanceof ShapelessRecipes && matchesRecipe((ShapelessRecipes) entry, pearl, seed)) {
                return ((ShapelessRecipes) entry).getRecipeOutput();
            }
        }
        return null;
    }

    /** True when a shapeless recipe is exactly one pearl in, one tagged seed out. */
    static boolean matchesRecipe(ShapelessRecipes recipe, Item pearl, Item seed) {
        if (recipe == null) {
            return false;
        }
        ItemStack output = recipe.getRecipeOutput();
        if (output == null || output.getItem() != seed || !hasSeedTag(output)) {
            return false;
        }
        List<?> inputs = recipe.recipeItems;
        if (inputs == null || inputs.size() != 1) {
            return false;
        }
        Object only = inputs.get(0);
        return only instanceof ItemStack && isPearl((ItemStack) only, pearl);
    }
}
