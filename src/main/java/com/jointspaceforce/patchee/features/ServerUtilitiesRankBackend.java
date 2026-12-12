package com.jointspaceforce.patchee.features;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.server.MinecraftServer;

import com.jointspaceforce.patchee.Patchee;
import com.jointspaceforce.patchee.core.reflect.Reflective;
import com.mojang.authlib.GameProfile;

/**
 * The live ServerUtilities ranks adapter, reached by reflection.
 *
 * <p>
 * Patchee keeps no dependency on ServerUtilities: every class and member is
 * resolved lazily, and a missing or half-loaded mod is answered with
 * {@link #available()} {@code = false} rather than a crash. The verified
 * ServerUtilities 2.5.4 shape is {@code Ranks.INSTANCE},
 * {@code Ranks.isActive()}, {@code Ranks.getPlayerRank(EntityPlayer)},
 * {@code Rank.getId()}, {@code Rank.getPriority()},
 * {@code PlayerRank.getActualParents()}, {@code Rank.getLocalPermission(String)},
 * {@code Rank.setPermission(String, Object)}, {@code Rank.clearCache()},
 * {@code Ranks.clearCache()} / {@code Ranks.save()}, {@code Ranks.universe},
 * {@code Universe.getPlayer(GameProfile)} and {@code Universe.clearCache()}.
 *
 * <p>
 * {@link #earnedRanks(String)} reads the LOCAL permission, so a rank that only
 * inherits its parent's tag is not offered as a choice of its own. The feature
 * is also refused while {@code ServerUtilitiesConfig.ranks.override_chat} is
 * off, because ServerUtilities would then ignore the saved format.
 */
public final class ServerUtilitiesRankBackend implements PickRankBackend {

    private static final String RANKS_CLASS = "serverutils.ranks.Ranks";
    private static final String RANK_CLASS = "serverutils.ranks.Rank";
    private static final String CONFIG_CLASS = "serverutils.ServerUtilitiesConfig";
    /** Rank.getLocalPermission(String) is the rank's own value; used for the tag preview. */
    private static final String FORMAT_NODE = PickRank.NODE;

    private final Reflective reflect;

    private Api api;

    private boolean warned;

    public ServerUtilitiesRankBackend(Reflective reflect) {
        this.reflect = reflect;
    }

    @Override
    public boolean available() {
        Api a;
        try {
            a = api();
        } catch (Exception | LinkageError broken) {
            warnOnce(broken);
            return false;
        }
        try {
            Object ranks = a.instance.get(null);
            if (ranks == null) {
                return false;
            }
            boolean active = Boolean.TRUE.equals(a.isActive.invoke(null));
            return isUsable(active, chatOverrideEnabled());
        } catch (Exception | LinkageError broken) {
            warnOnce(broken);
            return false;
        }
    }

    /** True only when ServerUtilities ranks are on AND ServerUtilities will honour the saved format. */
    static boolean isUsable(boolean ranksActive, boolean chatOverrideEnabled) {
        return ranksActive && chatOverrideEnabled;
    }

    /**
     * Whether {@code ServerUtilitiesConfig.ranks.override_chat} is on. A missing
     * or broken config is treated as on, so an older ServerUtilities still gets
     * the feature instead of silently losing it.
     */
    private boolean chatOverrideEnabled() {
        Class<?> config = reflect.find(CONFIG_CLASS);
        if (config == null) {
            return true;
        }
        try {
            return overrideChatEnabled(
                config.getField("ranks")
                    .get(null));
        } catch (ReflectiveOperationException | LinkageError | RuntimeException broken) {
            return true;
        }
    }

    /** Reads {@code override_chat} from the ranks config; fail-open on any missing shape. */
    static boolean overrideChatEnabled(Object ranksConfig) {
        if (ranksConfig == null) {
            return true;
        }
        try {
            return ranksConfig.getClass()
                .getField("override_chat")
                .getBoolean(ranksConfig);
        } catch (ReflectiveOperationException | LinkageError | RuntimeException broken) {
            return true;
        }
    }

    /** Logs a renamed/missing ServerUtilities member once, instead of pretending ranks are inactive. */
    private void warnOnce(Throwable broken) {
        if (!warned) {
            warned = true;
            Patchee.LOG.warn(
                "[PickRank] ServerUtilities ranks API is not the shape this build knows — /pickrank will refuse until it is fixed: {}",
                broken.toString());
        }
    }

    @Override
    public List<PickRank.RankChoice> earnedRanks(String playerName) throws Exception {
        Api a = api();
        Object playerRank = playerRank(playerName, a);
        Set<?> parents = (Set<?>) a.actualParents.invoke(playerRank);
        List<PickRank.RankChoice> raw = new ArrayList<PickRank.RankChoice>();
        if (parents != null) {
            for (Object parent : parents) {
                String id = (String) a.getId.invoke(parent);
                int priority = (Integer) a.getPriority.invoke(parent);
                String format = (String) a.getLocalPermission.invoke(parent, FORMAT_NODE);
                raw.add(new PickRank.RankChoice(id, priority, format));
            }
        }
        return raw;
    }

    @Override
    public String currentFormat(String playerName) throws Exception {
        Api a = api();
        Object playerRank = playerRank(playerName, a);
        String local = (String) a.getLocalPermission.invoke(playerRank, FORMAT_NODE);
        return local == null ? "" : local;
    }

    /**
     * The Novice rung's own chat format for this player, read from the same
     * parents list the command offers, so the tag a stored pick is compared with
     * is the exact tag picking that rank would have saved. A player without that
     * rung answers {@code ""} and nothing is dropped. The rung is matched by id,
     * so a rank that happens to share its tag text is not mistaken for it.
     */
    @Override
    public String noviceFormat(String playerName) throws Exception {
        Api a = api();
        Set<?> parents = (Set<?>) a.actualParents.invoke(playerRank(playerName, a));
        if (parents == null) {
            return "";
        }
        for (Object parent : parents) {
            if (PickRank.isNovice((String) a.getId.invoke(parent))) {
                String format = (String) a.getLocalPermission.invoke(parent, FORMAT_NODE);
                return format == null ? "" : format;
            }
        }
        return "";
    }

    @Override
    public void apply(String playerName, String format) throws Exception {
        Api a = api();
        Object ranks = ranks(a);
        EntityPlayer player = onlinePlayer(playerName);
        Object playerRank = a.getPlayerRank.invoke(ranks, player);
        a.setPermission.invoke(playerRank, FORMAT_NODE, format == null ? "" : format);
        a.rankClearCache.invoke(playerRank);
        a.ranksClearCache.invoke(ranks);
        a.save.invoke(ranks);
        clearChatNameCache(ranks, player.getGameProfile());
    }

    @Override
    public void reset(String playerName) throws Exception {
        apply(playerName, "");
    }

    /**
     * Drops ServerUtilities' cached chat name for one player, so the new format
     * shows on the next chat line instead of after a rejoin. Older/newer shapes
     * that lack the fields are answered with {@code false}, never a crash.
     *
     * @return true when a cache was cleared
     */
    static boolean clearChatNameCache(Object ranks, GameProfile profile) {
        if (ranks == null) {
            return false;
        }
        try {
            Object universe = ranks.getClass()
                .getField("universe")
                .get(ranks);
            if (universe == null) {
                return false;
            }
            Object forgePlayer = universe.getClass()
                .getMethod("getPlayer", GameProfile.class)
                .invoke(universe, profile);
            if (forgePlayer != null) {
                forgePlayer.getClass()
                    .getMethod("clearCache")
                    .invoke(forgePlayer);
            } else {
                universe.getClass()
                    .getMethod("clearCache")
                    .invoke(universe);
            }
            return true;
        } catch (ReflectiveOperationException | LinkageError | RuntimeException broken) {
            return false;
        }
    }

    private Api api() throws Exception {
        if (api == null) {
            Class<?> ranks = reflect.find(RANKS_CLASS);
            if (ranks == null) {
                throw new ClassNotFoundException(RANKS_CLASS);
            }
            Class<?> rank = reflect.find(RANK_CLASS);
            if (rank == null) {
                throw new ClassNotFoundException(RANK_CLASS);
            }
            api = new Api(ranks, rank);
        }
        return api;
    }

    private static Object ranks(Api a) throws Exception {
        Object ranks = a.instance.get(null);
        if (ranks == null) {
            throw new IllegalStateException("ServerUtilities ranks are not active");
        }
        return ranks;
    }

    private Object playerRank(String playerName, Api a) throws Exception {
        Object ranks = ranks(a);
        return a.getPlayerRank.invoke(ranks, onlinePlayer(playerName));
    }

    /** The online player with this command name, or a hard failure — ServerUtilities keys its data by the entity. */
    private static EntityPlayer onlinePlayer(String playerName) {
        EntityPlayer player = findPlayer(playerName);
        if (player == null) {
            throw new IllegalStateException("player is not online: " + playerName);
        }
        return player;
    }

    /** The online player with this command name; ServerUtilities keys its data by the entity. */
    private static EntityPlayer findPlayer(String playerName) {
        MinecraftServer server = MinecraftServer.getServer();
        if (server == null || playerName == null) {
            return null;
        }
        for (Object candidate : server.getConfigurationManager().playerEntityList) {
            if (candidate instanceof EntityPlayer) {
                EntityPlayer player = (EntityPlayer) candidate;
                if (playerName.equalsIgnoreCase(player.getCommandSenderName())) {
                    return player;
                }
            }
        }
        return null;
    }

    /** The resolved reflection handles, built once per backend. */
    private static final class Api {

        private final Field instance;
        private final Method isActive;
        private final Method getPlayerRank;
        private final Method ranksClearCache;
        private final Method save;
        private final Method getId;
        private final Method getPriority;
        private final Method actualParents;
        private final Method getLocalPermission;
        private final Method setPermission;
        private final Method rankClearCache;

        private Api(Class<?> ranks, Class<?> rank) throws Exception {
            this.instance = ranks.getField("INSTANCE");
            this.isActive = ranks.getMethod("isActive");
            this.getPlayerRank = ranks.getMethod("getPlayerRank", EntityPlayer.class);
            this.ranksClearCache = ranks.getMethod("clearCache");
            this.save = ranks.getMethod("save");
            this.getId = rank.getMethod("getId");
            this.getPriority = rank.getMethod("getPriority");
            this.actualParents = rank.getMethod("getActualParents");
            this.getLocalPermission = rank.getMethod("getLocalPermission", String.class);
            this.setPermission = rank.getMethod("setPermission", String.class, Object.class);
            this.rankClearCache = rank.getMethod("clearCache");
        }
    }
}
