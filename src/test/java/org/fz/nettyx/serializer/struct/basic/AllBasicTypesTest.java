package org.fz.nettyx.serializer.struct.basic;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import org.fz.nettyx.serializer.struct.basic.c.signed.CChar;
import org.fz.nettyx.serializer.struct.basic.c.unsigned.CuChar;
import org.fz.nettyx.serializer.struct.basic.c.unsigned.CuInt;
import org.fz.nettyx.serializer.struct.basic.c.unsigned.CuShort;
import org.fz.nettyx.serializer.struct.basic.cpp.unsigned.CppChar16T;
import org.fz.nettyx.serializer.struct.basic.cpp.unsigned.CppChar32T;
import org.fz.nettyx.serializer.struct.basic.cpp.unsigned.CppChar8T;
import org.fz.nettyx.serializer.struct.basic.cpp.unsigned.CppuChar;
import org.fz.nettyx.serializer.struct.basic.c.stdint.unsigned.CuInt8T;
import org.fz.nettyx.serializer.struct.StructScannerTestSupport;
import org.junit.Test;

import java.lang.reflect.Constructor;
import java.lang.reflect.Modifier;
import java.math.BigInteger;
import java.nio.ByteOrder;
import java.nio.charset.Charset;
import java.util.Comparator;
import java.util.List;

import static org.junit.Assert.*;

/**
 * Verifies binary round trips in both byte orders and boundary behavior for built-in basic types.
 *
 * @author fengbinbin
 * @version 1.0
 * @since 2026-07-29
 */
public class AllBasicTypesTest {

    @Test
    public void everyBuiltInBasicTypeRoundTripsBothByteOrders() throws Exception {
        var productionSource = Basic.class.getProtectionDomain().getCodeSource();
        List<Class<?>> basicTypes = StructScannerTestSupport.discoverClasses(Basic.class.getPackageName())
                .stream()
                .filter(type -> type != Basic.class
                        && Basic.class.isAssignableFrom(type)
                        && productionSource.equals(type.getProtectionDomain().getCodeSource())
                        && !type.isAnonymousClass()
                        && !type.isMemberClass()
                        && type.getEnclosingClass() == null
                        && !Modifier.isAbstract(type.getModifiers()) && !type.isSynthetic())
                .sorted(Comparator.comparing(Class::getName))
                .toList();
        assertTrue(basicTypes.size() >= 35);

        for (Class<?> rawType : basicTypes) {
            Class<? extends Basic<?>> basicType = (Class<? extends Basic<?>>) rawType;
            Constructor<? extends Basic<?>> bufferConstructor =
                    basicType.getConstructor(ByteBuf.class, ByteOrder.class);
            for (ByteOrder byteOrder : new ByteOrder[]{ByteOrder.BIG_ENDIAN, ByteOrder.LITTLE_ENDIAN}) {
                int size = instantiateForSize(bufferConstructor, byteOrder).size();
                byte[] bytes = bytes(size);
                ByteBuf input = Unpooled.wrappedBuffer(bytes);
                ByteBuf output = Unpooled.buffer(size);
                try {
                    Basic<?> value = bufferConstructor.newInstance(input, byteOrder);
                    assertEquals(size, value.size());
                    assertNotNull(value.value());
                    assertNotNull(value.toString());
                    value.write(output, byteOrder);
                    byte[] actual = new byte[output.readableBytes()];
                    output.getBytes(output.readerIndex(), actual);
                    assertArrayEquals(basicType.getName(), bytes, actual);

                    Basic<?> decoded = bufferConstructor.newInstance(output, byteOrder);
                    assertEquals(basicType.getName(), value, decoded);
                    assertEquals(basicType.getName(), value.hashCode(), decoded.hashCode());
                    assertEquals(basicType.getName(), 0, compare(value, decoded));
                }
                finally {
                    input.release();
                    output.release();
                }
            }

            Constructor<?> valueConstructor = findValueConstructor(basicType);
            Object sample = sampleValue(valueConstructor.getParameterTypes()[0]);
            Basic<?> fromValue = (Basic<?>) valueConstructor.newInstance(sample);
            assertNotNull(fromValue.value());
            for (ByteOrder byteOrder : new ByteOrder[]{ByteOrder.BIG_ENDIAN, ByteOrder.LITTLE_ENDIAN}) {
                ByteBuf output = Unpooled.buffer(fromValue.size());
                try {
                    fromValue.write(output, byteOrder);
                    assertEquals(fromValue.size(), output.readableBytes());
                }
                finally {
                    output.release();
                }
            }
        }
    }

    @Test
    public void unsignedCTypesRejectInvalidConstructionAndWriteRanges() {
        assertThrows(IllegalArgumentException.class, () -> new CuShort(null));
        assertThrows(IllegalArgumentException.class, () -> new CuShort(-1));
        assertWriteRejected(new CuShort(65536));
        CuShort invalidShort = new CuShort(1);
        invalidShort.value = null;
        assertWriteRejected(invalidShort);
        invalidShort.value = -1;
        assertWriteRejected(invalidShort);

        assertThrows(IllegalArgumentException.class, () -> new CuInt(null));
        assertThrows(IllegalArgumentException.class, () -> new CuInt(-1L));
        assertWriteRejected(new CuInt(0x1_0000_0000L));
        CuInt invalidInt = new CuInt(1L);
        invalidInt.value = null;
        assertWriteRejected(invalidInt);
        invalidInt.value = -1L;
        assertWriteRejected(invalidInt);

        assertThrows(IllegalArgumentException.class, () -> new CuChar(null));
        assertThrows(IllegalArgumentException.class, () -> new CuChar(-1));
        assertThrows(IllegalArgumentException.class, () -> new CuChar(256));
        CuChar invalidChar = new CuChar(1);
        invalidChar.value = null;
        assertWriteRejected(invalidChar);
        invalidChar.value = (short) -1;
        assertWriteRejected(invalidChar);
        invalidChar.value = (short) 256;
        assertWriteRejected(invalidChar);
    }

    @Test
    public void fixedWidthUnsignedTypesRejectInvalidConstructionAndWriteRanges() {
        assertThrows(IllegalArgumentException.class, () -> new CuInt8T(-1));
        assertThrows(IllegalArgumentException.class, () -> new CuInt8T(null));
        assertThrows(IllegalArgumentException.class, () -> new CuInt8T(256));
        CuInt8T invalidUint8 = new CuInt8T(1);
        invalidUint8.value = null;
        assertWriteRejected(invalidUint8);
        invalidUint8.value = (short) -1;
        assertWriteRejected(invalidUint8);
        invalidUint8.value = (short) 256;
        assertWriteRejected(invalidUint8);

        assertThrows(IllegalArgumentException.class, () -> new CppChar32T(-1L));
        assertThrows(IllegalArgumentException.class, () -> new CppChar32T(0x1_0000_0000L));
        CppChar32T invalidChar32 = new CppChar32T(1L);
        invalidChar32.value = null;
        assertWriteRejected(invalidChar32);
        invalidChar32.value = 0x1_0000_0000L;
        assertWriteRejected(invalidChar32);
    }

    @Test
    public void characterBasicTypesRenderNullAndNonNullValues() {
        CChar cChar = new CChar(0);
        cChar.value = null;
        CuChar cuChar = new CuChar(0);
        cuChar.value = null;
        CppuChar cppUChar = new CppuChar(0);
        cppUChar.value = null;

        assertEquals("", cChar.toString());
        assertEquals("", cuChar.toString());
        assertEquals("", cppUChar.toString());
        assertEquals("65", new CChar(65).toString());
        assertEquals("65", new CuChar(65).toString());
        assertEquals("", new CppChar16T(null).toString());
        assertEquals("", new CppChar32T(null).toString());
        assertEquals("A", new CppChar16T('A').toString());
        assertEquals("65", new CppChar32T(65L).toString());
    }

    @Test
    public void characterTypesDoNotExposeCharsetConversion() {
        Class<?>[] characterTypes = {
                CChar.class,
                CuChar.class,
                CppChar8T.class,
                CppChar16T.class,
                CppChar32T.class
        };

        for (Class<?> characterType : characterTypes) {
            assertThrows(NoSuchMethodException.class,
                         () -> characterType.getMethod("toString", Charset.class));
        }
    }

    @Test
    public void cppCharacterTypesAreClassifiedAsUnsigned() {
        String unsignedPackage = "org.fz.nettyx.serializer.struct.basic.cpp.unsigned";

        assertEquals(unsignedPackage, CppChar8T.class.getPackageName());
        assertEquals(unsignedPackage, CppChar16T.class.getPackageName());
        assertEquals(unsignedPackage, CppChar32T.class.getPackageName());
    }

    @Test
    public void char8TypeUsesUnsignedValueAndMetadata() {
        CppChar8T value = new CppChar8T(0xFF);

        assertFalse(value.hasSigned());
        assertEquals(0xFF, value.value().intValue());
    }

    @Test
    public void char16TypeUsesUnsignedMetadata() {
        assertFalse(new CppChar16T(Character.MAX_VALUE).hasSigned());
    }

    @Test
    public void char32TypePreservesUnsignedValuesInBothByteOrders() {
        long expected = 0xFEDCBA98L;
        assertEquals(expected, new CppChar32T(expected).value().longValue());

        for (ByteOrder byteOrder : new ByteOrder[]{ByteOrder.BIG_ENDIAN, ByteOrder.LITTLE_ENDIAN}) {
            ByteBuf buffer = Unpooled.buffer(Integer.BYTES);
            try {
                if (byteOrder == ByteOrder.LITTLE_ENDIAN) buffer.writeIntLE((int) expected);
                else                                      buffer.writeInt((int) expected);

                CppChar32T value = new CppChar32T(buffer, byteOrder);
                assertFalse(value.hasSigned());
                assertEquals(expected, value.value().longValue());
            }
            finally {
                buffer.release();
            }
        }
    }

    @Test
    public void char32TypeAcceptsTheFullUnsignedRangeThroughLongConstructor() {
        CppChar32T value = new CppChar32T(0xFFFF_FFFFL);
        assertEquals(0xFFFF_FFFFL, value.value().longValue());
    }

    private static Basic<?> instantiateForSize(
            Constructor<? extends Basic<?>> constructor,
            ByteOrder byteOrder) throws ReflectiveOperationException {
        ByteBuf input = Unpooled.wrappedBuffer(new byte[16]);
        try {
            return constructor.newInstance(input, byteOrder);
        }
        finally {
            input.release();
        }
    }

    private static byte[] bytes(int size) {
        byte[] bytes = new byte[size];
        for (int i = 0; i < size; i++) bytes[i] = (byte) (i + 1);
        return bytes;
    }

    private static Constructor<?> findValueConstructor(Class<?> basicType) {
        for (Constructor<?> constructor : basicType.getConstructors()) {
            if (constructor.getParameterCount() == 1
                    && constructor.getParameterTypes()[0] != ByteBuf.class) {
                return constructor;
            }
        }
        throw new AssertionError("value constructor not found: " + basicType);
    }

    private static Object sampleValue(Class<?> type) {
        if (type == Byte.class) return (byte) 1;
        if (type == Short.class) return (short) 1;
        if (type == Integer.class) return 1;
        if (type == Long.class) return 1L;
        if (type == Float.class) return 1.0f;
        if (type == Double.class) return 1.0d;
        if (type == Character.class) return 'A';
        if (type == Boolean.class) return true;
        if (type == BigInteger.class) return BigInteger.ONE;
        throw new AssertionError("unsupported value constructor type: " + type);
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private static int compare(Basic<?> left, Basic<?> right) {
        return ((Basic) left).compareTo((Basic) right);
    }

    private static void assertWriteRejected(Basic<?> value) {
        ByteBuf output = Unpooled.buffer();
        try {
            assertThrows(IllegalArgumentException.class,
                         () -> value.write(output, ByteOrder.BIG_ENDIAN));
        }
        finally {
            output.release();
        }
    }
}
