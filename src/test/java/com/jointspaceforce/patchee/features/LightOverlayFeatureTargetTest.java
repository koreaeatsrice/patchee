package com.jointspaceforce.patchee.features;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;

/**
 * The F7 armed-step class probe, with no game and no NEI jar.
 *
 * <p>
 * {@link LightOverlayFeature#targetClassPresent(ClassLoader)} must say yes only when
 * the loader can really resolve NEI's target class. These tests pin the three
 * answers that matter: a loader that refuses every name says no, a loader that
 * defines the target class says yes, and the plain test class loader — which has
 * no NEI on it — says no.
 */
class LightOverlayFeatureTargetTest {

    @Test
    void aLoaderThatRefusesEveryNameMeansTheClassIsAbsent() {
        assertFalse(LightOverlayFeature.targetClassPresent(new RefusingLoader()));
    }

    @Test
    void aLoaderThatDefinesTheTargetClassMeansTheClassIsPresent() {
        ClassLoader loader = new TargetOnlyLoader(LightOverlayPatch.TARGET_CLASS);
        assertTrue(LightOverlayFeature.targetClassPresent(loader));
    }

    @Test
    void thePlainTestClassLoaderHasNoNeiAndMeansTheClassIsAbsent() {
        assertFalse(LightOverlayFeature.targetClassPresent(LightOverlayFeatureTargetTest.class.getClassLoader()));
    }

    /** A loader that refuses every name, like a loader that simply has no NEI. */
    private static final class RefusingLoader extends ClassLoader {

        RefusingLoader() {
            super(null);
        }

        @Override
        public Class<?> loadClass(String name) throws ClassNotFoundException {
            throw new ClassNotFoundException(name);
        }
    }

    /**
     * A loader whose only class is an empty class carrying NEI's target name, so
     * the lookup succeeds for exactly that name and nothing else.
     */
    private static final class TargetOnlyLoader extends ClassLoader {

        private final String name;
        private final byte[] bytes;

        TargetOnlyLoader(String name) {
            super(LightOverlayFeatureTargetTest.class.getClassLoader());
            this.name = name;
            this.bytes = emptyClass(name);
        }

        @Override
        protected Class<?> findClass(String name) throws ClassNotFoundException {
            if (!this.name.equals(name)) {
                throw new ClassNotFoundException(name);
            }
            return defineClass(name, bytes, 0, bytes.length);
        }
    }

    /** A minimal valid class file with {@code internalName} and no members. */
    private static byte[] emptyClass(String name) {
        ClassWriter cw = new ClassWriter(0);
        cw.visit(
            Opcodes.V1_8,
            Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER,
            name.replace('.', '/'),
            null,
            "java/lang/Object",
            null);
        cw.visitEnd();
        return cw.toByteArray();
    }
}
