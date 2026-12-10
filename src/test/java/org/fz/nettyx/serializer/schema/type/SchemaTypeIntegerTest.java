package org.fz.nettyx.serializer.schema.type;


import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import org.fz.nettyx.serializer.schema.SchemaContext.SchemaTypeRegister;
import org.fz.nettyx.exception.TooLessBytesException;
import org.junit.Test;

import java.math.BigInteger;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.List;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertThrows;

public class SchemaTypeIntegerTest
{
    private static final int[] VALUES = {Integer.MIN_VALUE, -1, 0, 0x12345678, Integer.MAX_VALUE};

    @Test
    public void int32UsesExpectedWireEncodingInBothByteOrders()
    {
        SchemaType type = SchemaTypeRegister.resolve("int32_t");
        for (ByteOrder byteOrder : List.of(ByteOrder.BIG_ENDIAN, ByteOrder.LITTLE_ENDIAN)) {
            for (int value : VALUES) {
                ByteBuf buffer = Unpooled.buffer(Integer.BYTES);
                try {
                    type.write(buffer, byteOrder, value);

                    byte[] expected = ByteBuffer.allocate(Integer.BYTES).order(byteOrder).putInt(value).array();
                    byte[] actual = new byte[Integer.BYTES];
                    buffer.getBytes(buffer.readerIndex(), actual);
                    assertArrayEquals(byteOrder + " " + value, expected, actual);
                    assertEquals(byteOrder + " " + value, value, type.read(buffer, byteOrder));
                }
                finally {
                    buffer.release();
                }
            }
        }
    }

    @Test
    public void integerFactoryPreservesStandardBuiltInTypes()
    {
        for (int width : new int[]{1, 2, 4, 8}) {
            assertSame(SchemaTypeRegister.resolve("int" + width * Byte.SIZE + "_t"), BasicSchemaType.integer(width, true));
            assertSame(SchemaTypeRegister.resolve("uint" + width * Byte.SIZE + "_t"), BasicSchemaType.integer(width, false));
        }
        assertThrows(IllegalArgumentException.class, () -> BasicSchemaType.integer(0, true));
        assertThrows(IllegalArgumentException.class, () -> BasicSchemaType.integer(9, false));
        assertThrows(UnsupportedOperationException.class,
                     () -> SchemaTypeRegister.builtInTypes().put("custom", BasicSchemaType.INT8));
    }

    @Test
    public void nonstandardIntegerWidthsPreserveValueTypeRangeAndWireOrder()
    {
        for (int width : new int[]{3, 5, 6, 7}) {
            for (boolean signed : new boolean[]{false, true}) {
                int bits = width * Byte.SIZE;
                long minimum = signed ? -(1L << (bits - 1)) : 0;
                long maximum = (1L << (signed ? bits - 1 : bits)) - 1;
                SchemaType type = BasicSchemaType.integer(width, signed);
                for (ByteOrder order : List.of(ByteOrder.BIG_ENDIAN, ByteOrder.LITTLE_ENDIAN)) {
                    for (long value : new long[]{minimum, 0, 0x123456, maximum}) {
                        assertIntegerEncoding(type, order, value);
                    }
                    ByteBuf buffer = Unpooled.buffer();
                    try {
                        assertThrows(IllegalArgumentException.class,
                                     () -> type.write(buffer, order, integerValue(width, minimum - 1)));
                        assertThrows(IllegalArgumentException.class,
                                     () -> type.write(buffer, order, integerValue(width, maximum + 1)));
                        assertThrows(ClassCastException.class,
                                     () -> type.write(buffer, order, BigInteger.ZERO));
                        assertEquals(0, buffer.writerIndex());
                        buffer.writeZero(width - 1);
                        assertThrows(TooLessBytesException.class, () -> type.read(buffer, order));
                        assertEquals(0, buffer.readerIndex());
                    }
                    finally {
                        buffer.release();
                    }
                }
            }
        }
    }

    @Test
    public void nonstandardIntegerWriteFailuresPreserveBufferContentsAndIndexes()
    {
        for (int width : new int[]{3, 5, 6, 7}) {
            for (boolean signed : new boolean[]{false, true}) {
                int bits = width * Byte.SIZE;
                long minimum = signed ? -(1L << (bits - 1)) : 0;
                long maximum = (1L << (signed ? bits - 1 : bits)) - 1;
                SchemaType type = BasicSchemaType.integer(width, signed);
                for (ByteOrder order : List.of(ByteOrder.BIG_ENDIAN, ByteOrder.LITTLE_ENDIAN)) {
                    ByteBuf buffer = Unpooled.buffer(width + 1, width + 1);
                    try {
                        buffer.writeZero(buffer.capacity()).setIndex(1, 2);
                        buffer.setByte(0, 0x5A).setByte(1, 0x6B);
                        byte[] initial = new byte[buffer.capacity()];
                        buffer.getBytes(0, initial);
                        assertThrows(ClassCastException.class, () -> type.write(buffer, order, BigInteger.ZERO));
                        assertThrows(IllegalArgumentException.class,
                                     () -> type.write(buffer, order, integerValue(width, minimum - 1)));
                        assertThrows(IllegalArgumentException.class,
                                     () -> type.write(buffer, order, integerValue(width, maximum + 1)));
                        assertThrows(IndexOutOfBoundsException.class,
                                     () -> type.write(buffer, order, integerValue(width, maximum)));
                        assertEquals(1, buffer.readerIndex());
                        assertEquals(2, buffer.writerIndex());
                        byte[] actual = new byte[buffer.capacity()];
                        buffer.getBytes(0, actual);
                        assertArrayEquals(initial, actual);
                    }
                    finally {
                        buffer.release();
                    }
                }
            }
        }
    }

    @Test
    public void nonstandardIntegerWritesExpandBuffersAndPreserveExistingBytes()
    {
        for (int width : new int[]{3, 5, 6, 7}) {
            for (boolean signed : new boolean[]{false, true}) {
                SchemaType type = BasicSchemaType.integer(width, signed);
                Object value = integerValue(width, signed ? -0x123456 : 0x123456);
                for (ByteOrder order : List.of(ByteOrder.BIG_ENDIAN, ByteOrder.LITTLE_ENDIAN)) {
                    ByteBuf buffer = Unpooled.buffer(2, width + 2);
                    try {
                        buffer.writeByte(0x5A).writeByte(0x6B).readerIndex(1);
                        type.write(buffer, order, value);
                        assertEquals(1, buffer.readerIndex());
                        assertEquals(width + 2, buffer.writerIndex());
                        assertEquals(0x5A, buffer.getUnsignedByte(0));
                        assertEquals(0x6B, buffer.getUnsignedByte(1));
                        buffer.readerIndex(2);
                        assertEquals(value, type.read(buffer, order));
                    }
                    finally {
                        buffer.release();
                    }
                }
            }
        }
    }

    private static void assertIntegerEncoding(SchemaType type, ByteOrder order, long value)
    {
        ByteBuf buffer = Unpooled.buffer();
        try {
            Object expected = integerValue(type.width(), value);
            type.write(buffer, order, expected);
            byte[] full = BigInteger.valueOf(value).toByteArray();
            byte[] expectedBytes = new byte[type.width()];
            for (int i = 0; i < expectedBytes.length; i++) {
                int index = full.length - expectedBytes.length + i;
                expectedBytes[i] = index < 0 ? (byte) (value < 0 ? -1 : 0) : full[index];
            }
            if (order == ByteOrder.LITTLE_ENDIAN) {
                for (int i = 0; i < expectedBytes.length / 2; i++) {
                    byte first = expectedBytes[i];
                    expectedBytes[i] = expectedBytes[expectedBytes.length - i - 1];
                    expectedBytes[expectedBytes.length - i - 1] = first;
                }
            }
            byte[] actual = new byte[type.width()];
            buffer.getBytes(0, actual);
            assertArrayEquals(expectedBytes, actual);
            assertEquals(expected, type.read(buffer, order));
            assertEquals(type.width(), buffer.readerIndex());
        }
        finally {
            buffer.release();
        }
    }

    private static Object integerValue(int width, long value)
    {
        if (width < Integer.BYTES) return (int) value;
        return value;
    }
}
