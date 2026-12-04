package org.fz.nettyx.serializer.schema.type;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.buffer.UnpooledByteBufAllocator;
import io.netty.buffer.UnpooledHeapByteBuf;
import org.fz.nettyx.exception.TooLessBytesException;
import org.fz.nettyx.exception.TypeJudgmentException;
import org.fz.nettyx.serializer.struct.basic.Basic;
import org.fz.nettyx.serializer.struct.StructScannerTestSupport;
import org.junit.Test;

import java.lang.reflect.Constructor;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.List;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;

/**
 * Verifies direct value handlers for every built-in scalar wire type.
 *
 * @author fengbinbin
 * @version 1.0
 * @since 2026-11-19
 */
public class SchemaScalarTypeBuiltinValueTest
{

    private static final List<BuiltIn> BUILTIN_TYPES = List.of(
            new BuiltIn("int8_t", "CChar"),
            new BuiltIn("uint8_t", "CuChar"),
            new BuiltIn("char8_t", "CppChar8T"),
            new BuiltIn("int16_t", "CShort"),
            new BuiltIn("uint16_t", "CuShort"),
            new BuiltIn("int32_t", "CInt"),
            new BuiltIn("uint32_t", "CuInt"),
            new BuiltIn("char32_t", "CppChar32T"),
            new BuiltIn("int64_t", "CLong8"),
            new BuiltIn("uint64_t", "CuLong8"),
            new BuiltIn("float", "CFloat"),
            new BuiltIn("double", "CDouble"),
            new BuiltIn("bool", "CppBool"),
            new BuiltIn("char16_t", "CppChar16T"));

    private record BuiltIn(String name, String basicClass) {}

    @Test
    public void legacyBasicNamesAndNonCanonicalSpellingsAreRejected()
    {
        for (String name : List.of(
                "CChar", "CInt8T", "CuChar", "CuInt8T", "CppuChar", "CppChar8T",
                "CShort", "CInt16T", "CppShort", "CuShort", "CuInt16T", "CppuShort",
                "CInt", "CLong4", "CInt32T", "CppInt", "CppLong4", "CuInt",
                "CuLong4", "CuInt32T", "CppuInt", "CppuLong4", "CppChar32T", "CLong8",
                "CLongLong", "CInt64T", "CppLong8", "CppLongLong", "CuLong8", "CuLongLong",
                "CuInt64T", "CppuLong8", "CppuLongLong", "CFloat", "CppFloat", "CDouble",
                "CppDouble", "CppBool", "CppChar16T", "BOOL", "Int32_t", "int",
                "long")) {
            assertThrows(TypeJudgmentException.class, () -> SchemaScalarType.resolve(name));
        }
    }

    @Test
    public void directHandlersMatchEachBuiltInBasicWireImplementation() throws Exception
    {
        for (BuiltIn builtIn : BUILTIN_TYPES) {
            String name = builtIn.name();
            SchemaScalarType scalar = SchemaScalarType.resolve(name);
            Constructor<?> valueConstructor = findValueConstructor(legacyType(builtIn.basicClass()));
            Object sample = sampleValue(valueConstructor.getParameterTypes()[0]);
            Basic<?> wrapped = (Basic<?>) valueConstructor.newInstance(sample);
            assertEquals(name, wrapped.size(), scalar.width());

            for (ByteOrder byteOrder : List.of(ByteOrder.BIG_ENDIAN, ByteOrder.LITTLE_ENDIAN)) {
                ByteBuf expected = Unpooled.buffer(wrapped.size());
                ByteBuf actual = Unpooled.buffer(wrapped.size());
                try {
                    wrapped.write(expected, byteOrder);
                    scalar.write(actual, byteOrder, sample);

                    byte[] expectedBytes = readableBytes(expected);
                    assertArrayEquals(name + " " + byteOrder, expectedBytes, readableBytes(actual));

                    ByteBuf input = Unpooled.wrappedBuffer(expectedBytes);
                    try {
                        assertEquals(name + " " + byteOrder, wrapped.value(),
                                     scalar.read(input, byteOrder));
                        assertEquals(scalar.width(), input.readerIndex());
                    }
                    finally {
                        input.release();
                    }
                }
                finally {
                    expected.release();
                    actual.release();
                }
            }
        }
    }

    @Test
    public void readersKeepShortInputErrorsForEveryBuiltInType()
    {
        for (BuiltIn builtIn : BUILTIN_TYPES) {
            String name = builtIn.name();
            SchemaScalarType scalar = SchemaScalarType.resolve(name);
            int size = scalar.width();
            for (ByteOrder byteOrder : List.of(ByteOrder.BIG_ENDIAN, ByteOrder.LITTLE_ENDIAN)) {
                ByteBuf input = Unpooled.buffer(size - 1);
                try {
                    input.writeZero(size - 1);
                    TooLessBytesException error = assertThrows(TooLessBytesException.class,
                            () -> scalar.read(input, byteOrder));
                    assertEquals(size, error.getExpectLength());
                    assertEquals(size - 1, error.getProvideLength());
                    assertEquals(0, input.readerIndex());
                }
                finally {
                    input.release();
                }
            }
        }
    }

    @Test
    public void unsignedWritersPreserveNumericConversionAndRejectOutOfRangeValues()
    {
        assertInvalid("uint8_t", null);
        assertInvalid("uint8_t", -1);
        assertInvalid("uint8_t", 256);
        assertInvalid("char8_t", 0x1_0000_0000L);
        assertInvalid("uint8_t", BigInteger.ONE.shiftLeft(64));

        assertInvalid("uint16_t", null);
        assertInvalid("uint16_t", -1);
        assertInvalid("uint16_t", 65536);
        assertInvalid("uint16_t", 0x1_0000_0000L);

        assertInvalid("uint32_t", null);
        assertInvalid("uint32_t", -1L);
        assertInvalid("uint32_t", 0x1_0000_0000L);
        assertInvalid("uint32_t", BigInteger.ONE.shiftLeft(64));
        assertInvalid("char32_t", null);

        assertInvalid("uint64_t", null);
        assertInvalid("uint64_t", BigInteger.valueOf(-1));
        assertInvalid("uint64_t", BigInteger.ONE.shiftLeft(64));
    }

    @Test
    public void unsignedDecimalConversionIsBoundedBeforeTruncation()
    {
        BigDecimal hugeExponent = new BigDecimal("1E+1000000000");
        assertEncoded("uint8_t", new BigDecimal("255.9"), ByteOrder.BIG_ENDIAN, new byte[]{(byte) 0xFF});
        assertEncoded("uint8_t", new BigDecimal("-0.5"), ByteOrder.BIG_ENDIAN, new byte[]{0});
        assertEncoded("uint32_t", new BigDecimal("4294967295.9"), ByteOrder.BIG_ENDIAN,
                      ByteBuffer.allocate(Integer.BYTES).putInt(-1).array());
        assertEncoded("uint64_t", new BigDecimal("18446744073709551615.9"), ByteOrder.BIG_ENDIAN,
                      ByteBuffer.allocate(Long.BYTES).putLong(-1L).array());
        assertInvalid("uint8_t", new BigDecimal("-1.0"));
        assertInvalid("uint8_t", hugeExponent);
        assertInvalid("uint32_t", hugeExponent);
        assertInvalid("uint64_t", hugeExponent);
    }

    @Test
    public void numericWritersAcceptTextAndCheckUnsignedBoundariesBeforeWriting()
    {
        ByteOrder order = ByteOrder.LITTLE_ENDIAN;
        assertEncoded("int64_t", "42", order, ByteBuffer.allocate(Long.BYTES).order(order).putLong(42).array());
        assertEncoded("float", "1.5", order, ByteBuffer.allocate(Float.BYTES).order(order).putFloat(1.5F).array());
        assertEncoded("double", "1.5", order, ByteBuffer.allocate(Double.BYTES).order(order).putDouble(1.5).array());
        assertEncoded("uint8_t", "255.9", order, new byte[]{(byte) 0xFF});
        assertEncoded("uint8_t", BigInteger.valueOf(255), order, new byte[]{(byte) 0xFF});
        assertEncoded("uint64_t", 42L, order, ByteBuffer.allocate(Long.BYTES).order(order).putLong(42).array());

        assertInvalid("uint8_t", BigInteger.valueOf(-1));
        assertEncoded("uint8_t", "", order, new byte[]{0});
        assertInvalid("uint64_t", null);
        assertInvalid("uint64_t", new BigDecimal("-1.0"));
    }

    @Test
    public void readerReportsIndexErrorsWhenTheBackingBufferWasShrunk()
    {
        // The heap buffer checks its backing array even when the slice retains its original indices.
        ByteBuf backing = new UnpooledHeapByteBuf(UnpooledByteBufAllocator.DEFAULT, Integer.BYTES, Integer.BYTES);
        try {
            backing.writeInt(42);
            ByteBuf view = backing.slice();
            backing.capacity(0);
            SchemaScalarType scalarType = SchemaScalarType.resolve("int32_t");
            TooLessBytesException error = assertThrows(TooLessBytesException.class,
                    () -> scalarType.read(view, ByteOrder.BIG_ENDIAN));
            assertEquals(Integer.BYTES, error.getExpectLength());
            assertEquals(Integer.BYTES, error.getProvideLength());
            assertEquals(0, view.readerIndex());
        }
        finally {
            backing.release();
        }
    }

    @Test
    public void unsignedAndCharacterHandlersPreserveBoundaryValues()
    {
        BigInteger maxUnsigned64 = BigInteger.ONE.shiftLeft(64).subtract(BigInteger.ONE);
        for (ByteOrder byteOrder : List.of(ByteOrder.BIG_ENDIAN, ByteOrder.LITTLE_ENDIAN)) {
            for (String name : List.of("uint8_t", "char8_t")) {
                assertRoundTrip(name, (short) 0, byteOrder, new byte[]{0});
                assertRoundTrip(name, (short) 0xFF, byteOrder, new byte[]{(byte) 0xFF});
            }
            assertRoundTrip("uint16_t", 0, byteOrder,
                            ByteBuffer.allocate(Short.BYTES).order(byteOrder).putShort((short) 0).array());
            assertRoundTrip("uint16_t", 0xFFFF, byteOrder,
                            ByteBuffer.allocate(Short.BYTES).order(byteOrder).putShort((short) -1).array());
            for (String name : List.of("uint32_t", "char32_t"))
                assertRoundTrip(name, 0xFFFF_FFFFL, byteOrder,
                                ByteBuffer.allocate(Integer.BYTES).order(byteOrder).putInt(-1).array());

            byte[] maxBytes = ByteBuffer.allocate(Long.BYTES).order(byteOrder).putLong(-1L).array();
            assertRoundTrip("uint64_t", maxUnsigned64, byteOrder, maxBytes);

            assertRoundTrip("bool", false, byteOrder, new byte[]{0});
            assertRoundTrip("bool", true, byteOrder, new byte[]{1});
            ByteBuf nonZeroBoolean = Unpooled.wrappedBuffer(new byte[]{(byte) 0x80});
            try {
                assertEquals(Boolean.TRUE, SchemaScalarType.resolve("bool")
                        .read(nonZeroBoolean, byteOrder));
            }
            finally {
                nonZeroBoolean.release();
            }

            for (char value : new char[]{0, '\uD800', Character.MAX_VALUE})
                assertRoundTrip("char16_t", value, byteOrder,
                                ByteBuffer.allocate(Character.BYTES).order(byteOrder).putChar(value).array());
        }
    }

    private static void assertRoundTrip(String typeName, Object value, ByteOrder byteOrder, byte[] expectedBytes)
    {
        SchemaScalarType scalar = SchemaScalarType.resolve(typeName);
        ByteBuf output = Unpooled.buffer(expectedBytes.length);
        ByteBuf input = Unpooled.wrappedBuffer(expectedBytes);
        try {
            scalar.write(output, byteOrder, value);
            assertArrayEquals(typeName + " " + byteOrder, expectedBytes, readableBytes(output));
            assertEquals(value, scalar.read(input, byteOrder));
        }
        finally {
            output.release();
            input.release();
        }
    }

    private static void assertInvalid(String typeName, Object value)
    {
        SchemaScalarType scalar = SchemaScalarType.resolve(typeName);
        ByteBuf output = Unpooled.buffer();
        try {
            assertThrows(IllegalArgumentException.class,
                         () -> scalar.write(output, ByteOrder.BIG_ENDIAN, value));
            assertEquals(0, output.writerIndex());
        }
        finally {
            output.release();
        }
    }

    private static void assertEncoded(String typeName, Object value, ByteOrder byteOrder, byte[] expectedBytes)
    {
        SchemaScalarType scalar = SchemaScalarType.resolve(typeName);
        ByteBuf output = Unpooled.buffer(expectedBytes.length);
        try {
            scalar.write(output, byteOrder, value);
            assertArrayEquals(typeName, expectedBytes, readableBytes(output));
        }
        finally {
            output.release();
        }
    }

    private static Class<?> legacyType(String name)
    {
        return StructScannerTestSupport.discoverClasses(Basic.class.getPackageName()).stream()
                .filter(type -> type.getSimpleName().equals(name) && Basic.class.isAssignableFrom(type))
                .findFirst()
                .orElseThrow();
    }

    private static Constructor<?> findValueConstructor(Class<?> basicClass)
    {
        for (Constructor<?> constructor : basicClass.getConstructors())
            if (constructor.getParameterCount() == 1) return constructor;
        throw new AssertionError("value constructor not found: " + basicClass.getName());
    }

    private static Object sampleValue(Class<?> type)
    {
        if (type == Byte.class) return (byte) 1;
        if (type == Short.class) return (short) 1;
        if (type == Integer.class) return 1;
        if (type == Long.class) return 1L;
        if (type == Float.class) return 1.0F;
        if (type == Double.class) return 1.0D;
        if (type == Character.class) return 'A';
        if (type == Boolean.class) return true;
        if (type == BigInteger.class) return BigInteger.ONE;
        throw new AssertionError("unsupported value constructor type: " + type);
    }

    private static byte[] readableBytes(ByteBuf buffer)
    {
        byte[] bytes = new byte[buffer.readableBytes()];
        buffer.getBytes(buffer.readerIndex(), bytes);
        return bytes;
    }
}
