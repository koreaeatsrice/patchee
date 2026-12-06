package com.jointspaceforce.patchee.features;

import java.util.List;

/**
 * The narrow seam between {@code /pickrank} and ServerUtilities.
 *
 * <p>
 * The command and its rules never touch ServerUtilities types: this interface
 * speaks in player names and {@link PickRank.RankChoice} values. The live
 * implementation reaches ServerUtilities by reflection, so Patchee keeps no
 * compile or runtime dependency on it, and the unit tests use a plain fake.
 */
public interface PickRankBackend {

    /** Whether ServerUtilities' ranks API is loaded and active right now. */
    boolean available();

    /** Every rank the named player has earned, as raw choices (filtering is {@link PickRank#earned}). */
    List<PickRank.RankChoice> earnedRanks(String playerName) throws Exception;

    /** The player's own local chat format, or {@code ""} when they are on automatic. */
    String currentFormat(String playerName) throws Exception;

    /** Saves {@code format} as the player's own local chat format. */
    void apply(String playerName, String format) throws Exception;

    /** Removes the player's local chat format, returning them to automatic. */
    void reset(String playerName) throws Exception;
}
