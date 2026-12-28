package com.jointspaceforce.patchee.features;

import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * Finds the one method a single-target patch edits.
 *
 * <p>
 * The expected name and descriptor are tried first. When upstream renames the
 * method, the only method with that descriptor is accepted instead; zero or more
 * than one method with that descriptor returns null, and the patch's own shape
 * checks remain the gate before any byte is changed.
 */
final class MethodLookup {

    private MethodLookup() {}

    /**
     * The method named {@code expectedName} with {@code descriptor}, else the one
     * method with that descriptor when the name is gone, else null.
     */
    static MethodNode find(ClassNode node, String expectedName, String descriptor) {
        if (node == null || expectedName == null || descriptor == null) {
            return null;
        }
        MethodNode exact = null;
        int exactCount = 0;
        MethodNode byDescriptor = null;
        int descriptorCount = 0;
        for (MethodNode method : node.methods) {
            if (method == null || !descriptor.equals(method.desc)) {
                continue;
            }
            descriptorCount++;
            byDescriptor = method;
            if (expectedName.equals(method.name)) {
                exact = method;
                exactCount++;
            }
        }
        if (exactCount == 1) {
            return exact;
        }
        if (exactCount > 1) {
            return null;
        }
        return descriptorCount == 1 ? byDescriptor : null;
    }
}
