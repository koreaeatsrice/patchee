package com.jointspaceforce.patchee.asm;

import static org.junit.jupiter.api.Assertions.assertFalse;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.HashSet;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.jointspaceforce.patchee.features.BogoSorterTeamWalletPatch;
import com.jointspaceforce.patchee.features.BogoSorterTeamWalletSettings;
import com.jointspaceforce.patchee.features.PollutionPreload;

/**
 * The coremod phase must not name FML's Loader at all. Touching
 * {@code cpw.mods.fml.common.Loader} from {@code injectData} defines the class
 * before jarjar's LoaderV2 patch applies, so FML's own {@code Loader.instance()}
 * then dies with an {@code IllegalAccessError} on GT:NH 2.9.2+ (jarjar 0.4.1).
 *
 * <p>
 * No game is needed here: the test reads the built class files and looks for the
 * Loader name in their constant pools, where every compile-time reference and
 * every string literal must appear.
 */
class CoremodPhaseMustNotTouchFmlLoaderTest {

    /** The name the JVM sees for the class, as it appears in a class file. */
    private static final String FML_LOADER_INTERNAL = "cpw/mods/fml/common/Loader";

    /** The source-level name, in case it was kept as a string literal. */
    private static final String FML_LOADER_SOURCE = "cpw.mods.fml.common.Loader";

    @Test
    void pollutionPreloadDoesNotReferenceFmlLoader() throws IOException {
        assertNoFmlLoader("PollutionPreload", bytesOf(PollutionPreload.class));
    }

    @Test
    void fmlPluginDoesNotReferenceFmlLoader() throws IOException {
        assertNoFmlLoader("FMLPlugin", bytesOf(FMLPlugin.class));
    }

    @Test
    void bogoSorterTeamWalletTransformerDoesNotReferenceFmlLoader() throws IOException {
        assertNoFmlLoader("BogoSorterTeamWalletTransformer", bytesOf(BogoSorterTeamWalletTransformer.class));
    }

    @Test
    void bogoSorterTeamWalletPatchDoesNotReferenceFmlLoader() throws IOException {
        assertNoFmlLoader("BogoSorterTeamWalletPatch", bytesOf(BogoSorterTeamWalletPatch.class));
    }

    @Test
    void bogoSorterTeamWalletSettingsDoesNotReferenceFmlLoader() throws IOException {
        assertNoFmlLoader("BogoSorterTeamWalletSettings", bytesOf(BogoSorterTeamWalletSettings.class));
    }

    private static void assertNoFmlLoader(String owner, byte[] classBytes) {
        Set<String> utf8 = utf8Constants(classBytes);
        assertFalse(utf8.isEmpty(), "constant pool of " + owner + " gave no UTF8 entries - the parse is broken");
        assertFalse(
            utf8.contains(FML_LOADER_INTERNAL),
            owner + " must not reference "
                + FML_LOADER_SOURCE
                + " in the coremod phase; touching FML's Loader "
                + "there defines it before jarjar's LoaderV2 patch applies and kills the boot on GT:NH 2.9.2+");
        assertFalse(
            utf8.contains(FML_LOADER_SOURCE),
            owner + " must not carry the string literal \""
                + FML_LOADER_SOURCE
                + "\"; the coremod phase may only "
                + "use GregTech's config folder and a mods/*.jar name scan");
    }

    /** True if the given class bytes name FML's Loader anywhere in the constant pool. */
    static boolean hasFmlLoaderReference(byte[] classBytes) {
        Set<String> utf8 = utf8Constants(classBytes);
        return utf8.contains(FML_LOADER_INTERNAL) || utf8.contains(FML_LOADER_SOURCE);
    }

    /**
     * Every CONSTANT_Utf8 string in a class file, read straight from the constant
     * pool so a reference cannot hide behind compiler naming.
     */
    static Set<String> utf8Constants(byte[] classBytes) {
        if (classBytes == null || classBytes.length < 10) {
            throw new IllegalArgumentException("not a class file: too short");
        }
        try {
            DataInputStream in = new DataInputStream(new ByteArrayInputStream(classBytes));
            if (in.readInt() != 0xCAFEBABE) {
                throw new IllegalArgumentException("not a class file: bad magic");
            }
            in.readUnsignedShort(); // minor version
            in.readUnsignedShort(); // major version
            int poolCount = in.readUnsignedShort();
            Set<String> utf8 = new HashSet<String>();
            for (int index = 1; index < poolCount; index++) {
                int tag = in.readUnsignedByte();
                switch (tag) {
                    case 1: // CONSTANT_Utf8
                        utf8.add(in.readUTF());
                        break;
                    case 7: // Class
                    case 8: // String
                    case 16: // MethodType
                    case 19: // Module
                    case 20: // Package
                        in.skipBytes(2);
                        break;
                    case 15: // MethodHandle
                        in.skipBytes(3);
                        break;
                    case 3: // Integer
                    case 4: // Float
                    case 9: // Fieldref
                    case 10: // Methodref
                    case 11: // InterfaceMethodref
                    case 12: // NameAndType
                    case 17: // Dynamic
                    case 18: // InvokeDynamic
                        in.skipBytes(4);
                        break;
                    case 5: // Long
                    case 6: // Double
                        in.skipBytes(8);
                        index++; // both take two pool slots
                        break;
                    default:
                        throw new IllegalArgumentException("unknown constant pool tag " + tag + " at index " + index);
                }
            }
            return utf8;
        } catch (IOException failure) {
            throw new IllegalArgumentException("truncated class file", failure);
        }
    }

    private static byte[] bytesOf(Class<?> type) throws IOException {
        String resource = "/" + type.getName()
            .replace('.', '/') + ".class";
        InputStream in = CoremodPhaseMustNotTouchFmlLoaderTest.class.getResourceAsStream(resource);
        if (in == null) {
            throw new IllegalStateException("class file not on the test classpath: " + resource);
        }
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            int read;
            while ((read = in.read(buffer)) != -1) {
                out.write(buffer, 0, read);
            }
            return out.toByteArray();
        } finally {
            in.close();
        }
    }
}
