package com.jointspaceforce.patchee.features;

import java.nio.charset.StandardCharsets;

/**
 * Finds the byte range of one method's {@code Code} attribute inside a raw
 * class file.
 *
 * <p>
 * {@link LightOverlayPatch} edits two opcodes by offset. Those offsets must be
 * inside NEI's {@code getSpawnMode(int)} method body, not merely somewhere in
 * the class file, so this parser walks the class structure by hand — magic
 * number, constant pool, fields, then methods — and returns the
 * {@code [codeStart, codeEnd)} offsets of the matching method's code array.
 *
 * <p>
 * It never throws and never logs. Anything that does not parse cleanly, an
 * absent method, or an abstract/native method (which has no code) returns
 * {@code null}, and the caller then leaves the class untouched.
 */
final class ClassCodeRange {

    private static final int ACC_NATIVE = 0x0100;

    private static final int ACC_ABSTRACT = 0x0400;

    private ClassCodeRange() {}

    /**
     * The code array offsets of {@code methodName}{@code descriptor}, or {@code null} when the
     * class cannot be parsed, the method is absent, or it is abstract or native.
     *
     * @return {@code {codeStart, codeEnd}} byte offsets into {@code classBytes}
     */
    static int[] codeFor(byte[] classBytes, String methodName, String descriptor) {
        if (classBytes == null || methodName == null || descriptor == null) {
            return null;
        }
        try {
            if (classBytes.length < 10) {
                return null;
            }
            if (u1(classBytes, 0) != 0xCA || u1(classBytes, 1) != 0xFE
                || u1(classBytes, 2) != 0xBA
                || u1(classBytes, 3) != 0xBE) {
                return null;
            }
            int pos = 8; // magic(4) + minor(2) + major(2)

            int constantPoolCount = u2(classBytes, pos);
            pos += 2;
            String[] utf8 = new String[constantPoolCount];
            for (int i = 1; i < constantPoolCount; i++) {
                int tag = u1(classBytes, pos);
                pos += 1;
                switch (tag) {
                    case 1: {
                        int length = u2(classBytes, pos);
                        pos += 2;
                        require(classBytes, pos, length);
                        utf8[i] = new String(classBytes, pos, length, StandardCharsets.UTF_8);
                        pos += length;
                        break;
                    }
                    case 3: // Integer
                    case 4: // Float
                    case 9: // Fieldref
                    case 10: // Methodref
                    case 11: // InterfaceMethodref
                    case 12: // NameAndType
                    case 17: // Dynamic
                    case 18: // InvokeDynamic
                        require(classBytes, pos, 4);
                        pos += 4;
                        break;
                    case 5: // Long
                    case 6: // Double
                        require(classBytes, pos, 8);
                        pos += 8;
                        i++; // these take two constant-pool slots
                        break;
                    case 7: // Class
                    case 8: // String
                    case 16: // MethodType
                    case 19: // Module
                    case 20: // Package
                        require(classBytes, pos, 2);
                        pos += 2;
                        break;
                    case 15: // MethodHandle
                        require(classBytes, pos, 3);
                        pos += 3;
                        break;
                    default:
                        return null;
                }
            }

            pos += 6; // access_flags, this_class, super_class
            int interfacesCount = u2(classBytes, pos);
            pos += 2;
            require(classBytes, pos, 2L * interfacesCount);
            pos += 2 * interfacesCount;

            int fieldsCount = u2(classBytes, pos);
            pos += 2;
            for (int i = 0; i < fieldsCount; i++) {
                pos = skipMember(classBytes, pos);
            }

            int methodsCount = u2(classBytes, pos);
            pos += 2;
            for (int i = 0; i < methodsCount; i++) {
                int access = u2(classBytes, pos);
                int nameIndex = u2(classBytes, pos + 2);
                int descriptorIndex = u2(classBytes, pos + 4);
                int attributesCount = u2(classBytes, pos + 6);
                pos += 8;
                boolean matches = methodName.equals(utf8(utf8, nameIndex))
                    && descriptor.equals(utf8(utf8, descriptorIndex));
                if (matches && (access & (ACC_ABSTRACT | ACC_NATIVE)) != 0) {
                    return null;
                }
                for (int a = 0; a < attributesCount; a++) {
                    int attributeNameIndex = u2(classBytes, pos);
                    int attributeLength = u4AsInt(classBytes, pos + 2);
                    int body = pos + 6;
                    require(classBytes, body, attributeLength);
                    if (matches && "Code".equals(utf8(utf8, attributeNameIndex))) {
                        // max_stack(2) + max_locals(2) + code_length(4) must all be present.
                        if (attributeLength < 8) {
                            return null;
                        }
                        int codeLength = u4AsInt(classBytes, body + 4);
                        if (codeLength < 0 || codeLength > attributeLength - 8) {
                            return null;
                        }
                        int codeStart = body + 8;
                        require(classBytes, codeStart, codeLength);
                        return new int[] { codeStart, codeStart + codeLength };
                    }
                    pos = body + attributeLength;
                }
            }
            return null;
        } catch (RuntimeException malformed) {
            // Malformed or truncated bytes (ArrayIndexOutOfBoundsException included):
            // the caller leaves the class untouched.
            return null;
        }
    }

    /** Skips one field or method entry without its attributes' bodies: access, name, descriptor, attributes. */
    private static int skipMember(byte[] bytes, int pos) {
        int attributesCount = u2(bytes, pos + 6);
        pos += 8;
        for (int i = 0; i < attributesCount; i++) {
            int length = u4AsInt(bytes, pos + 2);
            int body = pos + 6;
            require(bytes, body, length);
            pos = body + length;
        }
        return pos;
    }

    private static String utf8(String[] table, int index) {
        return index > 0 && index < table.length ? table[index] : null;
    }

    /** Throws when {@code length} more bytes do not fit from {@code pos}. */
    private static void require(byte[] bytes, int pos, long length) {
        if (pos < 0 || length < 0 || pos + length > bytes.length) {
            throw new ArrayIndexOutOfBoundsException();
        }
    }

    private static int u1(byte[] bytes, int pos) {
        if (pos < 0 || pos >= bytes.length) {
            throw new ArrayIndexOutOfBoundsException();
        }
        return bytes[pos] & 0xFF;
    }

    private static int u2(byte[] bytes, int pos) {
        return (u1(bytes, pos) << 8) | u1(bytes, pos + 1);
    }

    /** An unsigned 4-byte value; a value that does not fit an int (never a real class) becomes negative. */
    private static int u4AsInt(byte[] bytes, int pos) {
        long value = ((long) u2(bytes, pos) << 16) | u2(bytes, pos + 2);
        return value > Integer.MAX_VALUE ? -1 : (int) value;
    }
}
