package com.jointspaceforce.patchee.features;

import java.util.ArrayList;
import java.util.List;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.FrameNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.LabelNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * The ChestplateFlight byte patch: three small, independent edits inside IC2's
 * {@code ItemArmorQuantumSuit.useJetpack(EntityPlayer, boolean)}.
 *
 * <p>
 * <b>1. Hover vertical speed.</b> The shipped GTNH IC2 build computes the rise as
 *
 * <pre>
 * motionY = Math.min(motionY + f4 * 0.2f, 0.6000000238418579d); // offsets 196-221
 * </pre>
 *
 * and then, only while hovering, clamps it to a local {@code v} chosen from
 * three constants (offsets 224-261):
 *
 * <pre>
 * v = -0.025f; // hover, no key
 * if (Keyboard.isSneakKeyDown(player)) v = -0.1f; // &lt;- defect: sinks at 0.1
 * if (Keyboard.isJumpKeyDown(player)) v = 0.1f; // &lt;- defect: climbs at 0.1
 * </pre>
 *
 * followed by {@code if (motionY > v) motionY = v;} and
 * {@code if (oldMotionY > motionY) motionY = oldMotionY;} (offsets 263-294).
 *
 * <p>
 * The fix rewrites <b>the jump clamp only</b>: that {@code 0.1f} becomes
 * {@code +}{@value FlightTiers#QUANTUM_HOVER_ASCENT}, the Quantum rung of the
 * flight ladder — the midpoint between the Advanced Nano's stock 0.2 and
 * creative flight's 0.375 (offsets 306-318
 * are the
 * {@code func_70060_a(0.0f, 0.4f, 0.02f)} call, left untouched; the sideways
 * speed is a separate axis and is not part of the ladder). The descent is
 * <b>not</b> a rewrite: the stock {@code -0.1f} literal is deliberately kept in
 * the class (Hodgepodge matches {@code -0.025f} by value on this same method, and
 * keeping every stock literal is the rule for composing with value-matching
 * mixins), and the patch <b>injects</b> two instructions right after the stock
 * sneak store:
 *
 * <pre>
 * if (isSneakKeyDown(player)) {
 *     v = -0.1f; // stock, untouched
 *     v = -0.2875f; // &lt;- inserted: LDC + FSTORE, same local
 * }
 * </pre>
 *
 * The two writes are one decision: the climb is never raised without the sink
 * matching it, and both are the Quantum rung, the midpoint of 0.2 and 0.375. The
 * no-input {@code -0.025f} literal is never touched either, so hovering still
 * hovers, and the {@code 0.6d} ceiling is left in place (the patch does not write
 * it any more; the shape check still requires exactly one).
 *
 * <p>
 * Both sites are found by <i>shape</i>, never by the value of their neighbours:
 *
 * <pre>
 * INVOKEVIRTUAL ic2/core/util/Keyboard.isJumpKeyDown (LEntityPlayer;)Z
 * IFEQ ...
 * LDC &lt;float&gt;        // 0.1f stock, or +0.2875 once this patch has run
 * FSTORE &lt;local&gt;     // the local both writes / the sneak store use
 * </pre>
 *
 * <p>
 * The sneak site, earlier in the method, is an {@code LDC float} of the
 * <b>stock</b> {@value ChestplateFlight#IC2_SNEAK_CLAMP} immediately followed by an
 * {@code FSTORE} of that <i>same</i> local. Only the stock value is accepted, so
 * the injected descent store is never mistaken for a second site: the site count
 * stays one on a patched class. Presence of the edit is decided separately, by
 * {@code descentPatched}: the exact sequence {@code LDC -0.1f, FSTORE local,
 * LDC -0.2875f, FSTORE local}. A class that already carries it reports
 * {@link State#ALREADY_PATCHED}; it is never injected a second time.
 *
 * <p>
 * A missing sneak site is not a refusal: the lift is then <b>skipped</b> with a
 * reason, because raising the climb alone is exactly the owner's bug. With
 * nothing left to apply the bytes are unchanged ({@link State#ALREADY_PATCHED},
 * {@link Result#skipped()}), and neither value is written.
 *
 * <p>
 * <b>2. Hold altitude (shift + space).</b> Holding both keys gives the jump
 * target (the jump test runs after the sneak test), and IC2's clamp chain can only
 * <i>lower</i> {@code motionY}. That is the defect this edit fixes: the previous
 * tick ends at {@code (written - pull) * 0.98} — {@code -0.0784} after a hold tick —
 * and the next tick's thrust {@code min(motionY + power * 0.2, 0.6)} may leave that
 * below zero, so a clamp target does nothing and the leftover pull sinks the
 * player by whatever is left. It depends on energy and key state, which is why the
 * sink is intermittent. A target at the clamp cannot fix that; only flooring the
 * motion can.
 *
 * <p>
 * Edit 2 therefore appends one branch at the <b>end</b> of the hover block, after
 * the {@code oldMotionY} restore store and immediately before the
 * {@code ldc2_w 8.0d} that begins the energy cost:
 *
 * <pre>
 * if (hover &amp;&amp; isSneakKeyDown(player) &amp;&amp; isJumpKeyDown(player)) {
 *     player.motionY = 0.0d; // &lt;- inserted, after every clamp write
 * }
 * </pre>
 *
 * It sits past the clamp branch's join label, so <i>both</i> paths through the
 * clamp chain reach it: nothing can re-apply the pull or leave a climb behind.
 * That same label is also where the {@code if (hover)} test branches when hover
 * is off ({@code iload_2} at offset 224, {@code ifeq 297} in the shipped build),
 * so the fall-through reaches the new block with hover off too. It therefore
 * repeats the hover test as its first instruction — {@code ILOAD} of the hover
 * flag and {@code IFEQ} to the block's own end — and is skipped entirely when
 * hover mode is off. Without that gate, plain jetpack flight and the
 * crouch-jump on the ground would be zeroed by holding sneak + jump.
 *
 * <p>
 * Each key alone keeps its meaning ({@code (+,-)} sinks at the patched descent
 * speed, {@code (-,+)} climbs at the patched ascent speed).
 *
 * <p>
 * The anchor is found by shape, never by name: the restore store is the one
 * {@code PUTFIELD} of the field the clamp writes (same owner, same name, same
 * {@code D} descriptor) whose next real instruction is {@code LDC2_W 8.0d}, with a
 * label between the two (the join of the clamp branches). Exactly one such store
 * and exactly one {@code 8.0d} literal must be present; anything else is refused
 * with a reason, never guessed. The keyboard field, the sneak and jump queries and
 * the player local are copied from the method's own instructions.
 *
 * <p>
 * The branch adds a new label at its join and one {@code F_SAME} frame there (same
 * locals, empty stack — the hold adds no local), so the class needs
 * {@code COMPUTE_MAXS}, never {@code COMPUTE_FRAMES}. Presence of the edit is
 * decided separately, by {@code holdsMotion}: the exact triple
 * {@code ALOAD player, DCONST_0, PUTFIELD motionY} — the store's owner, name and
 * {@code D} descriptor are all checked — behind an {@code ILOAD} of the hover flag
 * and an {@code IFEQ} to that join label. A bare {@code DCONST_0} store without
 * the hover gate is not this patch's form, so a stale half-patch is never
 * mistaken for done. A class that already carries it reports
 * {@link State#ALREADY_PATCHED} and is never injected a second time.
 *
 * <p>
 * <b>Hodgepodge.</b> GTNH's Hodgepodge ships
 * {@code mixins.late.ic2.MixinIc2QuantumSuitHoverMode}, a {@code @ModifyConstant}
 * on this same method that replaces the {@code -0.025f} literal with
 * {@code 0.0f} when its {@code fixIc2HoverMode} switch is on (the default). None
 * of the three edits reads, writes or matches that literal, and Hodgepodge only
 * needs {@code -0.025f} to still exist, so the two patches compose in
 * <b>either</b> order. Edit 2 cannot collide with it at all: the hold case is
 * reached only when <i>both</i> keys are down and never passes through the
 * default constant. Order-independence is checked by
 * {@code ChestplateFlightPatchTest} and by {@code tools/matcher-check} by
 * running the patch over both the stock bytes and the Hodgepodge-rewritten bytes
 * ({@code 0.0f} in the default clamp) and asserting every edit survives.
 *
 * <p>
 * <b>3. Ground guard.</b> The method ends by clearing {@code fallDistance}
 * ({@code field_70143_R}), {@code field_70140_Q} and calling
 * {@code IC2.platform.resetPlayerInAirTime(player)}, which reflectively zeroes
 * the server's {@code NetHandlerPlayServer.floatingTickCount} — vanilla's
 * anti-fly counter. The guard is one branch at method entry:
 *
 * <pre>
 * if (hover &amp;&amp; ChestplateFlightHooks.skipGrounded(player)) return false;
 * </pre>
 *
 * gated on the method's own hover flag (local 2), so it runs <i>only</i> while
 * hover mode is on: hover-off jetpack flight keeps stock IC2 behaviour on the
 * ground as well. With hover on, a player standing on the ground no longer looks
 * like they are flying. The armour tick runs <b>before</b> the jump and gravity
 * step ({@code EntityPlayer.onLivingUpdate} calls {@code inventory.decrementAnimations()}
 * at {@code EntityPlayer.java:610}, then {@code super.onLivingUpdate()} at
 * {@code :613}), so on the takeoff tick {@code motionY} is still 0 and the guard
 * does fire; lift-off comes from vanilla's own 0.42 jump impulse, not from the
 * jetpack, and the jetpack takes over on the next tick.
 *
 * <p>
 * Skipping the tick also skips that tick's return value, which IC2 stores as
 * {@code lastJetpackUsed} and uses to decide whether the jetpack loop sound keeps
 * playing; the sound stops on those grounded, non-rising ticks. Nothing else
 * consumes the value - in particular this method contains no container sync.
 *
 * <p>
 * Everything is deliberately suspicious: the method must exist with the expected
 * descriptor, the method must carry exactly one 0.6 ascent ceiling, exactly one
 * jump-clamp site of the shape above, and at most one stock sneak-clamp site
 * storing to the same local before it. Any other shape is refused with a reason
 * and the class is handed back untouched. A <i>missing</i> sneak site is not a
 * refusal: the lift is then skipped (the climb is never written without the
 * matching sink) and the
 * result is {@link State#PARTIAL} when the hold or the guard still went in, or
 * {@link State#ALREADY_PATCHED} with {@link Result#skipped()} when nothing else was
 * requested. Idempotent: a second pass over patched bytes reports
 * {@link State#ALREADY_PATCHED}.
 */
public final class ChestplateFlightPatch {

    /** The class IC2 ships, as the class loader names it. */
    public static final String TARGET_CLASS = "ic2.core.item.armor.ItemArmorQuantumSuit";

    /** The same class, in internal (slash) form. */
    public static final String TARGET_INTERNAL_NAME = "ic2/core/item/armor/ItemArmorQuantumSuit";

    /** The one method this patch touches. */
    public static final String METHOD_NAME = "useJetpack";

    /** {@code (EntityPlayer, boolean) -> boolean}: the second argument is the hover flag. */
    public static final String METHOD_DESC = "(Lnet/minecraft/entity/player/EntityPlayer;Z)Z";

    /**
     * The local carrying the method's {@code hover} flag: the second argument,
     * local 2. The shipped build loads it with {@code iload_2} at offset 224 and
     * branches with {@code ifeq 297}; the whole hover block is entered only when it
     * is non-zero. The patch never guesses it: {@link #hoverTestLoadsLocal} checks
     * the method's own {@code if (hover)} test against this index and refuses the
     * class when it does not match.
     */
    public static final int HOVER_FLAG_LOCAL = 2;

    /** The Patchee class holding the injected method. */
    public static final String HOOK_OWNER = "com/jointspaceforce/patchee/features/ChestplateFlightHooks";

    /** The injected ground-guard predicate. */
    public static final String GUARD_HOOK = "skipGrounded";

    /** {@code (EntityPlayer) -> boolean}. */
    public static final String GUARD_HOOK_DESC = "(Lnet/minecraft/entity/player/EntityPlayer;)Z";

    /** IC2's keyboard helper — the class the jump/sneak checks are called on. */
    public static final String KEYBOARD_OWNER = "ic2/core/util/Keyboard";

    /** The jump-key query that guards the hover climb clamp. */
    public static final String JUMP_KEY = "isJumpKeyDown";

    /** {@code (EntityPlayer) -> boolean}. */
    public static final String JUMP_KEY_DESC = "(Lnet/minecraft/entity/player/EntityPlayer;)Z";

    /** The normal ascent ceiling as the class stores it: {@code (double) 0.6f}. */
    public static final double ASCENT_CEILING_CONSTANT = 0.6000000238418579d;

    /** IC2's stock hover+jump clamp. */
    public static final float HOVER_JUMP_CLAMP = ChestplateFlight.IC2_HOVER_JUMP_CLAMP;

    /**
     * The value this patch writes at the jump site: the Quantum rung, the midpoint
     * of the Advanced Nano's 0.2 and creative's 0.375.
     */
    public static final float HOVER_JUMP_LIFTED = ChestplateFlight.hoverAscentTarget();

    /** IC2's stock hover+sneak clamp. */
    public static final float STOCK_SNEAK_CLAMP = ChestplateFlight.IC2_SNEAK_CLAMP;

    /**
     * The descent value this patch injects right after the stock sneak store: the
     * exact negation of the jump value, read from the pure decision so the two can
     * never drift apart.
     */
    public static final float SNEAK_LIFTED = ChestplateFlight.hoverDescentTarget();

    /**
     * The vertical target for shift + space: hold altitude, no drift either way.
     * Read from the pure decision table, not a second literal, so the float the
     * table answers is the one the unit tests pin. It is {@code 0.0f}; the patch
     * writes {@link #HOLD_MOTION}, the same decision as a double.
     */
    public static final float HOLD_ALTITUDE_TARGET = ChestplateFlight.hoverVerticalTarget(true, true, true);

    /**
     * The value the hold stores into {@code motionY}: zero.
     *
     * <p>
     * One tick moves the player by {@code motionY} and only then subtracts the
     * dimension's pull and multiplies by {@code 0.98}, so zero is the one written
     * value that moves nobody. Writing the pull instead would move the player 0.08
     * a tick and climb; writing a small positive clamp target lets the leftover
     * pull through, because the clamp can only lower {@code motionY}.
     */
    public static final double HOLD_MOTION = 0.0d;

    /**
     * The {@code ldc2_w} that begins the energy cost, right after the hover block:
     * {@code double 8.0d} ({@code 10.0d} while hovering). The hold is inserted
     * immediately before it.
     */
    public static final double ENERGY_COST_CONSTANT = 8.0d;

    /** {@code motionY}'s descriptor; the field's name and owner are read from the bytes. */
    public static final String MOTION_DESC = "D";

    /** How many hover-clamp sites a healthy class has. */
    public static final int SITE_COUNT = 1;

    /** How many ascent-ceiling literals a healthy class has. */
    public static final int ASCENT_CEILING_SITES = 1;

    /** How many hover+sneak clamp sites a healthy class has. */
    public static final int SNEAK_SITE_COUNT = 1;

    /** The detail when the lift could not be applied because the sneak site is absent. */
    static final String LIFT_SKIPPED_ALONE = "the hover+sneak clamp site is not in these bytes, so the climb was left at stock (raising it without the matching sink would put the asymmetry back); nothing else was requested";

    /** Appended to the detail when other edits were made but the lift could not be. */
    static final String LIFT_SKIPPED_SUFFIX = ", climb and sink left at stock: the hover+sneak clamp site is not in these bytes, so raising the climb alone would put the asymmetry back";

    /** What {@link #apply} found and did. */
    public enum State {

        /** At least one requested edit was made; {@link Result#bytes()} is the patched class. */
        PATCHED,

        /**
         * No edit was made: either every requested edit was already in place, or
         * none of them could be placed here. Bytes are unchanged and
         * {@link Result#detail()} says which.
         */
        ALREADY_PATCHED,

        /**
         * At least one requested edit was made, and at least one requested edit
         * could not be located in these bytes and was skipped with a reason;
         * {@link Result#bytes()} is the patched class.
         */
        PARTIAL,

        /** The class is not the shape this patch knows; bytes are unchanged. */
        UNEXPECTED_SHAPE
    }

    /** The outcome of one {@link #apply} call. */
    public static final class Result {

        private final State state;
        private final byte[] bytes;
        private final int sites;
        private final boolean liftApplied;
        private final boolean guardApplied;
        private final boolean holdApplied;
        private final boolean skipped;
        private final String detail;

        Result(State state, byte[] bytes, int sites, boolean liftApplied, boolean guardApplied, boolean holdApplied,
            boolean skipped, String detail) {
            this.state = state;
            this.bytes = bytes;
            this.sites = sites;
            this.liftApplied = liftApplied;
            this.guardApplied = guardApplied;
            this.holdApplied = holdApplied;
            this.skipped = skipped;
            this.detail = detail;
        }

        public State state() {
            return state;
        }

        /** The class bytes to hand back to the loader (never null). */
        public byte[] bytes() {
            return bytes;
        }

        /** How many edits this pass made (0 for an already-patched class). */
        public int sites() {
            return sites;
        }

        /** True when this pass rewrote the hover+jump clamp and injected the descent store. */
        public boolean liftApplied() {
            return liftApplied;
        }

        /** True when this pass injected the ground guard. */
        public boolean guardApplied() {
            return guardApplied;
        }

        /** True when this pass injected the shift+space hold. */
        public boolean holdApplied() {
            return holdApplied;
        }

        /** True when a requested edit was skipped because its site is absent. */
        public boolean skipped() {
            return skipped;
        }

        /** What was wrong, or what was done, in one line. */
        public String detail() {
            return detail;
        }
    }

    private ChestplateFlightPatch() {}

    /**
     * Apply the requested edits.
     *
     * @param original the class bytes as the loader sees them
     * @param lift     rewrite <b>both</b> hover clamps: jump to
     *                 {@link #HOVER_JUMP_LIFTED}, sneak to {@link #SNEAK_LIFTED}
     * @param guard    inject the on-the-ground early return
     * @param hold     inject the shift + space hold-altitude branch
     */
    public static Result apply(byte[] original, boolean lift, boolean guard, boolean hold) {
        if (original == null || original.length == 0) {
            return fail(original, "the class bytes are empty");
        }
        ClassNode node;
        try {
            node = read(original);
        } catch (RuntimeException unreadable) {
            return fail(original, "the class bytes could not be read: " + unreadable);
        }
        if (!TARGET_INTERNAL_NAME.equals(node.name)) {
            return fail(original, "this is " + node.name + ", not " + TARGET_INTERNAL_NAME);
        }
        MethodNode method = findTarget(node);
        if (method == null) {
            return fail(original, "no " + METHOD_NAME + METHOD_DESC + " method in " + TARGET_CLASS);
        }
        if ((method.access & Opcodes.ACC_STATIC) != 0) {
            return fail(
                original,
                METHOD_NAME + " is static, so local 1 is not the player and this patch cannot locate it");
        }
        if (!hoverTestLoadsLocal(method, HOVER_FLAG_LOCAL)) {
            return fail(
                original,
                "the if (hover) test in " + METHOD_NAME
                    + " does not load local "
                    + HOVER_FLAG_LOCAL
                    + ", so the hover gate on the shift+space hold and the ground guard cannot be placed without "
                    + "guessing");
        }

        int ceilings = countAscentCeilings(method);
        if (ceilings != ASCENT_CEILING_SITES) {
            return fail(
                original,
                "expected exactly " + ASCENT_CEILING_SITES
                    + " ascent ceiling literal ("
                    + ASCENT_CEILING_CONSTANT
                    + ") in "
                    + METHOD_NAME
                    + ", found "
                    + ceilings);
        }

        List<LdcInsnNode> sites = jumpClampSites(method);
        if (sites.size() != SITE_COUNT) {
            return fail(
                original,
                "expected exactly " + SITE_COUNT
                    + " hover+jump clamp site (isJumpKeyDown -> ifeq -> ldc float -> fstore), found "
                    + sites.size());
        }
        LdcInsnNode clamp = sites.get(0);
        float current = ((Float) clamp.cst).floatValue();
        if (current != HOVER_JUMP_CLAMP && current != HOVER_JUMP_LIFTED) {
            return fail(
                original,
                "the hover+jump clamp is " + current + ", expected " + HOVER_JUMP_CLAMP + " or " + HOVER_JUMP_LIFTED);
        }
        int clampLocal = storedLocal(clamp);

        List<LdcInsnNode> sneakSites = sneakClampSites(method, clamp, clampLocal);
        if (sneakSites.size() > SNEAK_SITE_COUNT) {
            return fail(
                original,
                "expected at most " + SNEAK_SITE_COUNT
                    + " hover+sneak clamp site (ldc float -> fstore to local "
                    + clampLocal
                    + ", before the jump clamp), found "
                    + sneakSites.size());
        }
        LdcInsnNode sneak = sneakSites.isEmpty() ? null : sneakSites.get(0);

        HoldCode holdCode = null;
        HoldAnchor holdAnchor = null;
        boolean holdDone = holdsMotion(method, clamp);
        if (hold && !holdDone) {
            holdCode = holdCode(method, clamp);
            if (holdCode == null) {
                return fail(
                    original,
                    "cannot find the keyboard field / sneak query / jump query / player local around the jump "
                        + "clamp, so the shift+space branch cannot be built");
            }
            holdAnchor = holdAnchor(method, clamp);
            if (holdAnchor == null) {
                return fail(
                    original,
                    "cannot find exactly one oldMotionY restore store (a PUTFIELD of the clamp's own field whose "
                        + "next instruction is ldc2_w 8.0d, with the clamp join label between them) after the hover "
                        + "clamps, so the shift+space branch cannot be placed without guessing");
            }
            if (holdAnchor.playerLocal != holdCode.playerLocal) {
                return fail(
                    original,
                    "the oldMotionY restore store reads player local " + holdAnchor.playerLocal
                        + " but the key queries read local "
                        + holdCode.playerLocal
                        + ", so the shift+space branch cannot be built");
            }
        }

        // The climb and the sink are one decision: the jump clamp plus the injected
        // descent store. A class without the stock sneak clamp site cannot be made
        // symmetric, so the lift is skipped rather than writing the ascent value
        // alone — that is the owner's bug.
        boolean liftDone = current == HOVER_JUMP_LIFTED && descentPatched(method, clampLocal);
        boolean guardDone = hasGuardHook(method);
        boolean liftApplicable = sneak != null;
        boolean needLift = lift && liftApplicable && !liftDone;
        boolean needGuard = guard && !guardDone;
        // The hold no longer lives in the jump-taken block, so it does not need the
        // stock sneak clamp site either: it is anchored on the oldMotionY restore
        // store at the end of the hover block, which both clamp paths reach. Because
        // that point is also where hover-off falls through, the block repeats the
        // hover test itself.
        boolean needHold = hold && !holdDone;
        boolean skipped = lift && !liftApplicable;
        if (!needLift && !needGuard && !needHold) {
            return new Result(
                State.ALREADY_PATCHED,
                original,
                0,
                false,
                false,
                false,
                skipped,
                skipped ? LIFT_SKIPPED_ALONE : "");
        }

        int sitesChanged = 0;
        if (needLift) {
            // The jump clamp is rewritten in place; the descent is an extra store
            // after the stock sneak store, so the stock -0.1f literal survives for
            // anything that matches it by value.
            clamp.cst = Float.valueOf(HOVER_JUMP_LIFTED);
            if (!descentPatched(method, clampLocal) && !insertDescent(method, sneak, clampLocal)) {
                return fail(
                    original,
                    "the stock hover+sneak store is not followed by an FSTORE to the clamp local, so the "
                        + "descent store cannot be placed");
            }
            sitesChanged++;
        }
        if (needHold) {
            insertHold(method, holdCode, holdAnchor);
            sitesChanged++;
        }
        if (needGuard) {
            insertGuard(method);
            sitesChanged++;
        }
        String detail = describe(needLift, needGuard, needHold);
        if (skipped) {
            return new Result(
                State.PARTIAL,
                write(node),
                sitesChanged,
                needLift,
                needGuard,
                needHold,
                true,
                detail + LIFT_SKIPPED_SUFFIX);
        }
        return new Result(State.PATCHED, write(node), sitesChanged, needLift, needGuard, needHold, false, detail);
    }

    private static Result fail(byte[] original, String detail) {
        return new Result(State.UNEXPECTED_SHAPE, original, 0, false, false, false, false, detail);
    }

    private static String describe(boolean lift, boolean guard, boolean hold) {
        StringBuilder text = new StringBuilder();
        if (lift) {
            text.append("hover vertical +/-")
                .append(HOVER_JUMP_LIFTED)
                .append(" (jump up, sneak down; was ")
                .append(HOVER_JUMP_CLAMP)
                .append(" / ")
                .append(STOCK_SNEAK_CLAMP)
                .append(')');
        }
        if (hold) {
            if (text.length() > 0) {
                text.append(", ");
            }
            text.append("shift+space motionY ")
                .append(HOLD_MOTION);
        }
        if (guard) {
            if (text.length() > 0) {
                text.append(", ");
            }
            text.append("ground guard");
        }
        return text.toString();
    }

    /** The one {@code useJetpack(EntityPlayer, boolean)} method. */
    private static MethodNode findTarget(ClassNode node) {
        for (MethodNode method : node.methods) {
            if (METHOD_NAME.equals(method.name) && METHOD_DESC.equals(method.desc)) {
                return method;
            }
        }
        return null;
    }

    /** How many {@code (double) 0.6f} literals the method carries. */
    private static int countAscentCeilings(MethodNode method) {
        int count = 0;
        for (AbstractInsnNode insn : method.instructions.toArray()) {
            if (insn instanceof LdcInsnNode) {
                Object cst = ((LdcInsnNode) insn).cst;
                if (cst instanceof Double && ((Double) cst).doubleValue() == ASCENT_CEILING_CONSTANT) {
                    count++;
                }
            }
        }
        return count;
    }

    /**
     * The hover+jump clamp constant: a {@code ldc} float immediately after an
     * {@code IFEQ} on {@code Keyboard.isJumpKeyDown}, stored straight into a local
     * by {@code FSTORE}. The <i>value</i> is checked by the caller, so the shape
     * survives a class that already carries this patch's number.
     */
    private static List<LdcInsnNode> jumpClampSites(MethodNode method) {
        List<LdcInsnNode> sites = new ArrayList<LdcInsnNode>();
        for (AbstractInsnNode insn : method.instructions.toArray()) {
            if (!isJumpKeyCall(insn)) {
                continue;
            }
            AbstractInsnNode branch = nextReal(insn.getNext());
            if (branch == null || branch.getOpcode() != Opcodes.IFEQ) {
                continue;
            }
            AbstractInsnNode value = nextReal(branch.getNext());
            if (!(value instanceof LdcInsnNode) || !(((LdcInsnNode) value).cst instanceof Float)) {
                continue;
            }
            AbstractInsnNode store = nextReal(value.getNext());
            if (store == null || store.getOpcode() != Opcodes.FSTORE) {
                continue;
            }
            sites.add((LdcInsnNode) value);
        }
        return sites;
    }

    /**
     * The stock hover+sneak clamp constant before the jump clamp: an {@code ldc}
     * float of exactly {@value #STOCK_SNEAK_CLAMP}, stored straight into the
     * <i>same</i> local the jump clamp writes.
     *
     * <p>
     * Only the stock value is accepted. The patched class keeps that literal and
     * carries one extra store after it, so accepting the patched value too would
     * double-count the site; the injected store has no {@code IFEQ} in front of it
     * anyway. Whether the edit is present is a separate question, asked by
     * {@link #descentPatched}.
     *
     * <p>
     * The list is empty for a class that has no sneak clamp at all. That is not a
     * refusal; the caller skips the lift, because the climb and the sink have to
     * move together.
     */
    private static List<LdcInsnNode> sneakClampSites(MethodNode method, AbstractInsnNode jumpClamp, int local) {
        List<LdcInsnNode> sites = new ArrayList<LdcInsnNode>();
        for (AbstractInsnNode insn : method.instructions.toArray()) {
            if (insn == jumpClamp) {
                return sites;
            }
            if (!(insn instanceof LdcInsnNode) || !(((LdcInsnNode) insn).cst instanceof Float)) {
                continue;
            }
            float constant = ((Float) ((LdcInsnNode) insn).cst).floatValue();
            if (constant != STOCK_SNEAK_CLAMP) {
                continue;
            }
            AbstractInsnNode store = nextReal(insn.getNext());
            if (store == null || store.getOpcode() != Opcodes.FSTORE || ((VarInsnNode) store).var != local) {
                continue;
            }
            sites.add((LdcInsnNode) insn);
        }
        return sites;
    }

    /**
     * True when the descent edit is already in these bytes: the exact sequence
     * {@code LDC float -0.1f, FSTORE local, LDC float -0.2875f, FSTORE local},
     * with labels and line numbers allowed in between.
     *
     * <p>
     * This is what makes a second pass idempotent: the stock literal stays, so the
     * site is still found, and this check is what stops the store being injected
     * a second time.
     */
    static boolean descentPatched(MethodNode method, int local) {
        for (AbstractInsnNode insn : method.instructions.toArray()) {
            if (!(insn instanceof LdcInsnNode) || !(((LdcInsnNode) insn).cst instanceof Float)) {
                continue;
            }
            if (((Float) ((LdcInsnNode) insn).cst).floatValue() != STOCK_SNEAK_CLAMP) {
                continue;
            }
            AbstractInsnNode store = nextReal(insn.getNext());
            if (store == null || store.getOpcode() != Opcodes.FSTORE || ((VarInsnNode) store).var != local) {
                continue;
            }
            AbstractInsnNode value = nextReal(store.getNext());
            if (!(value instanceof LdcInsnNode) || !(((LdcInsnNode) value).cst instanceof Float)) {
                continue;
            }
            if (((Float) ((LdcInsnNode) value).cst).floatValue() != SNEAK_LIFTED) {
                continue;
            }
            AbstractInsnNode again = nextReal(value.getNext());
            if (again != null && again.getOpcode() == Opcodes.FSTORE && ((VarInsnNode) again).var == local) {
                return true;
            }
        }
        return false;
    }

    /**
     * Insert the descent target right after the stock sneak store, inside the
     * sneak-taken block:
     *
     * <pre>
     * v = -0.1f; // stock, left alone
     * v = -0.2875f; // &lt;- LDC + FSTORE, same local
     * </pre>
     *
     * No label, no jump, no frame: the store is a plain overwrite in a straight
     * line, so the block's join label and its frame are untouched. That is why
     * {@code COMPUTE_MAXS} is enough.
     *
     * @return true when the two instructions were inserted
     */
    private static boolean insertDescent(MethodNode method, LdcInsnNode sneak, int local) {
        if (sneak == null) {
            return false;
        }
        AbstractInsnNode store = nextReal(sneak.getNext());
        if (store == null || store.getOpcode() != Opcodes.FSTORE || ((VarInsnNode) store).var != local) {
            return false;
        }
        InsnList inserted = new InsnList();
        inserted.add(new LdcInsnNode(Float.valueOf(SNEAK_LIFTED)));
        inserted.add(new VarInsnNode(Opcodes.FSTORE, local));
        method.instructions.insert(store, inserted);
        return true;
    }

    private static boolean isJumpKeyCall(AbstractInsnNode insn) {
        if (insn.getOpcode() != Opcodes.INVOKEVIRTUAL) {
            return false;
        }
        MethodInsnNode call = (MethodInsnNode) insn;
        return KEYBOARD_OWNER.equals(call.owner) && JUMP_KEY.equals(call.name) && JUMP_KEY_DESC.equals(call.desc);
    }

    /** The local index the clamp value is stored to. */
    private static int storedLocal(LdcInsnNode clamp) {
        AbstractInsnNode store = nextReal(clamp.getNext());
        return ((VarInsnNode) store).var;
    }

    /**
     * True when the method's own {@code if (hover)} test loads {@code local}: a
     * float literal (the stock {@value ChestplateFlight#HOVER_DEFAULT_TARGET}, or
     * {@code 0.0f} once Hodgepodge has rewritten it) stored into a local, with an
     * {@code IFEQ} and an {@code ILOAD} of {@code local} right in front of it.
     * Exactly one such test has to exist; the caller refuses anything else rather
     * than guessing where the hover flag lives.
     */
    static boolean hoverTestLoadsLocal(MethodNode method, int local) {
        int matches = 0;
        for (AbstractInsnNode insn : method.instructions.toArray()) {
            if (!(insn instanceof LdcInsnNode) || !(((LdcInsnNode) insn).cst instanceof Float)) {
                continue;
            }
            float constant = ((Float) ((LdcInsnNode) insn).cst).floatValue();
            if (constant != ChestplateFlight.HOVER_DEFAULT_TARGET && constant != 0.0f) {
                continue;
            }
            AbstractInsnNode store = nextReal(insn.getNext());
            if (store == null || store.getOpcode() != Opcodes.FSTORE) {
                continue;
            }
            AbstractInsnNode branch = previousReal(insn);
            if (branch == null || branch.getOpcode() != Opcodes.IFEQ) {
                continue;
            }
            AbstractInsnNode load = previousReal(branch);
            if (load == null || load.getOpcode() != Opcodes.ILOAD || ((VarInsnNode) load).var != local) {
                continue;
            }
            matches++;
        }
        return matches == 1;
    }

    /** The next instruction that is more than a label, line number or frame. */
    private static AbstractInsnNode nextReal(AbstractInsnNode insn) {
        AbstractInsnNode cursor = insn;
        while (cursor != null && cursor.getOpcode() < 0) {
            cursor = cursor.getNext();
        }
        return cursor;
    }

    /** The previous instruction that is more than a label, line number or frame. */
    private static AbstractInsnNode previousReal(AbstractInsnNode insn) {
        AbstractInsnNode cursor = insn.getPrevious();
        while (cursor != null && cursor.getOpcode() < 0) {
            cursor = cursor.getPrevious();
        }
        return cursor;
    }

    /** True when the method already starts with this patch's guard. */
    static boolean hasGuardHook(MethodNode method) {
        for (AbstractInsnNode insn : method.instructions.toArray()) {
            if (insn.getOpcode() != Opcodes.INVOKESTATIC) {
                continue;
            }
            MethodInsnNode call = (MethodInsnNode) insn;
            if (HOOK_OWNER.equals(call.owner) && GUARD_HOOK.equals(call.name) && GUARD_HOOK_DESC.equals(call.desc)) {
                return true;
            }
        }
        return false;
    }

    /**
     * True when the shift+space floor is already in these bytes: the exact triple
     * {@code ALOAD player, DCONST_0, PUTFIELD motionY} sitting after the jump clamp
     * value (i.e. inside the hover block), with the store writing the clamp's own
     * field (same owner, same name, {@code field_70181_x}, and the {@code D}
     * descriptor), behind an {@code ILOAD} of the hover flag and an {@code IFEQ}
     * to the block's join label. Stock IC2 carries no such gated store, so the
     * shape can only be this patch's own edit.
     *
     * <p>
     * The hover gate is part of the match on purpose: an earlier version of this
     * patch inserted the bare store, so bytes carrying that form must <i>not</i>
     * report {@link State#ALREADY_PATCHED}. Only the gated form counts as done.
     *
     * <p>
     * This is what makes a second pass idempotent: the edit adds instructions but
     * changes no constant, so the clamp site is still found and only this check
     * stops the branch being injected twice.
     */
    static boolean holdsMotion(MethodNode method, LdcInsnNode clamp) {
        FieldInsnNode motion = clampWriteField(clamp);
        if (motion == null) {
            return false;
        }
        for (AbstractInsnNode insn = clamp.getNext(); insn != null; insn = insn.getNext()) {
            if (insn.getOpcode() != Opcodes.DCONST_0) {
                continue;
            }
            AbstractInsnNode field = nextReal(insn.getNext());
            if (!(field instanceof FieldInsnNode) || field.getOpcode() != Opcodes.PUTFIELD) {
                continue;
            }
            // The store must write the clamp's own field, by owner, name and descriptor:
            // any other double store is not the hold.
            if (!sameField((FieldInsnNode) field, motion) || !MOTION_DESC.equals(((FieldInsnNode) field).desc)) {
                continue;
            }
            AbstractInsnNode load = previousReal(insn);
            if (load == null || load.getOpcode() != Opcodes.ALOAD) {
                continue;
            }
            if (isHoverGated(method, clamp, field)) {
                return true;
            }
        }
        return false;
    }

    /**
     * True when the store at {@code store} sits behind this patch's hover gate: an
     * {@code ILOAD} of {@link #HOVER_FLAG_LOCAL} and an {@code IFEQ} whose target is
     * a label after the store. A bare store with no such prefix is a stale
     * half-patch, not the finished form.
     */
    private static boolean isHoverGated(MethodNode method, AbstractInsnNode from, AbstractInsnNode store) {
        int storeIndex = method.instructions.indexOf(store);
        for (AbstractInsnNode insn = from; insn != null && insn != store; insn = insn.getNext()) {
            if (insn.getOpcode() != Opcodes.IFEQ) {
                continue;
            }
            LabelNode target = ((JumpInsnNode) insn).label;
            if (method.instructions.indexOf(target) <= storeIndex) {
                continue;
            }
            AbstractInsnNode load = previousReal(insn);
            if (load != null && load.getOpcode() == Opcodes.ILOAD && ((VarInsnNode) load).var == HOVER_FLAG_LOCAL) {
                return true;
            }
        }
        return false;
    }

    /**
     * The four pieces the hold branch needs, copied from the method itself: the
     * {@code GETSTATIC} that pushes the keyboard, the sneak query and the jump query
     * (both {@code (EntityPlayer)Z} calls on the same owner), and the player local.
     *
     * <p>
     * Nothing here is a guessed name: if any piece is missing the caller refuses the
     * whole patch rather than emitting bytecode that would not link.
     */
    static HoldCode holdCode(MethodNode method, LdcInsnNode clamp) {
        MethodInsnNode jumpCall = null;
        for (AbstractInsnNode insn : method.instructions.toArray()) {
            if (!isJumpKeyCall(insn)) {
                continue;
            }
            AbstractInsnNode branch = nextReal(insn.getNext());
            if (branch != null && branch.getOpcode() == Opcodes.IFEQ && nextReal(branch.getNext()) == clamp) {
                jumpCall = (MethodInsnNode) insn;
                break;
            }
        }
        if (jumpCall == null) {
            return null;
        }
        // the player local: the ALOAD just before the jump call
        AbstractInsnNode before = previousReal(jumpCall);
        if (before == null || before.getOpcode() != Opcodes.ALOAD) {
            return null;
        }
        int playerLocal = ((VarInsnNode) before).var;
        // the keyboard: the GETSTATIC just before that ALOAD
        AbstractInsnNode field = previousReal(before);
        if (!(field instanceof FieldInsnNode) || field.getOpcode() != Opcodes.GETSTATIC) {
            return null;
        }
        FieldInsnNode keyboard = (FieldInsnNode) field;
        // the sneak query: same owner, same descriptor, a different name, earlier in the method
        MethodInsnNode sneak = null;
        // Found by position, not by name: the last (EntityPlayer)Z keyboard query before the jump call. On the real IC2
        // jar that is isSneakKeyDown.
        for (AbstractInsnNode insn : method.instructions.toArray()) {
            if (insn == jumpCall) {
                break;
            }
            if (insn.getOpcode() != Opcodes.INVOKEVIRTUAL) {
                continue;
            }
            MethodInsnNode call = (MethodInsnNode) insn;
            if (call.owner.equals(jumpCall.owner) && call.desc.equals(jumpCall.desc)
                && !call.name.equals(jumpCall.name)) {
                sneak = call;
            }
        }
        if (sneak == null) {
            return null;
        }
        return new HoldCode(keyboard, sneak, jumpCall, playerLocal);
    }

    /** What the hold branch needs, copied from IC2's own instructions. */
    static final class HoldCode {

        final FieldInsnNode keyboard;
        final MethodInsnNode sneakCall;
        final MethodInsnNode jumpCall;
        final int playerLocal;

        HoldCode(FieldInsnNode keyboard, MethodInsnNode sneakCall, MethodInsnNode jumpCall, int playerLocal) {
            this.keyboard = keyboard;
            this.sneakCall = sneakCall;
            this.jumpCall = jumpCall;
            this.playerLocal = playerLocal;
        }
    }

    /**
     * Where the hold goes and what it writes: the {@code ldc2_w 8.0d} that begins the
     * energy cost (the insert point), the field the {@code oldMotionY} restore store
     * writes, and the player local that store reads.
     */
    static final class HoldAnchor {

        final AbstractInsnNode energyCost;
        final FieldInsnNode motionField;
        final int playerLocal;

        HoldAnchor(AbstractInsnNode energyCost, FieldInsnNode motionField, int playerLocal) {
            this.energyCost = energyCost;
            this.motionField = motionField;
            this.playerLocal = playerLocal;
        }
    }

    /**
     * The end of the hover block: the one {@code PUTFIELD} of the clamp's own field
     * whose next real instruction is {@code ldc2_w 8.0d}, with the clamp branch's join
     * label in between. That store is IC2's {@code oldMotionY} restore, and the
     * {@code ldc2_w} is the energy cost.
     *
     * <p>
     * Returns null unless the anchor is unambiguous: exactly one such store, and
     * exactly one {@code 8.0d} literal in the method. The caller then refuses rather
     * than guessing, because inserting the floor in the wrong place would either run
     * only on one branch or land outside the hover block.
     */
    static HoldAnchor holdAnchor(MethodNode method, LdcInsnNode clamp) {
        FieldInsnNode motion = clampWriteField(clamp);
        if (motion == null) {
            return null;
        }
        int costs = 0;
        for (AbstractInsnNode insn : method.instructions.toArray()) {
            if (insn instanceof LdcInsnNode && ((LdcInsnNode) insn).cst instanceof Double
                && ((Double) ((LdcInsnNode) insn).cst).doubleValue() == ENERGY_COST_CONSTANT) {
                costs++;
            }
        }
        if (costs != 1) {
            return null;
        }
        HoldAnchor found = null;
        int candidates = 0;
        for (AbstractInsnNode insn = clamp.getNext(); insn != null; insn = insn.getNext()) {
            if (!(insn instanceof FieldInsnNode) || insn.getOpcode() != Opcodes.PUTFIELD) {
                continue;
            }
            FieldInsnNode store = (FieldInsnNode) insn;
            if (!sameField(store, motion)) {
                continue;
            }
            AbstractInsnNode next = nextReal(store.getNext());
            if (!(next instanceof LdcInsnNode) || !(((LdcInsnNode) next).cst instanceof Double)
                || ((Double) ((LdcInsnNode) next).cst).doubleValue() != ENERGY_COST_CONSTANT) {
                continue;
            }
            boolean join = false;
            for (AbstractInsnNode node = store.getNext(); node != null && node != next; node = node.getNext()) {
                if (node instanceof LabelNode) {
                    join = true;
                }
            }
            if (!join) {
                continue;
            }
            AbstractInsnNode old = previousReal(store);
            if (old == null || old.getOpcode() != Opcodes.DLOAD) {
                continue;
            }
            AbstractInsnNode player = previousReal(old);
            if (player == null || player.getOpcode() != Opcodes.ALOAD) {
                continue;
            }
            candidates++;
            found = new HoldAnchor(next, store, ((VarInsnNode) player).var);
        }
        return candidates == 1 ? found : null;
    }

    /** The field the hover clamp writes: the first {@code PUTFIELD} of a double after the clamp value. */
    private static FieldInsnNode clampWriteField(LdcInsnNode clamp) {
        for (AbstractInsnNode insn = clamp.getNext(); insn != null; insn = insn.getNext()) {
            if (insn instanceof FieldInsnNode && insn.getOpcode() == Opcodes.PUTFIELD
                && MOTION_DESC.equals(((FieldInsnNode) insn).desc)) {
                return (FieldInsnNode) insn;
            }
        }
        return null;
    }

    /** Same owner, same name, same descriptor — the same field, without guessing its name. */
    private static boolean sameField(FieldInsnNode a, FieldInsnNode b) {
        return a.owner.equals(b.owner) && a.name.equals(b.name) && a.desc.equals(b.desc);
    }

    /**
     * Insert the shift+space floor at the end of the hover block:
     *
     * <pre>
     * if (hover &amp;&amp; isSneakKeyDown(player) &amp;&amp; isJumpKeyDown(player)) {
     *     player.motionY = 0.0d;
     * }
     * </pre>
     *
     * <p>
     * Inserted immediately before the {@code ldc2_w 8.0d} that begins the energy
     * cost, which is after the clamp branch's join label — the same label the
     * method's {@code if (hover)} test jumps to when hover is off. The block is on
     * that fall-through path, so it starts by repeating the hover test itself
     * ({@code ILOAD} of {@link #HOVER_FLAG_LOCAL}, {@code IFEQ} to the block's own
     * end); with hover off it is skipped and never touches {@code motionY}. The
     * branch's own join is a new label carrying one {@code F_SAME} frame: the
     * locals are unchanged and no local is added, so {@code COMPUTE_MAXS} is still
     * enough.
     */
    private static void insertHold(MethodNode method, HoldCode code, HoldAnchor anchor) {
        LabelNode end = new LabelNode();
        InsnList inserted = new InsnList();
        inserted.add(new VarInsnNode(Opcodes.ILOAD, HOVER_FLAG_LOCAL));
        inserted.add(new JumpInsnNode(Opcodes.IFEQ, end));
        inserted.add(new FieldInsnNode(Opcodes.GETSTATIC, code.keyboard.owner, code.keyboard.name, code.keyboard.desc));
        inserted.add(new VarInsnNode(Opcodes.ALOAD, code.playerLocal));
        inserted.add(
            new MethodInsnNode(
                Opcodes.INVOKEVIRTUAL,
                code.sneakCall.owner,
                code.sneakCall.name,
                code.sneakCall.desc,
                false));
        inserted.add(new JumpInsnNode(Opcodes.IFEQ, end));
        inserted.add(new FieldInsnNode(Opcodes.GETSTATIC, code.keyboard.owner, code.keyboard.name, code.keyboard.desc));
        inserted.add(new VarInsnNode(Opcodes.ALOAD, code.playerLocal));
        inserted.add(
            new MethodInsnNode(
                Opcodes.INVOKEVIRTUAL,
                code.jumpCall.owner,
                code.jumpCall.name,
                code.jumpCall.desc,
                false));
        inserted.add(new JumpInsnNode(Opcodes.IFEQ, end));
        inserted.add(new VarInsnNode(Opcodes.ALOAD, anchor.playerLocal));
        inserted.add(new InsnNode(Opcodes.DCONST_0));
        inserted.add(
            new FieldInsnNode(
                Opcodes.PUTFIELD,
                anchor.motionField.owner,
                anchor.motionField.name,
                anchor.motionField.desc));
        inserted.add(end);
        inserted.add(new FrameNode(Opcodes.F_SAME, 0, null, 0, null));
        method.instructions.insertBefore(anchor.energyCost, inserted);
    }

    /**
     * Prepend the hover-gated ground guard:
     *
     * <pre>
     * if (hover &amp;&amp; ChestplateFlightHooks.skipGrounded(player)) return false;
     * </pre>
     *
     * <p>
     * The first {@code IFEQ} on the method's own hover flag (local
     * {@value #HOVER_FLAG_LOCAL}) skips the rest of the guard, so hover-off flight
     * keeps stock IC2 behaviour. Both {@code IFEQ}s branch to one new label placed
     * at the original first instruction. That label is a branch target, so it needs
     * a stack map frame: {@code F_SAME} (same locals as the implicit entry frame,
     * empty stack), which is exactly true there. No local is added and the stack
     * depth at every existing label is unchanged, so the class's own frames are
     * simply moved — {@code COMPUTE_MAXS}, never {@code COMPUTE_FRAMES}.
     */
    private static void insertGuard(MethodNode method) {
        LabelNode proceed = new LabelNode();
        InsnList guard = new InsnList();
        guard.add(new VarInsnNode(Opcodes.ILOAD, HOVER_FLAG_LOCAL));
        guard.add(new JumpInsnNode(Opcodes.IFEQ, proceed));
        guard.add(new VarInsnNode(Opcodes.ALOAD, 1));
        guard.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK_OWNER, GUARD_HOOK, GUARD_HOOK_DESC, false));
        guard.add(new JumpInsnNode(Opcodes.IFEQ, proceed));
        guard.add(new InsnNode(Opcodes.ICONST_0));
        guard.add(new InsnNode(Opcodes.IRETURN));
        guard.add(proceed);
        guard.add(new FrameNode(Opcodes.F_SAME, 0, null, 0, null));
        method.instructions.insert(guard);
    }

    // COMPUTE_MAXS, never COMPUTE_FRAMES: the frames read from IC2's class stay as
    // they are (each edit adds exactly one new frame at its own branch target and
    // changes no stack depth at any existing label) and ASM only moves them.
    private static byte[] write(ClassNode node) {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        node.accept(writer);
        return writer.toByteArray();
    }

    private static ClassNode read(byte[] bytes) {
        ClassNode node = new ClassNode();
        // No EXPAND_FRAMES: the StackMapTable frames must be kept in the form the
        // class carries, so the writer can move them instead of recomputing them.
        new ClassReader(bytes).accept(node, 0);
        return node;
    }

    /** One line per instruction of {@code useJetpack}, for the fail-loud dump. */
    public static String dump(byte[] bytes) {
        try {
            ClassNode node = read(bytes);
            MethodNode method = findTarget(node);
            if (method == null) {
                return "no " + METHOD_NAME + METHOD_DESC + " method";
            }
            StringBuilder text = new StringBuilder();
            for (AbstractInsnNode insn : method.instructions.toArray()) {
                if (insn.getOpcode() < 0) {
                    continue;
                }
                text.append(opcodeText(insn))
                    .append(' ');
            }
            return text.toString();
        } catch (RuntimeException unreadable) {
            return "the class bytes could not be read: " + unreadable;
        }
    }

    private static String opcodeText(AbstractInsnNode insn) {
        if (insn instanceof MethodInsnNode) {
            MethodInsnNode call = (MethodInsnNode) insn;
            return call.owner + "." + call.name + call.desc;
        }
        if (insn instanceof LdcInsnNode) {
            return "#" + ((LdcInsnNode) insn).cst;
        }
        return String.valueOf(insn.getOpcode());
    }
}
