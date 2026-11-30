package com.jointspaceforce.patchee.features;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BiConsumer;

import com.jointspaceforce.patchee.core.Feature;
import com.jointspaceforce.patchee.core.Outcome;
import com.jointspaceforce.patchee.core.PatchContext;
import com.jointspaceforce.patchee.core.Step;
import com.jointspaceforce.patchee.core.Toggles;

/**
 * Makes GT++'s Fish Trap work with plain shift-click and with
 * InventoryBogoSorter's move hotkeys.
 *
 * <p>
 * GT++'s {@code gtPlusPlus.core.container.ContainerFishTrap} has a broken
 * {@code func_82846_b}/{@code transferStackInSlot}: it copies the clicked stack,
 * calls {@code onSlotChanged}/{@code putStack} and returns {@code null} when the
 * size did not change, but it never calls {@code Container.mergeItemStack}, so a
 * plain shift-click moves nothing at all. Its 15 output slots (indices 0-14,
 * three rows of five) are {@code gtPlusPlus.core.slots.SlotNoInput} with
 * {@code isItemValid} false and {@code getSlotStackLimit} 0, so the trap is
 * drain-only: fish come out, nothing goes in.
 *
 * <p>
 * There are two halves. The <b>shift-click</b> half is a class-load rewrite by
 * {@link com.jointspaceforce.patchee.asm.FishTrapShiftClickTransformer}: the
 * broken body is replaced by {@link FishTrapShiftClick#transfer}, which does what
 * vanilla's {@code transferStackInSlot} does — drain the trap into the player's
 * inventory; the player-to-trap direction moves nothing because every output
 * slot refuses input. The <b>sorter</b> half registers the trap's output grid
 * with InventoryBogoSorter here, so space+click, alt+click and ctrl+click work in
 * the trap's GUI too. BogoSorter's absence skips only the hotkeys: shift-click is
 * fixed by the transformer alone.
 *
 * <p>
 * Step one loads the container class at post-init to register it with the
 * sorter, and that load is what runs the rewrite. Without InventoryBogoSorter the
 * class is first loaded when a trap opens, and the rewrite runs then.
 */
public final class GtppFishTrapFeature implements Feature {

    public static final String ID = GtppFishTrap.ID;

    private static final String BOGO_API_CLASS = "com.cleanroommc.bogosorter.BogoSortAPI";
    private static final String BOGO_API_INTERFACE = "com.cleanroommc.bogosorter.api.IBogoSortAPI";
    private static final String BUILDER_INTERFACE = "com.cleanroommc.bogosorter.api.ISortingContextBuilder";

    /** The trap's output grid is five slots per row. */
    private static final int ROW_SIZE = 5;

    @Override
    public String id() {
        return ID;
    }

    @Override
    public String configKey() {
        return GtppFishTrap.ENABLE_KEY;
    }

    @Override
    public boolean defaultEnabled() {
        return GtppFishTrap.DEFAULT_ENABLED;
    }

    @Override
    public String description() {
        return "GT++'s Fish Trap ignores plain shift-click; this drains the 15 output slots into the player's "
            + "inventory and registers the trap for InventoryBogoSorter so space/alt/ctrl-click work; the trap "
            + "takes no input.";
    }

    @Override
    public String disabledMessage() {
        return "[GtppFishTrap] disabled in config - GT++'s fish trap left as it is";
    }

    @Override
    public String failureMessage() {
        return "[GtppFishTrap] failed - GT++'s fish trap left as it is";
    }

    @Override
    public String targetClass() {
        return GtppFishTrap.TARGET_CLASS;
    }

    @Override
    public String missingTargetMessage() {
        return "[GtppFishTrap] GT++ is not installed - fish trap shift-click skipped";
    }

    @Override
    public List<Step> steps() {
        return Arrays.asList(this::registerSorterCompat, this::reportShiftClick);
    }

    /**
     * Step one: register the trap's output grid with InventoryBogoSorter, so the
     * sorter's move hotkeys are accepted in the trap's GUI.
     *
     * <p>
     * The group is the 15 outputs only (start 0, count 15, five per row): the
     * trap has no input slot to protect, and every output is {@code SlotNoInput}
     * with a stack limit of 0, so no custom insertable is registered — the trap
     * must never be filled by the sorter. Everything is reached by reflection so
     * Patchee loads on a server without BogoSorter.
     */
    private Outcome registerSorterCompat(PatchContext ctx) throws Exception {
        Class<?> apiClass = ctx.reflect()
            .find(BOGO_API_CLASS);
        if (apiClass == null) {
            ctx.log()
                .info("[GtppFishTrap] InventoryBogoSorter is not installed - sorter hotkeys skipped");
            return Outcome.SKIPPED;
        }

        Class<?> apiInterface = ctx.reflect()
            .find(BOGO_API_INTERFACE);
        Class<?> builderInterface = ctx.reflect()
            .find(BUILDER_INTERFACE);
        Class<?> containerClass = ctx.reflect()
            .find(GtppFishTrap.TARGET_CLASS);
        if (apiInterface == null || builderInterface == null || containerClass == null) {
            ctx.log()
                .error(
                    "[GtppFishTrap] BogoSorter API is incomplete (api={}, builder={}, container={})",
                    apiInterface,
                    builderInterface,
                    containerClass);
            return Outcome.FAILED;
        }

        // Validate the shape BEFORE registering anything: a changed API must fail
        // here, not inside another mod's sort loop.
        final Method addSlotGroup = builderInterface.getMethod("addSlotGroup", int.class, int.class, int.class);
        Method addCompat = apiInterface.getMethod("addCompat", Class.class, BiConsumer.class);

        Field instanceField = apiClass.getDeclaredField("INSTANCE");
        instanceField.setAccessible(true);
        Object api = instanceField.get(null);
        if (api == null) {
            ctx.log()
                .error("[GtppFishTrap] BogoSorter's BogoSortAPI.INSTANCE is null");
            return Outcome.FAILED;
        }

        final AtomicBoolean reported = new AtomicBoolean();
        BiConsumer<Object, Object> compat = (container, builder) -> {
            try {
                addSlotGroup.invoke(
                    builder,
                    Integer.valueOf(0),
                    Integer.valueOf(FishTrapShiftClick.TRAP_SLOTS),
                    Integer.valueOf(ROW_SIZE));
            } catch (ReflectiveOperationException | RuntimeException failure) {
                if (reported.compareAndSet(false, true)) {
                    ctx.log()
                        .error(
                            "[GtppFishTrap] could not add the trap sort group - the sorter's move hotkeys will "
                                + "be skipped",
                            failure);
                }
            }
        };

        addCompat.invoke(api, containerClass, compat);

        ctx.log()
            .info(
                "[GtppFishTrap] armed - GT++ fish trap is sortable (outputs 0-14, 5 per row); the trap takes no "
                    + "input");
        return Outcome.APPLIED;
    }

    /**
     * Step two: publish the authoritative switches and report whether the
     * class-load shift-click rewrite is in place.
     *
     * <p>
     * With InventoryBogoSorter installed, step one has already loaded the
     * container class at post-init to register it, and that load is what runs the
     * rewrite, so the answer here is normally available. Without the sorter the
     * class is first loaded when a trap opens, long after postInit, so "not
     * patched yet" is then the normal case and is reported as
     * {@link Outcome#SKIPPED} — this step must not fail merely because the class
     * has not loaded. {@link Outcome#FAILED} is reserved for the transformer
     * having seen a shape it did not know and refused to touch.
     */
    private Outcome reportShiftClick(PatchContext ctx) {
        Toggles toggles = ctx.toggles();
        GtppFishTrap.configure(toggles.masterEnabled(), toggles.featureEnabled(ID));
        if (FishTrapShiftClick.applied()) {
            ctx.log()
                .info(
                    "[GtppFishTrap] armed - plain shift-click drains caught fish into the player's inventory "
                        + "(class-load patch applied)");
            return Outcome.APPLIED;
        }
        if (FishTrapShiftClick.refused()) {
            ctx.log()
                .error(
                    "[GtppFishTrap] NOT armed - the class-load shift-click patch was refused (see the "
                        + "[GtppFishTrap] shape ERROR above); shift-click still moves nothing");
            return Outcome.FAILED;
        }
        ctx.log()
            .info(
                "[GtppFishTrap] GT++'s container has not loaded yet - the shift-click patch applies when the "
                    + "first trap opens");
        return Outcome.SKIPPED;
    }
}
