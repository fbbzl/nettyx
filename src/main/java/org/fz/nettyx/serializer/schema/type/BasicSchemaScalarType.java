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
public final class BasicSchemaScalarType implements SchemaScalarType
{
    private static final BigInteger MAX_UNSIGNED_LONG  = BigInteger.ONE.shiftLeft(Long.SIZE).subtract(BigInteger.ONE);

    public static final BasicSchemaScalarType INT8 = checkedType(
            Byte.BYTES, (buf, order) -> buf.readByte(), (buf, order, value) -> buf.writeByte((Byte) value));

    public static final SchemaScalarType UINT8 = checkedType(
            Byte.BYTES, (buf, order) -> buf.readUnsignedByte(),
            (buf, order, value) -> buf.writeByte(unsignedBits((Short) value, 0xFF, "unsigned byte")));

    public static final BasicSchemaScalarType INT16 = checkedType(
            Short.BYTES, (buf, order) -> order == ByteOrder.LITTLE_ENDIAN ? buf.readShortLE() : buf.readShort(),
            (buf, order, value) -> writeShort(buf, order, (Short) value));

    public static final SchemaScalarType UINT16 = checkedType(
            Short.BYTES, (buf, order) -> order == ByteOrder.LITTLE_ENDIAN ? buf.readUnsignedShortLE() : buf.readUnsignedShort(),
            (buf, order, value) -> writeShort(buf, order, unsignedBits((Integer) value, 0xFFFF, "unsigned short")));

    public static final BasicSchemaScalarType INT32 = checkedType(
            Integer.BYTES, (buf, order) -> order == ByteOrder.LITTLE_ENDIAN ? buf.readIntLE() : buf.readInt(),
            (buf, order, value) -> writeInt(buf, order, (Integer) value));

    public static final SchemaScalarType UINT32 = checkedType(
            Integer.BYTES, (buf, order) -> order == ByteOrder.LITTLE_ENDIAN ? buf.readUnsignedIntLE() : buf.readUnsignedInt(),
            (buf, order, value) -> writeInt(buf, order, unsignedBits((Long) value, 0xFFFF_FFFFL, "unsigned int")));

    public static final BasicSchemaScalarType INT64 = checkedType(
            Long.BYTES, (buf, order) -> order == ByteOrder.LITTLE_ENDIAN ? buf.readLongLE() : buf.readLong(),
            (buf, order, value) -> writeLong(buf, order, (Long) value));

    // The unsigned 64-bit reader distinguishes short input from an invalid buffer index.
    public static final SchemaScalarType UINT64 = new BasicSchemaScalarType(
            Long.BYTES, BasicSchemaScalarType::readUnsignedLong,
            (buf, order, value) -> writeLong(buf, order, unsignedLongBits((BigInteger) value)));

    public static final BasicSchemaScalarType FLOAT = checkedType(
            Float.BYTES, (buf, order) -> order == ByteOrder.LITTLE_ENDIAN ? buf.readFloatLE() : buf.readFloat(),
            (buf, order, value) -> writeFloat(buf, order, (Float) value));

    public static final BasicSchemaScalarType DOUBLE = checkedType(
            Double.BYTES, (buf, order) -> order == ByteOrder.LITTLE_ENDIAN ? buf.readDoubleLE() : buf.readDouble(),
            (buf, order, value) -> writeDouble(buf, order, (Double) value));

    public static final BasicSchemaScalarType BOOL = checkedType(
            Byte.BYTES, (buf, order) -> buf.readBoolean(), (buf, order, value) -> buf.writeBoolean((Boolean) value));

    public static final SchemaScalarType CHAR16 = checkedType(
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

    public static SchemaScalarType withCheckedReader(int width, Reader reader, Writer writer)
    {
        return checkedType(width, reader, writer);
    }

    private static BasicSchemaScalarType checkedType(int width, Reader reader, Writer writer)
    {
        return new BasicSchemaScalarType(width, checkedReader(width, reader), writer);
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
