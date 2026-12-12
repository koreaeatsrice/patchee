package com.jointspaceforce.patchee.features;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * The rules of {@code /resetendfight}, with no Minecraft imports so they can be
 * unit-tested without a game.
 *
 * <p>
 * The command is a server-operator tool: it puts Hardcore Ender Expansion's
 * dragon fight back the way a fresh End starts, in place. It never deletes a
 * chunk, a region file or the dimension. The work itself lives behind
 * {@link EndFightResetBackend}, which is injected into {@link #execute} so the
 * hard gate (a non-operator must cause zero backend calls) is provable with a
 * fake.
 */
public final class EndFightReset {

    public static final String COMMAND = "resetendfight";
    public static final String TARGET_CLASS = "chylex.hee.entity.boss.EntityBossDragon";

    /** Every refusal carries the one plain sentence the sender is shown. */
    public enum Decision {

        ALLOWED(""),
        NOT_OP("Only server operators may use /resetendfight. Nothing was changed."),
        NO_HEE("Hardcore Ender Expansion is not installed, so there is no fight to reset. Nothing was changed."),
        DRAGON_ALIVE("The Ender Dragon is still alive. Nothing was changed.");

        public final String message;

        Decision(String message) {
            this.message = message;
        }
    }

    /** What a successful reset actually did, in the numbers the log and chat quote. */
    public static final class Report {

        public final int crystals;
        public final int portalBlocks;
        public final boolean dragonSpawned;

        public Report(int crystals, int portalBlocks, boolean dragonSpawned) {
            this.crystals = crystals;
            this.portalBlocks = portalBlocks;
            this.dragonSpawned = dragonSpawned;
        }

        public String summary() {
            return "Ender fight reset: " + crystals
                + " crystal(s) rebuilt, "
                + portalBlocks
                + " portal block(s) cleared, fresh dragon spawned at 0 128 0. "
                + "No chunk, region file or dimension was wiped.";
        }
    }

    /** The outcome of one command use: allowed or refused, the chat lines, the report. */
    public static final class Result {

        public final boolean allowed;
        public final List<String> messages;
        /** {@code null} when the command was refused. */
        public final Report report;

        private Result(boolean allowed, List<String> messages, Report report) {
            this.allowed = allowed;
            this.messages = Collections.unmodifiableList(new ArrayList<String>(messages));
            this.report = report;
        }
    }

    private EndFightReset() {}

    /** Hard gate: a player must be a server op; console and command blocks are allowed. */
    public static boolean mayUse(boolean player, boolean op) {
        return !player || op;
    }

    /**
     * Order is deliberate: a non-op learns nothing about the world state; HEE
     * absence is checked before touching the world; a live dragon is refused.
     */
    public static Decision decide(boolean op, boolean heePresent, boolean dragonAlive) {
        if (!op) {
            return Decision.NOT_OP;
        }
        if (!heePresent) {
            return Decision.NO_HEE;
        }
        if (dragonAlive) {
            return Decision.DRAGON_ALIVE;
        }
        return Decision.ALLOWED;
    }

    /** The whole command decision + action, with the backend injected for tests. */
    public static Result execute(boolean op, EndFightResetBackend backend) throws Exception {
        if (!op) {
            // Do not even ask the backend: a non-op must not learn the world state.
            return refused(Decision.NOT_OP);
        }
        boolean hee = backend.heePresent();
        Decision decision = decide(op, hee, hee && backend.dragonAlive());
        if (decision != Decision.ALLOWED) {
            return refused(decision);
        }
        Report report = backend.reset();
        List<String> messages = new ArrayList<String>();
        messages.add(report.summary());
        return new Result(true, messages, report);
    }

    private static Result refused(Decision decision) {
        List<String> messages = new ArrayList<String>();
        messages.add(decision.message);
        return new Result(false, messages, null);
    }

    // ---- createEnderPortal geometry, pinned by unit tests ------------------
    // From HEE EntityBossDragon.createEnderPortal(int x, int z): portalSize 4,
    // bottomY 64, the whole disc spans distSq <= (4 - 0.5)^2 = 12.25, the y63
    // plug spans distSq <= (4 - 1 - 0.5)^2 = 6.25, and at y64 the bedrock ring
    // is the disc outside the plug while the end portal fills the plug.
    // Integer form floors both radii: 12 and 6.

    public static boolean insidePortalDisc(int dx, int dz) {
        return dx * dx + dz * dz <= 12;
    }

    public static boolean insidePortalPlug(int dx, int dz) {
        return dx * dx + dz * dz <= 6;
    }

    /**
     * The saved egg Y is the portal bottom + 4. 68 is the normal portal; 100 is
     * HEE's default when no portal exists.
     */
    public static boolean plausiblePortalEggY(int eggY) {
        return eggY >= 60 && eggY <= 80;
    }

    /** Rebuilt crystals: BARS when the spike's iron-bar rim survived, otherwise BLAST. */
    public static byte crystalType(boolean barsPresent) {
        return barsPresent ? (byte) 1 : (byte) 2;
    }

    /**
     * A bedrock cap with open air above and something solid (HEE's obsidian
     * spike) below is a crystal anchor. Air or end stone below is some other
     * bedrock, not a spike.
     */
    public static boolean isAnchorCandidate(boolean bedrock, boolean airAbove, boolean endStoneBelow) {
        return bedrock && airAbove && !endStoneBelow;
    }
}
