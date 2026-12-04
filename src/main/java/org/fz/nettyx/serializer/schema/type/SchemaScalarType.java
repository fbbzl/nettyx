package org.fz.nettyx.serializer.schema.type;

import io.netty.buffer.ByteBuf;
import org.fz.nettyx.exception.TooLessBytesException;
import org.fz.nettyx.exception.TypeJudgmentException;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.nio.ByteOrder;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;

/**
 * A fixed-width scalar with a reader and writer that operate on a {@link ByteBuf}.
 */
public final class SchemaScalarType
{
    private static final BigInteger MAX_UNSIGNED_BYTE  = BigInteger.valueOf(0xFF);
    private static final BigInteger MAX_UNSIGNED_SHORT = BigInteger.valueOf(0xFFFF);
    private static final BigInteger MAX_UNSIGNED_INT   = BigInteger.valueOf(0xFFFF_FFFFL);
    private static final BigInteger MAX_UNSIGNED_LONG  = BigInteger.ONE.shiftLeft(Long.SIZE).subtract(BigInteger.ONE);

    private static final BigDecimal MIN_UNSIGNED_DECIMAL_EXCLUSIVE = BigDecimal.valueOf(-1);
    private static final BigDecimal MAX_UNSIGNED_BYTE_EXCLUSIVE    = BigDecimal.valueOf(0x100);
    private static final BigDecimal MAX_UNSIGNED_SHORT_EXCLUSIVE   = BigDecimal.valueOf(0x1_0000);
    private static final BigDecimal MAX_UNSIGNED_INT_EXCLUSIVE     = BigDecimal.valueOf(0x1_0000_0000L);
    private static final BigDecimal MAX_UNSIGNED_LONG_EXCLUSIVE    = new BigDecimal("18446744073709551616");

    private static final Map<String, SchemaScalarType> TYPES = new ConcurrentHashMap<>(64);

    static {
        addBuiltIn(Byte.BYTES, (buf, order) -> buf.readByte(),
                   (buf, order, value) -> buf.writeByte(intValue(value)),
                   "int8_t");

        addBuiltIn(Byte.BYTES, (buf, order) -> buf.readUnsignedByte(),
                   (buf, order, value) -> buf.writeByte((int) unsignedIntegerValue(
                           value, MAX_UNSIGNED_BYTE, MAX_UNSIGNED_BYTE_EXCLUSIVE, "unsigned byte")),
                   "uint8_t", "char8_t");

        addBuiltIn(Short.BYTES,
                   (buf, order) -> order == ByteOrder.LITTLE_ENDIAN ? buf.readShortLE() : buf.readShort(),
                   (buf, order, value) -> writeShort(buf, order, intValue(value)),
                   "int16_t");

        addBuiltIn(Short.BYTES,
                   (buf, order) -> order == ByteOrder.LITTLE_ENDIAN ? buf.readUnsignedShortLE() : buf.readUnsignedShort(),
                   (buf, order, value) -> writeShort(buf, order, (int) unsignedIntegerValue(
                           value, MAX_UNSIGNED_SHORT, MAX_UNSIGNED_SHORT_EXCLUSIVE, "unsigned short")),
                   "uint16_t");

        addBuiltIn(Integer.BYTES,
                   (buf, order) -> order == ByteOrder.LITTLE_ENDIAN ? buf.readIntLE() : buf.readInt(),
                   (buf, order, value) -> writeInt(buf, order, intValue(value)),
                   "int32_t");

        addBuiltIn(Integer.BYTES,
                   (buf, order) -> order == ByteOrder.LITTLE_ENDIAN ? buf.readUnsignedIntLE() : buf.readUnsignedInt(),
                   (buf, order, value) -> writeInt(buf, order, (int) unsignedIntegerValue(
                           value, MAX_UNSIGNED_INT, MAX_UNSIGNED_INT_EXCLUSIVE, "unsigned int")),
                   "uint32_t", "char32_t");

        addBuiltIn(Long.BYTES,
                   (buf, order) -> order == ByteOrder.LITTLE_ENDIAN ? buf.readLongLE() : buf.readLong(),
                   (buf, order, value) -> writeLong(buf, order, longValue(value)),
                   "int64_t");

        // The unsigned 64-bit reader distinguishes short input from an invalid buffer index.
        addAliases(new SchemaScalarType(Long.BYTES, SchemaScalarType::readUnsignedLong,
                                       (buf, order, value) -> writeLong(buf, order, unsignedLongBits(value))),
                   "uint64_t");

        addBuiltIn(Float.BYTES,
                   (buf, order) -> order == ByteOrder.LITTLE_ENDIAN ? buf.readFloatLE() : buf.readFloat(),
                   SchemaScalarType::writeFloat, "float");

        addBuiltIn(Double.BYTES,
                   (buf, order) -> order == ByteOrder.LITTLE_ENDIAN ? buf.readDoubleLE() : buf.readDouble(),
                   SchemaScalarType::writeDouble, "double");

        addBuiltIn(Byte.BYTES, (buf, order) -> buf.readBoolean(),
                   (buf, order, value) -> buf.writeBoolean((Boolean) value), "bool");

        addBuiltIn(Character.BYTES,
                   (buf, order) -> order == ByteOrder.LITTLE_ENDIAN ? (char) buf.readShortLE() : buf.readChar(),
                   SchemaScalarType::writeChar, "char16_t");
    }

    private final int width;
    private final Reader reader;
    private final Writer writer;

    private SchemaScalarType(int width, Reader reader, Writer writer)
    {
        this.width  = width;
        this.reader = reader;
        this.writer = writer;
    }

    /**
     * Resolves a case-sensitive name, such as {@code int64_t}, declared in a schema.
     */
    public static SchemaScalarType resolve(String name)
    {
        SchemaScalarType type = TYPES.get(name);
        if (type == null) throw new TypeJudgmentException("unknown scalar type [" + name + "] in struct config");
        return type;
    }

    /**
     * Registers a new type name for programmatic schemas or configuration loaded after this call.
     * The functions must read and write exactly {@code width} bytes using the supplied byte order.
     * A registered name cannot replace an existing type or the reserved {@code string} and {@code bytes} names.
     */
    public static SchemaScalarType register(String name, int width, Reader reader, Writer writer)
    {
        Objects.requireNonNull(name, "name");
        if (name.isBlank() || !name.equals(name.strip()) || "string".equals(name) || "bytes".equals(name))
            throw new IllegalArgumentException("invalid scalar type name [" + name + "]");
        if (width <= 0) throw new IllegalArgumentException("scalar width must be positive");

        SchemaScalarType type = new SchemaScalarType(
                width, checkedReader(width, Objects.requireNonNull(reader, "reader")), Objects.requireNonNull(writer, "writer"));
        if (TYPES.putIfAbsent(name, type) != null)
            throw new IllegalArgumentException("scalar type [" + name + "] is already registered");
        return type;
    }

    public int width()
    {
        return width;
    }

    public Object read(ByteBuf buffer, ByteOrder order)
    {
        return reader.read(buffer, order);
    }

    public void write(ByteBuf buffer, ByteOrder order, Object value)
    {
        writer.write(buffer, order, value);
    }

    @FunctionalInterface
    public interface Reader
    {
        Object read(ByteBuf buffer, ByteOrder order);
    }

    @FunctionalInterface
    public interface Writer
    {
        void write(ByteBuf buffer, ByteOrder order, Object value);
    }

    private static void addBuiltIn(int width, Reader reader, Writer writer, String... names)
    {
        addAliases(new SchemaScalarType(width, checkedReader(width, reader), writer), names);
    }

    private static void addAliases(SchemaScalarType type, String... names)
    {
        for (String name : names) {
            if (TYPES.putIfAbsent(name, type) != null)
                throw new IllegalStateException("duplicated built-in scalar type name [" + name + "]");
        }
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

    private static void writeFloat(ByteBuf buffer, ByteOrder order, Object value)
    {
        float number = value instanceof Number numeric ? numeric.floatValue() : SchemaScalarValues.convertQuietly(Float.class, value);
        if (order == ByteOrder.LITTLE_ENDIAN) buffer.writeFloatLE(number);
        else buffer.writeFloat(number);
    }

    private static void writeDouble(ByteBuf buffer, ByteOrder order, Object value)
    {
        double number = value instanceof Number numeric ? numeric.doubleValue() : SchemaScalarValues.convertQuietly(Double.class, value);
        if (order == ByteOrder.LITTLE_ENDIAN) buffer.writeDoubleLE(number);
        else buffer.writeDouble(number);
    }

    private static void writeChar(ByteBuf buffer, ByteOrder order, Object value)
    {
        char character = SchemaScalarValues.convert(Character.class, value);
        if (order == ByteOrder.LITTLE_ENDIAN) buffer.writeShortLE((short) character);
        else buffer.writeChar(character);
    }

    private static int intValue(Object value)
    {
        return value instanceof Number number ? number.intValue() : SchemaScalarValues.convertQuietly(Integer.class, value);
    }

    private static long longValue(Object value)
    {
        return value instanceof Number number ? number.longValue() : SchemaScalarValues.convertQuietly(Long.class, value);
    }

    private static long unsignedIntegerValue(Object value, BigInteger maximum, BigDecimal maximumExclusive, String typeName)
    {
        if (value instanceof BigInteger integer) {
            if (integer.signum() < 0 || integer.compareTo(maximum) > 0)
                throw unsignedValueOutOfRange(value, maximum, typeName);
            return integer.longValue();
        }
        if (value instanceof BigDecimal decimal)
            return unsignedDecimalValue(decimal, maximum, maximumExclusive, typeName);
        if (value instanceof CharSequence)
            return unsignedDecimalValue(SchemaScalarValues.convert(BigDecimal.class, value), maximum, maximumExclusive, typeName);

        Long number = value instanceof Number numeric ? numeric.longValue() : SchemaScalarValues.convert(Long.class, value);
        if (number == null || number < 0 || number > maximum.longValue())
            throw unsignedValueOutOfRange(value, maximum, typeName);
        return number;
    }

    private static long unsignedDecimalValue(BigDecimal value, BigInteger maximum, BigDecimal maximumExclusive, String typeName)
    {
        if (!isUnsignedDecimalInRange(value, maximumExclusive))
            throw unsignedValueOutOfRange(value, maximum, typeName);
        return value.longValue();
    }

    private static long unsignedLongBits(Object value)
    {
        if (value instanceof BigInteger integer) {
            if (integer.signum() < 0 || integer.compareTo(MAX_UNSIGNED_LONG) > 0)
                throw unsignedValueOutOfRange(value, MAX_UNSIGNED_LONG, "unsigned long");
            return integer.longValue();
        }

        BigDecimal decimal = switch (value) {
            case BigDecimal number -> number;
            case Number number -> new BigDecimal(number.toString());
            case null, default -> SchemaScalarValues.convert(BigDecimal.class, value);
        };
        if (!isUnsignedDecimalInRange(decimal, MAX_UNSIGNED_LONG_EXCLUSIVE))
            throw unsignedValueOutOfRange(value, MAX_UNSIGNED_LONG, "unsigned long");
        return decimal.longValue();
    }

    private static boolean isUnsignedDecimalInRange(BigDecimal value, BigDecimal maximumExclusive)
    {
        // Keep the historical truncation rule for fractional values between -1 and 0.
        return value != null
               && value.compareTo(MIN_UNSIGNED_DECIMAL_EXCLUSIVE) > 0
               && value.compareTo(maximumExclusive) < 0;
    }

    private static IllegalArgumentException unsignedValueOutOfRange(Object value, BigInteger maximum, String typeName)
    {
        return new IllegalArgumentException(typeName + " value out of range [0, " + maximum + "]: " + value);
    }
}