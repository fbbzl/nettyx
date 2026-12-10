package org.fz.nettyx.serializer.schema.type;

import io.netty.buffer.ByteBuf;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import org.fz.nettyx.exception.TooLessBytesException;

import java.math.BigInteger;
import java.nio.ByteOrder;

/**
 * A fixed-width scalar with a reader and writer that operate on a {@link ByteBuf}.
 * The built-in writers expect the same Java value types as their readers return.
 *
 * @author fengbinbin
 * @version 1.0
 * @since 2026-12-08
 */
@RequiredArgsConstructor(access = AccessLevel.PRIVATE)
public final class BasicSchemaType implements SchemaType
{
    private static final BigInteger MAX_UNSIGNED_LONG  = BigInteger.ONE.shiftLeft(Long.SIZE).subtract(BigInteger.ONE);

    public static final BasicSchemaType INT8 = checkedType(
            Byte.BYTES, (buf, order) -> buf.readByte(), (buf, order, value) -> buf.writeByte((Byte) value));

    public static final SchemaType UINT8 = checkedType(
            Byte.BYTES, (buf, order) -> buf.readUnsignedByte(),
            (buf, order, value) -> buf.writeByte(unsignedBits((Short) value, 0xFF, "unsigned byte")));

    public static final BasicSchemaType INT16 = checkedType(
            Short.BYTES, (buf, order) -> order == ByteOrder.LITTLE_ENDIAN ? buf.readShortLE() : buf.readShort(),
            (buf, order, value) -> writeShort(buf, order, (Short) value));

    public static final SchemaType UINT16 = checkedType(
            Short.BYTES, (buf, order) -> order == ByteOrder.LITTLE_ENDIAN ? buf.readUnsignedShortLE() : buf.readUnsignedShort(),
            (buf, order, value) -> writeShort(buf, order, unsignedBits((Integer) value, 0xFFFF, "unsigned short")));

    public static final BasicSchemaType INT32 = checkedType(
            Integer.BYTES, (buf, order) -> order == ByteOrder.LITTLE_ENDIAN ? buf.readIntLE() : buf.readInt(),
            (buf, order, value) -> writeInt(buf, order, (Integer) value));

    public static final SchemaType UINT32 = checkedType(
            Integer.BYTES, (buf, order) -> order == ByteOrder.LITTLE_ENDIAN ? buf.readUnsignedIntLE() : buf.readUnsignedInt(),
            (buf, order, value) -> writeInt(buf, order, unsignedBits((Long) value, 0xFFFF_FFFFL, "unsigned int")));

    public static final BasicSchemaType INT64 = checkedType(
            Long.BYTES, (buf, order) -> order == ByteOrder.LITTLE_ENDIAN ? buf.readLongLE() : buf.readLong(),
            (buf, order, value) -> writeLong(buf, order, (Long) value));

    // The unsigned 64-bit reader distinguishes short input from an invalid buffer index.
    public static final SchemaType UINT64 = new BasicSchemaType(
            Long.BYTES, BasicSchemaType::readUnsignedLong,
            (buf, order, value) -> writeLong(buf, order, unsignedLongBits((BigInteger) value)));

    public static final BasicSchemaType FLOAT = checkedType(
            Float.BYTES, (buf, order) -> order == ByteOrder.LITTLE_ENDIAN ? buf.readFloatLE() : buf.readFloat(),
            (buf, order, value) -> writeFloat(buf, order, (Float) value));

    public static final BasicSchemaType DOUBLE = checkedType(
            Double.BYTES, (buf, order) -> order == ByteOrder.LITTLE_ENDIAN ? buf.readDoubleLE() : buf.readDouble(),
            (buf, order, value) -> writeDouble(buf, order, (Double) value));

    public static final BasicSchemaType BOOL = checkedType(
            Byte.BYTES, (buf, order) -> buf.readBoolean(), (buf, order, value) -> buf.writeBoolean((Boolean) value));

    public static final SchemaType CHAR16 = checkedType(
            Character.BYTES, (buf, order) -> order == ByteOrder.LITTLE_ENDIAN ? (char) buf.readShortLE() : buf.readChar(),
            (buf, order, value) -> writeChar(buf, order, (Character) value));

    private final int width;
    private final Reader reader;
    private final Writer writer;

    @Override
    public int width()
    {
        return width;
    }

    @Override
    public Object read(ByteBuf buffer, ByteOrder order)
    {
        return reader.read(buffer, order);
    }

    @Override
    public void write(ByteBuf buffer, ByteOrder order, Object value)
    {
        writer.write(buffer, order, value);
    }

    public static SchemaType withCheckedReader(int width, Reader reader, Writer writer)
    {
        return checkedType(width, reader, writer);
    }

    /**
     * Creates an integer of one to eight bytes, reusing built-in types for standard widths.
     * Signed values use Byte, Short, Integer, or Long. Unsigned values use the next
     * Java integer size, with BigInteger for eight bytes. Writers require the reader's Java type.
     */
    public static SchemaType integer(int width, boolean signed)
    {
        if (width < 1 || width > Long.BYTES)
            throw new IllegalArgumentException("integer length must be between 1 and 8 bytes");

        return switch (width) {
            case Byte.BYTES -> signed ? INT8 : UINT8;
            case Short.BYTES -> signed ? INT16 : UINT16;
            case Integer.BYTES -> signed ? INT32 : UINT32;
            case Long.BYTES -> signed ? INT64 : UINT64;
            default -> checkedType(width,
                                   (buffer, order) -> readInteger(buffer, order, width, signed),
                                   (buffer, order, value) -> writeInteger(buffer, order, value, width, signed));
        };
    }

    private static Object readInteger(ByteBuf buffer, ByteOrder order, int width, boolean signed)
    {
        if (buffer.readableBytes() < width) throw new TooLessBytesException(width, buffer.readableBytes());
        long value = 0;
        for (int i = 0; i < width; i++) {
            int shift = (order == ByteOrder.LITTLE_ENDIAN ? i : width - i - 1) * Byte.SIZE;
            value |= (long) buffer.readUnsignedByte() << shift;
        }
        if (signed) {
            int shift = (Long.BYTES - width) * Byte.SIZE;
            value = (value << shift) >> shift;
        }
        if (width < Integer.BYTES) return (int) value;
        return value;
    }

    private static void writeInteger(ByteBuf buffer, ByteOrder order, Object value, int width, boolean signed)
    {
        long number = width < Integer.BYTES ? (Integer) value : (Long) value;
        int bits = width * Byte.SIZE;
        long minimum = signed ? -(1L << (bits - 1)) : 0;
        long maximum = (1L << (signed ? bits - 1 : bits)) - 1;
        if (number < minimum || number > maximum)
            throw new IllegalArgumentException("integer value out of range [" + minimum + ", " + maximum + "]: " + number);

        buffer.ensureWritable(width);
        for (int i = 0; i < width; i++) {
            int shift = (order == ByteOrder.LITTLE_ENDIAN ? i : width - i - 1) * Byte.SIZE;
            buffer.writeByte((int) (number >>> shift));
        }
    }

    private static BasicSchemaType checkedType(int width, Reader reader, Writer writer)
    {
        return new BasicSchemaType(width, checkedReader(width, reader), writer);
    }

    private static Reader checkedReader(int width, Reader reader)
    {
        return (buffer, order) -> {
            try {
                return reader.read(buffer, order);
            }
            catch (IndexOutOfBoundsException error) {
                throw new TooLessBytesException(width, buffer.readableBytes());
            }
        };
    }

    private static BigInteger readUnsignedLong(ByteBuf buffer, ByteOrder order)
    {
        int readableBytes = buffer.readableBytes();
        if (readableBytes < Long.BYTES) throw new TooLessBytesException(Long.BYTES, readableBytes);
        long bits = order == ByteOrder.LITTLE_ENDIAN ? buffer.readLongLE() : buffer.readLong();
        BigInteger value = BigInteger.valueOf(bits & Long.MAX_VALUE);
        return bits < 0 ? value.setBit(Long.SIZE - 1) : value;
    }

    private static void writeShort(ByteBuf buffer, ByteOrder order, int value)
    {
        if (order == ByteOrder.LITTLE_ENDIAN) buffer.writeShortLE(value);
        else buffer.writeShort(value);
    }

    private static void writeInt(ByteBuf buffer, ByteOrder order, int value)
    {
        if (order == ByteOrder.LITTLE_ENDIAN) buffer.writeIntLE(value);
        else buffer.writeInt(value);
    }

    private static void writeLong(ByteBuf buffer, ByteOrder order, long value)
    {
        if (order == ByteOrder.LITTLE_ENDIAN) buffer.writeLongLE(value);
        else buffer.writeLong(value);
    }

    private static void writeFloat(ByteBuf buffer, ByteOrder order, float value)
    {
        if (order == ByteOrder.LITTLE_ENDIAN) buffer.writeFloatLE(value);
        else buffer.writeFloat(value);
    }

    private static void writeDouble(ByteBuf buffer, ByteOrder order, double value)
    {
        if (order == ByteOrder.LITTLE_ENDIAN) buffer.writeDoubleLE(value);
        else buffer.writeDouble(value);
    }

    private static void writeChar(ByteBuf buffer, ByteOrder order, char value)
    {
        if (order == ByteOrder.LITTLE_ENDIAN) buffer.writeShortLE(value);
        else buffer.writeChar(value);
    }

    private static int unsignedBits(long value, long maximum, String typeName)
    {
        if (value < 0 || value > maximum)
            throw unsignedValueOutOfRange(value, maximum, typeName);
        return (int) value;
    }

    private static long unsignedLongBits(BigInteger value)
    {
        if (value.signum() < 0 || value.compareTo(MAX_UNSIGNED_LONG) > 0)
            throw unsignedValueOutOfRange(value, MAX_UNSIGNED_LONG, "unsigned long");
        return value.longValue();
    }

    private static IllegalArgumentException unsignedValueOutOfRange(Number value, Number maximum, String typeName)
    {
        return new IllegalArgumentException(typeName + " value out of range [0, " + maximum + "]: " + value);
    }
}
