package com.jointspaceforce.patchee.features;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.ArrayList;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * The shared single-method lookup: exact name first, then the one method with the
 * descriptor after a rename, and nothing when the match is missing or ambiguous.
 */
class MethodLookupTest {

    private static final String NAME = "useJetpack";

    private static final String DESC = "(Lnet/minecraft/entity/player/EntityPlayer;Z)Z";

    @Test
    void exactNameWinsOverAnotherMethodWithTheSameDescriptor() {
        ClassNode node = new ClassNode();
        MethodNode exact = add(node, NAME, DESC);
        add(node, "otherUseJetpack", DESC);

        assertSame(exact, MethodLookup.find(node, NAME, DESC));
    }

    @Test
    void uniqueDescriptorMatchIsUsedWhenTheNameIsGone() {
        ClassNode node = new ClassNode();
        MethodNode renamed = add(node, "renamedUseJetpack", DESC);

        assertSame(renamed, MethodLookup.find(node, NAME, DESC));
    }

    @Test
    void ambiguousDescriptorWithNoExpectedNameReturnsNull() {
        ClassNode node = new ClassNode();
        add(node, "firstUseJetpack", DESC);
        add(node, "secondUseJetpack", DESC);

        assertNull(MethodLookup.find(node, NAME, DESC));
    }

    @Test
    void noMatchReturnsNull() {
        ClassNode node = new ClassNode();
        add(node, NAME, "(I)V");
        add(node, "somethingElse", "(Ljava/lang/String;)V");

        assertNull(MethodLookup.find(node, NAME, DESC));
    }

    @Test
    void nullInputsReturnNull() {
        ClassNode node = new ClassNode();
        add(node, NAME, DESC);

        assertNull(MethodLookup.find(null, NAME, DESC));
        assertNull(MethodLookup.find(node, null, DESC));
        assertNull(MethodLookup.find(node, NAME, null));
    }

    private static MethodNode add(ClassNode node, String name, String desc) {
        if (node.methods == null) {
            node.methods = new ArrayList<MethodNode>();
        }
        MethodNode method = new MethodNode(Opcodes.ACC_PUBLIC, name, desc, null, null);
        node.methods.add(method);
        return method;
    }
}
