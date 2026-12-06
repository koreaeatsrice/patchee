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
 * {@code PlayerRank.getActualParents()}, {@code Rank.getPermission(String)},
 * {@code Rank.getLocalPermission(String)}, {@code Rank.setPermission(String,
 * Object)}, {@code Rank.clearCache()} and {@code Ranks.clearCache()} /
 * {@code Ranks.save()}.
 */
public final class ServerUtilitiesRankBackend implements PickRankBackend {

    private static final String RANKS_CLASS = "serverutils.ranks.Ranks";
    private static final String RANK_CLASS = "serverutils.ranks.Rank";
    /** Rank.getPermission(String) returns the inherited value; used for the tag preview. */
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
            return Boolean.TRUE.equals(a.isActive.invoke(null));
        } catch (Exception | LinkageError broken) {
            warnOnce(broken);
            return false;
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
                String format = (String) a.getPermission.invoke(parent, FORMAT_NODE);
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

    @Override
    public void apply(String playerName, String format) throws Exception {
        Api a = api();
        Object ranks = ranks(a);
        Object playerRank = playerRank(playerName, a);
        a.setPermission.invoke(playerRank, FORMAT_NODE, format == null ? "" : format);
        a.rankClearCache.invoke(playerRank);
        a.ranksClearCache.invoke(ranks);
        a.save.invoke(ranks);
    }

    @Override
    public void reset(String playerName) throws Exception {
        apply(playerName, "");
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
        EntityPlayer player = findPlayer(playerName);
        if (player == null) {
            throw new IllegalStateException("player is not online: " + playerName);
        }
        return a.getPlayerRank.invoke(ranks, player);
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
        private final Method getPermission;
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
            this.getPermission = rank.getMethod("getPermission", String.class);
            this.getLocalPermission = rank.getMethod("getLocalPermission", String.class);
            this.setPermission = rank.getMethod("setPermission", String.class, Object.class);
            this.rankClearCache = rank.getMethod("clearCache");
        }
    }
}
