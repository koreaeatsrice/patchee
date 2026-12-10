package com.jointspaceforce.patchee.features;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;

import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * Pins every ServerUtilities member the reflection backend uses, by reading the
 * dev jar's class bytes with ASM. It does not load the classes, so the test runs
 * even when ServerUtilities' own dependencies are absent from the test runtime.
 * The live self-test check covers the deployed jar's actual shape.
 */
class ServerUtilitiesRankShapeTest {

    private static final String RANKS = "serverutils/ranks/Ranks.class";
    private static final String RANK = "serverutils/ranks/Rank.class";
    private static final String FINAL_ID = "serverutils/lib/util/FinalIDObject.class";

    @Test
    void everyReflectedMemberExistsInTheDevServerUtilitiesJar() throws IOException {
        ClassNode ranks = read(RANKS);
        ClassNode rank = read(RANK);
        ClassNode finalId = read(FINAL_ID);
        Assumptions
            .assumeTrue(ranks != null && rank != null && finalId != null, "ServerUtilities is not on the test runtime");

        assertTrue(hasField(ranks, "INSTANCE", "Lserverutils/ranks/Ranks;"), "Ranks.INSTANCE");
        assertTrue(hasMethod(ranks, "isActive", "()Z"), "Ranks.isActive");
        assertTrue(
            hasMethod(
                ranks,
                "getPlayerRank",
                "(Lnet/minecraft/entity/player/EntityPlayer;)Lserverutils/ranks/PlayerRank;"),
            "Ranks.getPlayerRank(EntityPlayer)");
        assertTrue(hasMethod(ranks, "clearCache", "()V"), "Ranks.clearCache");
        assertTrue(hasMethod(ranks, "save", "()V"), "Ranks.save");

        assertTrue(hasMethod(finalId, "getId", "()Ljava/lang/String;"), "FinalIDObject.getId");
        assertTrue(hasMethod(rank, "getPriority", "()I"), "Rank.getPriority");
        assertTrue(hasMethod(rank, "getActualParents", "()Ljava/util/Set;"), "Rank.getActualParents");
        assertTrue(
            hasMethod(rank, "getLocalPermission", "(Ljava/lang/String;)Ljava/lang/String;"),
            "Rank.getLocalPermission(String)");
        assertTrue(
            hasMethod(rank, "setPermission", "(Ljava/lang/String;Ljava/lang/Object;)Lserverutils/ranks/Rank$Entry;"),
            "Rank.setPermission(String,Object)");
        assertTrue(hasMethod(rank, "clearCache", "()V"), "Rank.clearCache");
    }

    /**
     * The members the chat-name cache clear and the {@code override_chat} gate
     * use: the ranks universe, its per-player lookup, both cache clears and the
     * config flag.
     */
    @Test
    void theChatCacheAndOverrideChatMembersExistInTheDevServerUtilitiesJar() throws IOException {
        ClassNode ranks = read(RANKS);
        ClassNode universe = read("serverutils/lib/data/Universe.class");
        ClassNode forgePlayer = read("serverutils/lib/data/ForgePlayer.class");
        ClassNode config = read("serverutils/ServerUtilitiesConfig.class");
        ClassNode ranksConfig = read("serverutils/ServerUtilitiesConfig$RanksConfig.class");
        Assumptions.assumeTrue(
            ranks != null && universe != null && forgePlayer != null && config != null && ranksConfig != null,
            "ServerUtilities is not on the test runtime");

        assertTrue(hasField(ranks, "universe", "Lserverutils/lib/data/Universe;"), "Ranks.universe");
        assertTrue(
            hasMethod(universe, "getPlayer", "(Lcom/mojang/authlib/GameProfile;)Lserverutils/lib/data/ForgePlayer;"),
            "Universe.getPlayer(GameProfile)");
        assertTrue(hasMethod(universe, "clearCache", "()V"), "Universe.clearCache");
        assertTrue(hasMethod(forgePlayer, "clearCache", "()V"), "ForgePlayer.clearCache");
        assertTrue(
            hasField(config, "ranks", "Lserverutils/ServerUtilitiesConfig$RanksConfig;"),
            "ServerUtilitiesConfig.ranks");
        assertTrue(hasField(ranksConfig, "override_chat", "Z"), "RanksConfig.override_chat");
    }

    private static ClassNode read(String resource) throws IOException {
        InputStream in = ServerUtilitiesRankShapeTest.class.getClassLoader()
            .getResourceAsStream(resource);
        if (in == null) {
            return null;
        }
        try {
            ClassNode node = new ClassNode();
            new ClassReader(in).accept(node, 0);
            return node;
        } finally {
            in.close();
        }
    }

    private static boolean hasMethod(ClassNode node, String name, String descriptor) {
        for (MethodNode method : node.methods) {
            if (method.name.equals(name) && method.desc.equals(descriptor)) {
                return true;
            }
        }
        return false;
    }

    private static boolean hasField(ClassNode node, String name, String descriptor) {
        for (FieldNode field : node.fields) {
            if (field.name.equals(name) && field.desc.equals(descriptor)) {
                return true;
            }
        }
        return false;
    }
}
