package org.fz.nettyx.util;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;

/**
 * Checks numeric conversion, slicing, mutation, and bounds checks for bit sequences.
 *
 * @author fengbinbin
 * @version 1.0
 * @since 2024
 */
public class BinsTest {

    @Test
    public void testFromByte() {
        Bins bins = Bins.fromByte(5);
        // 5 in 8-bit binary: 00000101
        assertEquals(8, bins.length());
        assertEquals(1, bins.get(0));
        assertEquals(0, bins.get(1));
        assertEquals(1, bins.get(2));
        assertEquals(0, bins.get(3));
    }

    @Test
    public void testFromByteZero() {
        Bins bins = Bins.fromByte(0);
        assertEquals(8, bins.length());
        assertEquals("00000000", bins.toString());
    }

    @Test
    public void testFromByteMax() {
        Bins bins = Bins.fromByte(255);
        assertEquals(8, bins.length());
        assertEquals("11111111", bins.toString());
    }

    @Test
    public void testFromShort() {
        Bins bins = Bins.fromShort(3);
        // 3 in 16-bit binary
        assertEquals(16, bins.length());
    }

    @Test
    public void testFromInt() {
        Bins bins = Bins.fromInt(10);
        assertEquals(32, bins.length());
    }

    @Test
    public void testFromLong() {
        Bins bins = Bins.fromLong(1L);
        assertEquals(64, bins.length());
    }

    @Test
    public void testToString() {
        Bins bins = Bins.fromByte(5);
        assertEquals("00000101", bins.toString());
    }

    @Test
    public void testGet() {
        Bins bins = Bins.fromByte(0x0F); // 00001111
        assertEquals(1, bins.get(3));
        assertEquals(1, bins.get(2));
        assertEquals(1, bins.get(1));
        assertEquals(1, bins.get(0));
    }

    @Test
    public void testGetByte() {
        Bins bins = Bins.fromInt(0x12345678);
        // Extract bits by position
        int highByte = bins.getByte(24, 8);
        assertEquals(0x12, highByte & 0xFF);
    }

    @Test
    public void testGetShort() {
        Bins bins = Bins.fromInt(0x12345678);
        int highShort = bins.getShort(16, 16);
        assertEquals(0x1234, highShort & 0xFFFF);
    }

    @Test
    public void testSet1() {
        Bins bins = Bins.fromByte(0);
        bins.set1(0); // Set LSB
        assertEquals(1, bins.get(0));
    }

    @Test
    public void testSet0() {
        Bins bins = Bins.fromByte(0xFF);
        bins.set0(0); // Clear LSB
        assertEquals(0, bins.get(0));
    }

    @Test
    public void testSet1Range() {
        Bins bins = Bins.fromByte(0);
        bins.set1(0, 4); // Set lower 4 bits
        assertEquals(1, bins.get(3));
        assertEquals(1, bins.get(2));
        assertEquals(1, bins.get(1));
        assertEquals(1, bins.get(0));
    }

    @Test
    public void testLength() {
        assertEquals(8, Bins.fromByte(0).length());
        assertEquals(16, Bins.fromShort(0).length());
        assertEquals(32, Bins.fromInt(0).length());
        assertEquals(64, Bins.fromLong(0).length());
    }

    @Test
    public void supportsCharIntLongSlicesAndNegativeLong() {
        assertEquals(16, Bins.fromChar('A').length());
        Bins bins = Bins.fromLong(0x0123456789ABCDEFL);
        assertEquals(0x89ABCDEF, bins.getInt(0, 32));
        assertEquals(0x0123456789ABCDEFL, bins.getLong(0, 64));
        assertEquals(0xFFFF, Bins.fromLong(-1L).getShort(0, 16) & 0xFFFF);
    }

    @Test
    public void supportsAllMutationAndReplacementOverloads() {
        Bins bins = Bins.fromShort(0);
        bins.set(0, 1);
        bins.set(1, (byte) 1);
        bins.set1(2, 2);
        bins.set0(1, 2);
        bins.replace(0, 1, 0, 1);
        bins.replace(3, new byte[]{1, 1});
        bins.replace(5, Bins.fromByte(5));

        assertEquals(1, bins.get(0));
        assertEquals(0, bins.get(1));
        assertEquals(1, bins.get(2));
        assertEquals(1, bins.get(3));
        assertEquals(1, bins.get(4));
        assertEquals(1, bins.get(5));
        assertEquals(0, bins.get(6));
        assertEquals(1, bins.get(7));
    }

    @Test
    public void rejectsInvalidBitsBeforeChangingTheSequence() {
        Bins bins = Bins.fromByte(1);

        assertThrows(IllegalArgumentException.class, () -> bins.set(0, 256));
        assertThrows(IllegalArgumentException.class, () -> bins.set(0, (byte) -1));
        assertThrows(IllegalArgumentException.class, () -> bins.replace(0, 0, 2));
        assertThrows(IllegalArgumentException.class, () -> bins.replace(0, new byte[]{0, 2}));
        assertEquals(1, bins.getByte(0, 8));
    }

    @Test
    public void changingTheReturnedArrayDoesNotChangeTheBits() {
        Bins bins = Bins.fromByte(1);

        byte[] bits = bins.getBinaries();
        assertEquals(1, bits[7]);
        bits[7] = 2;

        assertEquals(1, bins.get(0));
        assertEquals(1, bins.getByte(0, 8));
        assertEquals("00000001", bins.toString());
    }

    @Test
    public void rejectsOverflowAndInvalidRanges() {
        assertThrows(IllegalArgumentException.class, () -> Bins.fromByte(256));
        assertThrows(IllegalArgumentException.class, () -> Bins.fromShort(65536));
        Bins bins = Bins.fromByte(0);
        assertThrows(IndexOutOfBoundsException.class, () -> bins.get(-1));
        assertThrows(IndexOutOfBoundsException.class, () -> bins.get(8));
        assertThrows(IndexOutOfBoundsException.class, () -> bins.getInt(-1, 1));
        assertThrows(IndexOutOfBoundsException.class, () -> bins.getInt(0, -1));
        assertThrows(IndexOutOfBoundsException.class, () -> bins.getInt(7, 2));
        assertThrows(NullPointerException.class, () -> bins.replace(0, (Bins) null));
        Bins replacement = Bins.fromByte(0);
        assertThrows(IndexOutOfBoundsException.class, () -> bins.replace(-1, replacement));
        assertThrows(IndexOutOfBoundsException.class, () -> bins.replace(1, replacement));
    }

    @Test
    public void rejectsOverflowingMutationRangesBeforeChangingBits() {
        Bins zeros = Bins.fromByte(0);
        assertThrows(IndexOutOfBoundsException.class, () -> zeros.set1(Integer.MAX_VALUE, 1));
        assertThrows(IndexOutOfBoundsException.class, () -> zeros.replace(Integer.MAX_VALUE, 1));
        assertThrows(IndexOutOfBoundsException.class, () -> zeros.set1(7, 2));
        assertThrows(IndexOutOfBoundsException.class, () -> zeros.replace(7, 1, 1));
        assertThrows(IndexOutOfBoundsException.class, () -> zeros.replace(7, new byte[]{1, 1}));
        assertEquals("00000000", zeros.toString());

        Bins ones = Bins.fromByte(255);
        assertThrows(IndexOutOfBoundsException.class, () -> ones.set0(Integer.MAX_VALUE, 1));
        assertEquals("11111111", ones.toString());
    }
}
