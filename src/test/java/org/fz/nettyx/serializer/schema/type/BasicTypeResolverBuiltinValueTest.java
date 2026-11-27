package org.fz.nettyx.serializer.schema.type;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.buffer.UnpooledByteBufAllocator;
import io.netty.buffer.UnpooledHeapByteBuf;
import org.fz.nettyx.exception.TooLessBytesException;
import org.fz.nettyx.exception.TypeJudgmentException;
import org.fz.nettyx.serializer.basic.Basic;
import org.fz.nettyx.serializer.basic.c.signed.CInt;
import org.fz.nettyx.serializer.basic.c.stdint.unsigned.CuInt16T;
import org.fz.nettyx.serializer.basic.cpp.unsigned.CppChar16T;
import org.junit.Test;

import java.lang.reflect.Constructor;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertThrows;

/**
 * Verifies direct value handlers for every built-in basic wire type.
 *
 * @author fengbinbin
 * @version 1.0
 * @since 2026-11-19
 */
public class BasicTypeResolverBuiltinValueTest
{

    private static final List<String> BUILTIN_TYPES = List.of(
            "CChar", "CInt8T", "CuChar", "CppChar8T", "CppuChar", "CuInt8T",
            "CShort", "CInt16T", "CppShort", "CuShort", "CuInt16T", "CppuShort",
            "CInt", "CLong4", "CInt32T", "CppInt", "CppLong4",
            "CuInt", "CuLong4", "CuInt32T", "CppuInt", "CppuLong4", "CppChar32T",
            "CLong8", "CLongLong", "CInt64T", "CppLong8", "CppLongLong",
            "CuLong8", "CuLongLong", "CuInt64T", "CppuLong8", "CppuLongLong",
            "CFloat", "CppFloat", "CDouble", "CppDouble", "CppBool", "CppChar16T");

    @Test
    public void javaSimpleNamesResolveAndOldWireNamesAreRejected()
    {
        assertSame(CInt.class, BasicTypeResolver.resolve("CInt"));
        assertSame(CuInt16T.class, BasicTypeResolver.resolve("CuInt16T"));
        assertSame(CppChar16T.class, BasicTypeResolver.resolve("CppChar16T"));
        assertThrows(TypeJudgmentException.class, () -> BasicTypeResolver.resolve("cint"));
        assertThrows(TypeJudgmentException.class, () -> BasicTypeResolver.resolve("cuint64_t"));
    }

    @Test
    public void duplicateRegistrationKeepsTheFirstType()
    {
        Class<? extends Basic<?>> first = BasicTypeResolver.resolve("CInt");
        Class<? extends Basic<?>> incoming = BasicTypeResolver.resolve("CShort");
        // Seed a collision without changing the shared registry or adding a fixture class.
        Map<String, Class<? extends Basic<?>>> types = new HashMap<>(Map.of(incoming.getSimpleName(), first));
        BasicTypeResolver.registerBasicTypes(types, Set.of(incoming));
        assertSame(first, types.get(incoming.getSimpleName()));
    }

    @Test
    public void everyBuiltInTypeHasADirectValueHandler()
    {
        assertNull(BasicTypeResolver.valueWireTypeFor(null));
        assertEquals(39, BUILTIN_TYPES.size());
        for (String name : BUILTIN_TYPES) {
            Class<? extends Basic<?>> basicClass = BasicTypeResolver.resolve(name);
            assertNotNull(name, BasicTypeResolver.valueWireTypeFor(basicClass));
        }
    }

    @Test
    public void directHandlersMatchEachBuiltInBasicWireImplementation() throws Exception
    {
        for (String name : BUILTIN_TYPES) {
            Class<? extends Basic<?>> basicClass = BasicTypeResolver.resolve(name);
            Constructor<?> valueConstructor = findValueConstructor(basicClass);
            Object sample = sampleValue(valueConstructor.getParameterTypes()[0]);
            Basic<?> wrapped = (Basic<?>) valueConstructor.newInstance(sample);

            for (ByteOrder byteOrder : List.of(ByteOrder.BIG_ENDIAN, ByteOrder.LITTLE_ENDIAN)) {
                ByteBuf expected = Unpooled.buffer(wrapped.size());
                ByteBuf actual = Unpooled.buffer(wrapped.size());
                try {
                    wrapped.write(expected, byteOrder);
                    BasicTypeResolver.valueWriterFor(basicClass).write(actual, byteOrder, sample);

                    byte[] expectedBytes = readableBytes(expected);
                    assertArrayEquals(name + " " + byteOrder, expectedBytes, readableBytes(actual));

                    ByteBuf input = Unpooled.wrappedBuffer(expectedBytes);
                    try {
                        assertEquals(name + " " + byteOrder, wrapped.value(),
                                     BasicTypeResolver.valueReaderFor(basicClass).read(input, byteOrder));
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
        for (String name : BUILTIN_TYPES) {
            Class<? extends Basic<?>> basicClass = BasicTypeResolver.resolve(name);
            int size = BasicTypeResolver.sizeOf(basicClass);
            for (ByteOrder byteOrder : List.of(ByteOrder.BIG_ENDIAN, ByteOrder.LITTLE_ENDIAN)) {
                ByteBuf input = Unpooled.buffer(size - 1);
                try {
                    input.writeZero(size - 1);
                    TooLessBytesException error = assertThrows(TooLessBytesException.class,
                            () -> BasicTypeResolver.valueReaderFor(basicClass).read(input, byteOrder));
                    assertEquals(size, error.getExpectLength());
                    assertEquals(size - 1, error.getProvideLength());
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
        assertInvalid("CuChar", null);
        assertInvalid("CuChar", -1);
        assertInvalid("CuChar", 256);
        assertInvalid("CppChar8T", 0x1_0000_0000L);
        assertInvalid("CppuChar", BigInteger.ONE.shiftLeft(64));
        assertInvalid("CuInt8T", null);

        assertInvalid("CuShort", null);
        assertInvalid("CuShort", -1);
        assertInvalid("CuShort", 65536);
        assertInvalid("CppuShort", 0x1_0000_0000L);
        assertInvalid("CuInt16T", null);

        assertInvalid("CuInt", null);
        assertInvalid("CuInt", -1L);
        assertInvalid("CuInt", 0x1_0000_0000L);
        assertInvalid("CppuInt", BigInteger.ONE.shiftLeft(64));
        assertInvalid("CppChar32T", null);

        assertInvalid("CuLong8", null);
        assertInvalid("CuLong8", BigInteger.valueOf(-1));
        assertInvalid("CppuLongLong", BigInteger.ONE.shiftLeft(64));
    }

    @Test
    public void unsignedDecimalConversionIsBoundedBeforeTruncation()
    {
        BigDecimal hugeExponent = new BigDecimal("1E+1000000000");
        assertEncoded("CuChar", new BigDecimal("255.9"), ByteOrder.BIG_ENDIAN, new byte[]{(byte) 0xFF});
        assertEncoded("CuChar", new BigDecimal("-0.5"), ByteOrder.BIG_ENDIAN, new byte[]{0});
        assertEncoded("CuInt", new BigDecimal("4294967295.9"), ByteOrder.BIG_ENDIAN,
                      ByteBuffer.allocate(Integer.BYTES).putInt(-1).array());
        assertEncoded("CuLong8", new BigDecimal("18446744073709551615.9"), ByteOrder.BIG_ENDIAN,
                      ByteBuffer.allocate(Long.BYTES).putLong(-1L).array());
        assertInvalid("CuChar", new BigDecimal("-1.0"));
        assertInvalid("CuChar", hugeExponent);
        assertInvalid("CuInt", hugeExponent);
        assertInvalid("CuLong8", hugeExponent);
    }

    @Test
    public void numericWritersAcceptTextAndCheckUnsignedBoundariesBeforeWriting()
    {
        ByteOrder order = ByteOrder.LITTLE_ENDIAN;
        assertEncoded("CLong8", "42", order, ByteBuffer.allocate(Long.BYTES).order(order).putLong(42).array());
        assertEncoded("CFloat", "1.5", order, ByteBuffer.allocate(Float.BYTES).order(order).putFloat(1.5F).array());
        assertEncoded("CDouble", "1.5", order, ByteBuffer.allocate(Double.BYTES).order(order).putDouble(1.5).array());
        assertEncoded("CuChar", "255.9", order, new byte[]{(byte) 0xFF});
        assertEncoded("CuChar", BigInteger.valueOf(255), order, new byte[]{(byte) 0xFF});
        assertEncoded("CuLong8", 42L, order, ByteBuffer.allocate(Long.BYTES).order(order).putLong(42).array());

        assertInvalid("CuChar", BigInteger.valueOf(-1));
        assertEncoded("CuChar", "", order, new byte[]{0});
        assertInvalid("CuLong8", null);
        assertInvalid("CuLong8", new BigDecimal("-1.0"));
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
            TooLessBytesException error = assertThrows(TooLessBytesException.class,
                    () -> BasicTypeResolver.valueReaderFor(BasicTypeResolver.resolve("CInt"))
                            .read(view, ByteOrder.BIG_ENDIAN));
            assertEquals(Integer.BYTES, error.getExpectLength());
            assertEquals(Integer.BYTES, error.getProvideLength());
            assertEquals(0, view.readerIndex());
        }
        finally {
            backing.release();
        }
    }

    @Test
    public void unsigned32And64BitHandlersPreserveMaximumValues()
    {
        BigInteger maxUnsigned64 = BigInteger.ONE.shiftLeft(64).subtract(BigInteger.ONE);
        for (ByteOrder byteOrder : List.of(ByteOrder.BIG_ENDIAN, ByteOrder.LITTLE_ENDIAN)) {
            for (String name : List.of("CuChar", "CppChar8T", "CppuChar", "CuInt8T")) {
                assertRoundTrip(name, (short) 0, byteOrder, new byte[]{0});
                assertRoundTrip(name, (short) 0xFF, byteOrder, new byte[]{(byte) 0xFF});
            }
            for (String name : List.of("CuShort", "CuInt16T", "CppuShort")) {
                assertRoundTrip(name, 0, byteOrder,
                                ByteBuffer.allocate(Short.BYTES).order(byteOrder).putShort((short) 0).array());
                assertRoundTrip(name, 0xFFFF, byteOrder,
                                ByteBuffer.allocate(Short.BYTES).order(byteOrder).putShort((short) -1).array());
            }
            for (String name : List.of("CuInt", "CuLong4", "CuInt32T", "CppuInt", "CppuLong4", "CppChar32T"))
                assertRoundTrip(name, 0xFFFF_FFFFL, byteOrder,
                                ByteBuffer.allocate(Integer.BYTES).order(byteOrder).putInt(-1).array());

            byte[] maxBytes = ByteBuffer.allocate(Long.BYTES).order(byteOrder).putLong(-1L).array();
            for (String name : List.of("CuLong8", "CuLongLong", "CuInt64T", "CppuLong8", "CppuLongLong"))
                assertRoundTrip(name, maxUnsigned64, byteOrder, maxBytes);

            assertRoundTrip("CppBool", true, byteOrder, new byte[]{1});
            ByteBuf nonZeroBoolean = Unpooled.wrappedBuffer(new byte[]{(byte) 0x80});
            try {
                assertEquals(Boolean.TRUE, BasicTypeResolver.valueReaderFor(BasicTypeResolver.resolve("CppBool"))
                        .read(nonZeroBoolean, byteOrder));
            }
            finally {
                nonZeroBoolean.release();
            }

            for (char value : new char[]{0, '\uD800', Character.MAX_VALUE})
                assertRoundTrip("CppChar16T", value, byteOrder,
                                ByteBuffer.allocate(Character.BYTES).order(byteOrder).putChar(value).array());
        }
    }

    private static void assertRoundTrip(String typeName, Object value, ByteOrder byteOrder, byte[] expectedBytes)
    {
        Class<? extends Basic<?>> basicClass = BasicTypeResolver.resolve(typeName);
        ByteBuf output = Unpooled.buffer(expectedBytes.length);
        ByteBuf input = Unpooled.wrappedBuffer(expectedBytes);
        try {
            BasicTypeResolver.valueWriterFor(basicClass).write(output, byteOrder, value);
            assertArrayEquals(typeName + " " + byteOrder, expectedBytes, readableBytes(output));
            assertEquals(value, BasicTypeResolver.valueReaderFor(basicClass).read(input, byteOrder));
        }
        finally {
            output.release();
            input.release();
        }
    }

    private static void assertInvalid(String typeName, Object value)
    {
        Class<? extends Basic<?>> basicClass = BasicTypeResolver.resolve(typeName);
        ByteBuf output = Unpooled.buffer();
        try {
            assertThrows(IllegalArgumentException.class,
                         () -> BasicTypeResolver.valueWriterFor(basicClass).write(output, ByteOrder.BIG_ENDIAN, value));
            assertEquals(0, output.writerIndex());
        }
        finally {
            output.release();
        }
    }

    private static void assertEncoded(String typeName, Object value, ByteOrder byteOrder, byte[] expectedBytes)
    {
        Class<? extends Basic<?>> basicClass = BasicTypeResolver.resolve(typeName);
        ByteBuf output = Unpooled.buffer(expectedBytes.length);
        try {
            BasicTypeResolver.valueWriterFor(basicClass).write(output, byteOrder, value);
            assertArrayEquals(typeName, expectedBytes, readableBytes(output));
        }
        finally {
            output.release();
        }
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
