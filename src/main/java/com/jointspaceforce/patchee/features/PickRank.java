package com.jointspaceforce.patchee.features;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The pure decision logic behind {@code /pickrank}.
 *
 * <p>
 * This class knows nothing about Minecraft or ServerUtilities: the command
 * adapter hands it the caller's earned ranks as {@link RankChoice} values and
 * this class decides what to show, which rank a name means, what to complete
 * and whether a choice is allowed. That keeps every rule — only the player's
 * own earned ranks, the Novice exclusion for a caller who is not an operator,
 * case-insensitive matching, {@code auto}/{@code reset}/{@code clear}, the
 * validation of a stored tag and the tag preview — pinned by plain JUnit tests
 * with no game running.
 */
public final class PickRank {

    /** The primary command name. */
    public static final String COMMAND = "pickrank";

    /** The two aliases FML also registers. */
    public static final List<String> ALIASES = Collections.unmodifiableList(Arrays.asList("title", "ranktag"));

    /** ServerUtilities' own permission node for the chat name format. */
    public static final String NODE = "serverutilities.chat.name_format";

    /**
     * The bottom rung of the playtime ladder: ServerUtilities rank id
     * {@code player}, shown in chat as Novice. A player who is not an operator
     * can never show it, because it would hide the playtime rank they have
     * really earned.
     */
    public static final String NOVICE_ID = "player";

    /** Tab-completed word that returns to the automatic tag. */
    public static final String AUTO = "auto";

    /** Accepted spellings of "go back to automatic". */
    private static final String[] RESET_WORDS = { AUTO, "reset", "clear" };

    private PickRank() {}

    /** One rank the player has earned, as the command needs it. */
    public static final class RankChoice {

        public final String id;
        public final int priority;
        public final String format;

        public RankChoice(String id, int priority, String format) {
            this.id = id;
            this.priority = priority;
            this.format = format;
        }

        @Override
        public String toString() {
            return id + "(" + priority + ")";
        }
    }

    /** What one {@link #select} call decided. */
    public static final class Result {

        /** Whether the request was allowed. */
        public final boolean ok;

        /** The format to save, or {@code null} when nothing should change. */
        public final String newFormat;

        /** Lines to send back, in order. */
        public final List<String> messages;

        private Result(boolean ok, String newFormat, List<String> messages) {
            this.ok = ok;
            this.newFormat = newFormat;
            this.messages = Collections.unmodifiableList(new ArrayList<String>(messages));
        }

        public static Result changed(String newFormat, String message) {
            return new Result(true, newFormat, Collections.singletonList(message));
        }

        public static Result refused(String message) {
            return new Result(false, null, Collections.singletonList(message));
        }
    }

    /**
     * The ranks a player may pick: only entries that carry a chat tag, newest
     * (highest priority) first, then by id so the order is stable. A rank with
     * no {@code serverutilities.chat.name_format} is not a choice — picking it
     * would look like "auto" and confuse the player.
     */
    public static List<RankChoice> earned(List<RankChoice> raw) {
        List<RankChoice> kept = new ArrayList<RankChoice>();
        Map<String, Boolean> seen = new LinkedHashMap<String, Boolean>();
        if (raw != null) {
            for (RankChoice choice : raw) {
                if (choice == null || choice.id == null
                    || choice.id.trim()
                        .isEmpty()
                    || choice.format == null
                    || choice.format.trim()
                        .isEmpty()) {
                    continue;
                }
                String key = choice.id.toLowerCase(Locale.ROOT);
                if (seen.containsKey(key)) {
                    continue;
                }
                seen.put(key, Boolean.TRUE);
                kept.add(choice);
            }
        }
        Collections.sort(kept, (a, b) -> {
            int byPriority = Integer.compare(b.priority, a.priority);
            if (byPriority != 0) {
                return byPriority;
            }
            return a.id.compareToIgnoreCase(b.id);
        });
        return kept;
    }

    /**
     * The ranks a caller may pick. A player who is not an operator is never
     * offered Novice — the bottom rung is the one tag that would hide the
     * playtime rank the ladder has already given them. An operator keeps the
     * whole earned list, Novice included.
     */
    public static List<RankChoice> pickable(List<RankChoice> raw, boolean operator) {
        List<RankChoice> choices = earned(raw);
        if (operator) {
            return choices;
        }
        List<RankChoice> kept = new ArrayList<RankChoice>(choices.size());
        for (RankChoice choice : choices) {
            if (!isNovice(choice.id)) {
                kept.add(choice);
            }
        }
        return kept;
    }

    /** True when {@code id} is the Novice rung of the playtime ladder ({@link #NOVICE_ID}). */
    public static boolean isNovice(String id) {
        return id != null && NOVICE_ID.equalsIgnoreCase(id.trim());
    }

    /**
     * The stored format to honour. A saved Novice tag held by a player who is
     * not an operator is treated as no choice at all, so chat falls back to the
     * automatic highest-priority tag — their real rank. An operator keeps
     * whatever they picked.
     */
    public static String effectiveFormat(boolean operator, String currentFormat, String noviceFormat) {
        String stored = currentFormat == null ? "" : currentFormat;
        if (operator || stored.isEmpty()) {
            return stored;
        }
        if (noviceFormat != null && !noviceFormat.trim()
            .isEmpty() && noviceFormat.equals(stored)) {
            return "";
        }
        return stored;
    }

    /**
     * True when a stored pick must be dropped: a player who is not an operator
     * still holding the Novice tag, typically from before this rule existed.
     */
    public static boolean dropStoredNovicePick(boolean operator, String currentFormat, String noviceFormat) {
        String stored = currentFormat == null ? "" : currentFormat;
        return !stored.isEmpty() && !stored.equals(effectiveFormat(operator, stored, noviceFormat));
    }

    /** The earned rank whose id matches {@code input}, case-insensitively; else {@code null}. */
    public static RankChoice match(List<RankChoice> choices, String input) {
        if (choices == null || input == null) {
            return null;
        }
        String wanted = input.trim();
        if (wanted.isEmpty()) {
            return null;
        }
        for (RankChoice choice : choices) {
            if (choice.id.equalsIgnoreCase(wanted)) {
                return choice;
            }
        }
        return null;
    }

    /** True for {@code auto}, {@code reset} and {@code clear}. */
    public static boolean isReset(String input) {
        if (input == null) {
            return false;
        }
        String word = input.trim();
        for (String reset : RESET_WORDS) {
            if (reset.equalsIgnoreCase(word)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Decides one {@code /pickrank <word>} request. A rank the player has not
     * earned is refused with {@code ok=false}, so an ordinary player can never
     * select the admin or staff tag. Novice is refused by name as well as being
     * left out of the list, so a player who guesses it learns why instead of
     * looking at a stale entry.
     */
    public static Result select(String playerName, List<RankChoice> choices, String input, String currentFormat,
        boolean operator) {
        if (input == null || input.trim()
            .isEmpty()) {
            return Result.refused("Say which rank to show. Use /pickrank to list them.");
        }
        String wanted = input.trim();
        if (isReset(wanted)) {
            return Result
                .changed("", "Rank tag reset — chat shows your highest-priority rank's tag automatically again.");
        }
        if (!operator && isNovice(wanted)) {
            return Result
                .refused("Novice cannot be picked — chat shows your own playtime rank. Operators may pick any rank.");
        }
        RankChoice choice = match(choices, wanted);
        if (choice == null) {
            return Result.refused(
                "You have not earned a rank called \"" + wanted + "\". Use /pickrank to see the ranks you can show.");
        }
        String shown = preview(choice.format, playerName);
        if (choice.format.equals(currentFormat)) {
            return Result.changed(choice.format, "You are already showing " + shown + " (" + choice.id + ").");
        }
        return Result.changed(choice.format, "Rank tag set to " + shown + " (" + choice.id + ").");
    }

    /**
     * The chat lines for {@code /pickrank} and {@code /pickrank list}. The
     * highest-priority rank is marked when the player is on automatic; when a
     * custom tag is set, the rank with the same format is marked as picked. A
     * caller who is not an operator also reads why Novice is missing from the
     * list.
     */
    public static List<String> listLines(String playerName, List<RankChoice> choices, String currentFormat,
        boolean operator) {
        List<String> lines = new ArrayList<String>();
        boolean custom = currentFormat != null && !currentFormat.trim()
            .isEmpty();
        if (choices == null || choices.isEmpty()) {
            if (operator) {
                lines.add("§7You have no earned ranks with a chat tag.");
                lines.add("§7Ask an admin to give you a rank that sets §f" + NODE + "§7.");
            } else {
                lines.add(
                    "§7No rank tag you may pick — Novice is not a choice, and no higher rank with a tag is yours.");
                lines.add("§7An admin can give you a higher rank that sets §f" + NODE + "§7.");
            }
            return lines;
        }
        lines.add("§6Your earned rank tags (highest priority first):");
        boolean marked = false;
        for (int i = 0; i < choices.size(); i++) {
            RankChoice choice = choices.get(i);
            String marker = "";
            if (custom) {
                if (!marked && choice.format.equals(currentFormat)) {
                    marker = " §a<- picked";
                    marked = true;
                }
            } else if (i == 0) {
                marker = " §a<- automatic";
            }
            lines.add(
                " §r" + preview(choice.format, playerName)
                    + " §7("
                    + choice.id
                    + ", priority "
                    + choice.priority
                    + ")"
                    + marker);
        }
        if (custom) {
            lines.add("§7Current: §fcustom §7— " + preview(currentFormat, playerName));
        } else {
            lines.add("§7Current: §fautomatic §7— your highest-priority rank's tag.");
        }
        if (!operator) {
            lines.add("§7Novice is not a choice — chat shows your own playtime rank.");
        }
        lines.add("§7Pick one with §f/pickrank <rank>§7, or go back to automatic with §f/pickrank auto§7.");
        return lines;
    }

    /**
     * The tab-completion list for the first argument: {@code list},
     * {@code auto}, and only the caller's own earned rank ids.
     */
    public static List<String> completions(List<RankChoice> choices, String[] args) {
        List<String> out = new ArrayList<String>();
        if (args == null || args.length != 1) {
            return out;
        }
        String prefix = args[0] == null ? "" : args[0].trim();
        addIfStartsWith(out, "list", prefix);
        addIfStartsWith(out, AUTO, prefix);
        if (choices != null) {
            for (RankChoice choice : choices) {
                addIfStartsWith(out, choice.id, prefix);
            }
        }
        return out;
    }

    /** Renders a ServerUtilities chat format for display: {@code {name}} and {@code &} colour codes. */
    public static String preview(String format, String playerName) {
        if (format == null || format.isEmpty()) {
            return "";
        }
        String name = playerName == null ? "" : playerName;
        return format.replace("{name}", name)
            .replace('&', '§');
    }

    private static void addIfStartsWith(List<String> out, String candidate, String prefix) {
        if (candidate != null && candidate.toLowerCase(Locale.ROOT)
            .startsWith(prefix.toLowerCase(Locale.ROOT)) && !out.contains(candidate)) {
            out.add(candidate);
        }
    }
}
