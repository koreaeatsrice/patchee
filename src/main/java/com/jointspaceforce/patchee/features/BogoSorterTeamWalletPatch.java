package com.jointspaceforce.patchee.features;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * The BogoSorter team-wallet byte patch: one field read, renamed in place.
 *
 * <p>
 * GT:NH 2.9.2 ships {@code bogosorter-1.3.55-GTNH}, whose
 * {@code com.cleanroommc.bogosorter.compat.VendingMachineCompat.canUseTeamWallet(EntityPlayerMP)}
 * reads {@code com.cubefury.vendingmachine.VMConfig$TeamSettings.soloTeam}.
 * {@code vendingmachine-0.4.105} renamed that field to
 * {@code allowSoloTeamWallet}, so the read throws {@link NoSuchFieldError} and
 * coin drop-off crashes. The patch rewrites that one {@code GETFIELD} name and
 * touches nothing else: the owner and descriptor stay as they are, no method is
 * added or removed and no branch offset moves, so the class still verifies.
 *
 * <p>
 * Before it edits anything it reads {@code VMConfig$TeamSettings.class} through
 * the given loader and ASM only. The field is renamed only when the shipped
 * class really declares {@code allowSoloTeamWallet:Z} and no longer declares
 * {@code soloTeam:Z}. A fixed upstream, an already-renamed read or a class that
 * does not match either known shape is reported and left byte-identical.
 *
 * <p>
 * Pure byte arrays in, a state and byte arrays out: no Minecraft, no Forge and
 * no class initialization, so it is unit-testable and safe at class-load time.
 */
public final class BogoSorterTeamWalletPatch {

    /** The BogoSorter class this patch edits. */
    public static final String TARGET_CLASS = "com.cleanroommc.bogosorter.compat.VendingMachineCompat";

    /** The method that reads the team setting. */
    public static final String METHOD_NAME = "canUseTeamWallet";

    /** The method's descriptor: one player in, a boolean out. */
    public static final String METHOD_DESC = "(Lnet/minecraft/entity/player/EntityPlayerMP;)Z";

    /** The class that owns the boolean field. */
    public static final String FIELD_OWNER = "com/cubefury/vendingmachine/VMConfig$TeamSettings";

    /** The field name BogoSorter 1.3.55-GTNH reads. */
    public static final String OLD_FIELD = "soloTeam";

    /** The field name Vending Machine 0.4.105 ships. */
    public static final String NEW_FIELD = "allowSoloTeamWallet";

    /** The class file the field declaration is read from, as a classpath resource. */
    public static final String RESOURCE = FIELD_OWNER + ".class";

    private static final String FIELD_DESC = "Z";

    /** What {@link #apply} found and did. */
    public enum State {

        /** The field read was renamed; {@link Result#bytes()} is the patched class. */
        PATCHED,

        /** The method already reads the new name; bytes are unchanged. */
        ALREADY_FIXED,

        /** The shipped TeamSettings still has the old shape; bytes are unchanged. */
        NOT_NEEDED,

        /** The class or the TeamSettings did not match either known shape; bytes are unchanged. */
        UNEXPECTED_SHAPE
    }

    /** The outcome of one {@link #apply} call. */
    public static final class Result {

        private final State state;
        private final byte[] bytes;
        private final String detail;

        Result(State state, byte[] bytes, String detail) {
            this.state = state;
            this.bytes = bytes;
            this.detail = detail;
        }

        public State state() {
            return state;
        }

        /** The class bytes to hand back to the loader (never null). */
        public byte[] bytes() {
            return bytes;
        }

        /** What was seen, in one line, for the log. */
        public String detail() {
            return detail;
        }
    }

    private BogoSorterTeamWalletPatch() {}

    /**
     * Rename the old team-wallet field read when, and only when, the shipped
     * TeamSettings class has the new field.
     *
     * @param original  the BogoSorter class bytes as the loader sees them
     * @param resources the loader that can read {@link #RESOURCE}; may be null
     */
    public static Result apply(byte[] original, ClassLoader resources) {
        if (original == null) {
            return unexpected("the class bytes are null", new byte[0]);
        }
        if (original.length == 0) {
            return unexpected("the class bytes are empty", original);
        }
        ClassNode node;
        try {
            node = readClass(original, 0);
        } catch (RuntimeException unreadable) {
            return unexpected("the class bytes could not be read: " + unreadable, original);
        }

        MethodNode target = null;
        int found = 0;
        for (MethodNode method : node.methods) {
            if (METHOD_NAME.equals(method.name) && METHOD_DESC.equals(method.desc)) {
                target = method;
                found++;
            }
        }
        if (found != 1) {
            return unexpected(
                "found " + found + " method(s) named " + METHOD_NAME + METHOD_DESC + ", expected exactly 1",
                original);
        }

        int oldRefs = 0;
        int newRefs = 0;
        FieldInsnNode oldRead = null;
        for (AbstractInsnNode insn : target.instructions.toArray()) {
            if (!(insn instanceof FieldInsnNode)) {
                continue;
            }
            FieldInsnNode field = (FieldInsnNode) insn;
            if (field.getOpcode() != Opcodes.GETFIELD || !FIELD_OWNER.equals(field.owner)
                || !FIELD_DESC.equals(field.desc)) {
                continue;
            }
            if (OLD_FIELD.equals(field.name)) {
                oldRefs++;
                if (oldRead == null) {
                    oldRead = field;
                }
            } else if (NEW_FIELD.equals(field.name)) {
                newRefs++;
            }
        }

        if (oldRefs == 0 && newRefs >= 1) {
            return new Result(
                State.ALREADY_FIXED,
                original,
                METHOD_NAME + " already reads " + NEW_FIELD + " (" + newRefs + " read(s))");
        }
        if (oldRefs == 1 && newRefs == 0) {
            return inspectTeamSettings(original, resources, node, oldRead);
        }
        return unexpected(
            "found " + oldRefs
                + " read(s) of "
                + OLD_FIELD
                + " and "
                + newRefs
                + " read(s) of "
                + NEW_FIELD
                + " in "
                + METHOD_NAME
                + ", expected exactly 1 of either",
            original);
    }

    private static Result inspectTeamSettings(byte[] original, ClassLoader resources, ClassNode node,
        FieldInsnNode oldRead) {
        if (resources == null) {
            return notNeeded("no class loader is available to read " + RESOURCE, original);
        }
        InputStream stream;
        try {
            stream = resources.getResourceAsStream(RESOURCE);
        } catch (RuntimeException unavailable) {
            return unexpected("could not open " + RESOURCE + ": " + unavailable, original);
        }
        if (stream == null) {
            return notNeeded(RESOURCE + " is not present", original);
        }
        byte[] settingsBytes;
        try {
            settingsBytes = readAll(stream);
        } catch (IOException | RuntimeException unreadable) {
            return unexpected("could not read " + RESOURCE + ": " + unreadable, original);
        } finally {
            close(stream);
        }

        boolean declaresOld;
        boolean declaresNew;
        try {
            Fields fields = fieldsOf(settingsBytes);
            declaresOld = fields.soloTeam;
            declaresNew = fields.allowSoloTeamWallet;
        } catch (RuntimeException unreadable) {
            return unexpected("the " + RESOURCE + " bytes could not be read: " + unreadable, original);
        }

        if (declaresOld) {
            return notNeeded(RESOURCE + " still declares " + OLD_FIELD + ":Z", original);
        }
        if (!declaresNew) {
            return notNeeded(RESOURCE + " does not declare " + NEW_FIELD + ":Z", original);
        }

        oldRead.name = NEW_FIELD;
        ClassWriter writer = new ClassWriter(0);
        node.accept(writer);
        return new Result(State.PATCHED, writer.toByteArray(), "renamed " + OLD_FIELD + " to " + NEW_FIELD);
    }

    /** The two boolean fields the decision depends on. */
    private static final class Fields {

        private boolean soloTeam;
        private boolean allowSoloTeamWallet;
    }

    private static Fields fieldsOf(byte[] bytes) {
        ClassNode node = readClass(bytes, ClassReader.SKIP_CODE);
        Fields fields = new Fields();
        for (FieldNode field : node.fields) {
            if (!FIELD_DESC.equals(field.desc)) {
                continue;
            }
            if (OLD_FIELD.equals(field.name)) {
                fields.soloTeam = true;
            } else if (NEW_FIELD.equals(field.name)) {
                fields.allowSoloTeamWallet = true;
            }
        }
        return fields;
    }

    private static ClassNode readClass(byte[] bytes, int flags) {
        ClassNode node = new ClassNode();
        new ClassReader(bytes).accept(node, flags);
        return node;
    }

    private static byte[] readAll(InputStream stream) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        int read;
        while ((read = stream.read(buffer)) != -1) {
            out.write(buffer, 0, read);
        }
        return out.toByteArray();
    }

    private static void close(InputStream stream) {
        try {
            stream.close();
        } catch (IOException ignored) {
            // the bytes were already read; a failed close cannot change the decision
        }
    }

    private static Result notNeeded(String detail, byte[] original) {
        return new Result(State.NOT_NEEDED, original, detail);
    }

    private static Result unexpected(String detail, byte[] original) {
        return new Result(State.UNEXPECTED_SHAPE, original, detail);
    }
}
