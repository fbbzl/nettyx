package org.fz.nettyx.util;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.junit.runners.Parameterized;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.HexFormat;
import java.util.function.Function;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;

/**
 * Checks conversions between numeric values and byte sequences in both byte orders.
 *
 * @author fengbinbin
 * @version 1.0
 * @since 2024
 */
@RunWith(Parameterized.class)
public class EndianKitTest
{

    private static final HexFormat HEX = HexFormat.of();
    private static final BigInteger TWO_TO_64 = BigInteger.ONE.shiftLeft(Long.SIZE);

    private final EndianKit endian;
    private final ByteOrder order;
    private final ByteOrder oppositeOrder;

    @Parameterized.Parameters(name = "{0}")
    public static Object[][] orders()
    {
        return new Object[][]{
                {EndianKit.BE, ByteOrder.BIG_ENDIAN, ByteOrder.LITTLE_ENDIAN},
                {EndianKit.LE, ByteOrder.LITTLE_ENDIAN, ByteOrder.BIG_ENDIAN}
        };
    }

    public EndianKitTest(EndianKit endian, ByteOrder order, ByteOrder oppositeOrder)
    {
        this.endian = endian;
        this.order = order;
        this.oppositeOrder = oppositeOrder;
    }

    @Test
    public void allBytePatternsMatchTheirSignedAndUnsignedValues()
    {
        for (short bits = 0; bits <= 0xff; bits++) {
            byte[] bytes = {(byte) bits};
            assertArrayEquals("signed byte bits " + bits, bytes, endian.fromByteValue((byte) bits));
            assertEquals((byte) bits, endian.toByteValue(bytes));
            assertArrayEquals("unsigned byte bits " + bits, bytes, endian.fromUnsignedByte(bits));
            assertEquals(bits, endian.toUnsignedByte(bytes));
            assertEquals(bits, endian.reverseUnsignedByte(bits));
        }
    }

    @Test
    public void allShortAndCharPatternsMatchByteBuffer()
    {
        ByteBuffer expected = buffer(Short.BYTES);
        byte[] bytes = expected.array();
        ByteBuffer reversed = oppositeOrder(bytes);
        for (int bits = 0; bits <= 0xffff; bits++) {
            short signed = (short) bits;
            expected.putShort(0, signed);
            assertArrayEquals("signed short bits " + bits, bytes, endian.fromShort(signed));
            assertEquals(signed, endian.toShort(bytes));
            assertArrayEquals("unsigned short bits " + bits, bytes, endian.fromUnsignedShort(bits));
            assertEquals(bits, endian.toUnsignedShort(bytes));
            assertArrayEquals("char bits " + bits, bytes, endian.fromChar((char) bits));
            assertEquals((char) bits, endian.toChar(bytes));

            short reversedShort = reversed.getShort(0);
            assertEquals(reversedShort, endian.reverseShort(signed));
            assertEquals(Short.toUnsignedInt(reversedShort), endian.reverseUnsignedShort(bits));
        }
    }

    @Test
    public void intConversionsMatchByteBuffer()
    {
        for (int bits : new int[]{0, -1, Integer.MIN_VALUE, Integer.MAX_VALUE, 0x01234567, 0xfedcba98}) {
            assertIntConversions(bits);
        }
        for (int bit = 0; bit < Integer.SIZE; bit++) {
            assertIntConversions(1 << bit);
            assertIntConversions(~(1 << bit));
        }
    }

    private void assertIntConversions(int bits)
    {
        long unsigned = Integer.toUnsignedLong(bits);
        byte[] bytes = buffer(Integer.BYTES).putInt(bits).array();
        assertArrayEquals(bytes, endian.fromInt(bits));
        assertEquals(bits, endian.toInt(bytes));
        assertArrayEquals(bytes, endian.fromUnsignedInt(unsigned));
        assertEquals(unsigned, endian.toUnsignedInt(bytes));

        int reversed = oppositeOrder(bytes).getInt();
        assertEquals(reversed, endian.reverseInt(bits));
        assertEquals(Integer.toUnsignedLong(reversed), endian.reverseUnsignedInt(unsigned));
    }

    @Test
    public void longConversionsMatchByteBuffer()
    {
        for (long bits : new long[]{0L, -1L, Long.MIN_VALUE, Long.MAX_VALUE, 0x0123456789abcdefL,
                                    0xfedcba9876543210L}) {
            assertLongConversions(bits);
        }
        for (int bit = 0; bit < Long.SIZE; bit++) {
            assertLongConversions(1L << bit);
            assertLongConversions(~(1L << bit));
        }
    }

    private void assertLongConversions(long bits)
    {
        BigInteger unsigned = unsignedLong(bits);
        byte[] bytes = buffer(Long.BYTES).putLong(bits).array();
        assertArrayEquals(bytes, endian.fromLong(bits));
        assertEquals(bits, endian.toLong(bytes));
        assertArrayEquals(bytes, endian.fromUnsignedLong(unsigned));
        assertEquals(unsigned, endian.toUnsignedLong(bytes));

        long reversed = oppositeOrder(bytes).getLong();
        assertEquals(reversed, endian.reverseLong(bits));
        assertEquals(unsignedLong(reversed), endian.reverseUnsignedLong(unsigned));
    }

    @Test
    public void unsignedInputsKeepTheirLowBits()
    {
        for (short value : new short[]{0x01ab, -0x55}) {
            assertArrayEquals(new byte[]{(byte) 0xab}, endian.fromUnsignedByte(value));
            assertEquals(0xab, endian.reverseUnsignedByte(value));
        }

        byte[] shortBytes = buffer(Short.BYTES).putShort((short) 0xfedc).array();
        for (int value : new int[]{0x1fedc, 0xfffffedc}) {
            assertArrayEquals(shortBytes, endian.fromUnsignedShort(value));
            assertEquals(0xdcfe, endian.reverseUnsignedShort(value));
        }

        byte[] intBytes = buffer(Integer.BYTES).putInt(0xfedcba98).array();
        for (long value : new long[]{0x1fedcba98L, 0xfffffffffedcba98L}) {
            assertArrayEquals(intBytes, endian.fromUnsignedInt(value));
            assertEquals(0x98badcfeL, endian.reverseUnsignedInt(value));
        }

        BigInteger lowBits = new BigInteger("fedcba9876543210", 16);
        byte[] longBytes = buffer(Long.BYTES).putLong(0xfedcba9876543210L).array();
        for (BigInteger value : new BigInteger[]{lowBits.add(TWO_TO_64), lowBits.subtract(TWO_TO_64)}) {
            assertArrayEquals(longBytes, endian.fromUnsignedLong(value));
            assertEquals(new BigInteger("1032547698badcfe", 16), endian.reverseUnsignedLong(value));
        }
    }

    @Test
    public void floatConversionsPreserveRawBits()
    {
        // Include signed zero, subnormals, normal values, infinities and quiet NaN payloads.
        int[] patterns = {0, 0x80000000, 0x00000001, 0x807fffff, 0x00800000, 0x7f7fffff, 0xc0490fdb,
                          0x7f800000, 0xff800000, 0x7fc12345, 0xffc12345, 0x4523c1ff};
        for (int bits : patterns) {
            float value = Float.intBitsToFloat(bits);
            byte[] bytes = buffer(Float.BYTES).putInt(bits).array();
            assertArrayEquals(bytes, endian.fromFloat(value));
            assertEquals(bits, Float.floatToRawIntBits(endian.toFloat(bytes)));
            assertEquals(oppositeOrder(bytes).getInt(), Float.floatToRawIntBits(endian.reverseFloat(value)));
        }
    }

    @Test
    public void doubleConversionsPreserveRawBits()
    {
        long[] patterns = {0L, 0x8000000000000000L, 0x0000000000000001L, 0x800fffffffffffffL,
                           0x0010000000000000L, 0x7fefffffffffffffL, 0xc00921fb54442d18L,
                           0x7ff0000000000000L, 0xfff0000000000000L, 0x7ff8123456789abcL,
                           0xfff8123456789abcL, 0xbc9a78563412f8ffL};
        for (long bits : patterns) {
            double value = Double.longBitsToDouble(bits);
            byte[] bytes = buffer(Double.BYTES).putLong(bits).array();
            assertArrayEquals(bytes, endian.fromDouble(value));
            assertEquals(bits, Double.doubleToRawLongBits(endian.toDouble(bytes)));
            assertEquals(oppositeOrder(bytes).getLong(), Double.doubleToRawLongBits(endian.reverseDouble(value)));
        }
    }

    @Test
    public void fromNumberEncodesEachSupportedWrapper()
    {
        assertArrayEquals(new byte[]{(byte) 0x81}, endian.fromNumber((byte) 0x81));
        assertArrayEquals(buffer(Short.BYTES).putShort((short) 0x8123).array(), endian.fromNumber((short) 0x8123));
        assertArrayEquals(buffer(Integer.BYTES).putInt(0x81234567).array(), endian.fromNumber(0x81234567));
        assertArrayEquals(buffer(Long.BYTES).putLong(0x8123456789abcdefL).array(),
                          endian.fromNumber(0x8123456789abcdefL));
        assertArrayEquals(buffer(Float.BYTES).putFloat(-3.25f).array(), endian.fromNumber(-3.25f));
        assertArrayEquals(buffer(Double.BYTES).putDouble(-123.625).array(), endian.fromNumber(-123.625));
    }

    @Test
    public void fromNumberRejectsUnsupportedTypesAndNull()
    {
        assertThrows(UnsupportedOperationException.class, () -> endian.fromNumber(BigInteger.ONE));
        assertThrows(UnsupportedOperationException.class, () -> endian.fromNumber(BigDecimal.ONE, Integer.BYTES));
        assertThrows(UnsupportedOperationException.class, () -> endian.fromNumber(null));
        assertThrows(UnsupportedOperationException.class, () -> endian.fromNumber(null, Integer.BYTES));
    }

    @Test
    public void assignedWidthKeepsLowBytesAndPadsWithZeros()
    {
        int value = 0x89abcdef;
        assertArrayEquals(new byte[0], endian.fromNumber(value, 0));
        assertArrayEquals(wireBytes("cdef", "efcd"), endian.fromNumber(value, 2));
        assertArrayEquals(wireBytes("89abcdef", "efcdab89"), endian.fromNumber(value, 4));
        assertArrayEquals(wireBytes("0000000089abcdef", "efcdab8900000000"), endian.fromNumber(value, 8));
    }

    @Test
    public void assignedWidthRejectsNegativeLength()
    {
        assertThrows(IllegalArgumentException.class, () -> endian.fromNumber(0x12345678, -1));
    }

    @Test
    public void decodersUseOnlyTheRequiredPrefixWithoutChangingInput()
    {
        byte[] original = HEX.parseHex("fedcba987654321055aa");
        byte[] input = original.clone();
        ByteBuffer expected = ByteBuffer.wrap(original).order(order);
        assertEquals(expected.get(0), endian.toByteValue(input));
        assertEquals(Byte.toUnsignedInt(expected.get(0)), endian.toUnsignedByte(input));
        assertEquals(expected.getShort(0), endian.toShort(input));
        assertEquals(Short.toUnsignedInt(expected.getShort(0)), endian.toUnsignedShort(input));
        assertEquals(expected.getChar(0), endian.toChar(input));
        assertEquals(expected.getInt(0), endian.toInt(input));
        assertEquals(Integer.toUnsignedLong(expected.getInt(0)), endian.toUnsignedInt(input));
        assertEquals(expected.getLong(0), endian.toLong(input));
        assertEquals(unsignedLong(expected.getLong(0)), endian.toUnsignedLong(input));
        assertEquals(expected.getInt(0), Float.floatToRawIntBits(endian.toFloat(input)));
        assertEquals(expected.getLong(0), Double.doubleToRawLongBits(endian.toDouble(input)));
        assertArrayEquals(original, input);
    }

    @Test
    public void decodersRejectNullAndArraysShorterThanTheirWidth()
    {
        assertRejectsShortInput(Byte.BYTES, endian::toByteValue);
        assertRejectsShortInput(Byte.BYTES, endian::toUnsignedByte);
        assertRejectsShortInput(Short.BYTES, endian::toShort);
        assertRejectsShortInput(Short.BYTES, endian::toUnsignedShort);
        assertRejectsShortInput(Character.BYTES, endian::toChar);
        assertRejectsShortInput(Integer.BYTES, endian::toInt);
        assertRejectsShortInput(Integer.BYTES, endian::toUnsignedInt);
        assertRejectsShortInput(Long.BYTES, endian::toLong);
        assertRejectsShortInput(Long.BYTES, endian::toUnsignedLong);
        assertRejectsShortInput(Float.BYTES, endian::toFloat);
        assertRejectsShortInput(Double.BYTES, endian::toDouble);
    }

    private static void assertRejectsShortInput(int width, Function<byte[], ?> decode)
    {
        assertThrows(IllegalArgumentException.class, () -> decode.apply(null));
        for (int length = 0; length < width; length++) {
            byte[] input = new byte[length];
            assertThrows(IllegalArgumentException.class, () -> decode.apply(input));
        }
    }

    private ByteBuffer buffer(int width)
    {
        return ByteBuffer.allocate(width).order(order);
    }

    private ByteBuffer oppositeOrder(byte[] bytes)
    {
        return ByteBuffer.wrap(bytes).order(oppositeOrder);
    }

    private byte[] wireBytes(String bigEndian, String littleEndian)
    {
        return HEX.parseHex(endian == EndianKit.BE ? bigEndian : littleEndian);
    }

    private static BigInteger unsignedLong(long bits)
    {
        return new BigInteger(Long.toUnsignedString(bits));
    }
}
