package org.fz.nettyx.util;

import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;

import java.util.Arrays;
import java.util.Objects;

/**
 * A mutable sequence of bits. Each bit must be either 0 or 1.
 *
 * @author fengbinbin
 * @version 1.0
 * @since 2023 /12/31 21:01
 */

@RequiredArgsConstructor(access = AccessLevel.PRIVATE)
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class Bins {

    private static final byte[] digits = {0, 1};

    byte[] binaries;

    public static Bins fromByte(int value)
    {
        return new Bins(toBins(value, 8));
    }

    public static Bins fromShort(int value)
    {
        return new Bins(toBins(value, 16));
    }

    public static Bins fromChar(int value)
    {
        return new Bins(toBins(value, 16));
    }

    public static Bins fromInt(int value)
    {
        return new Bins(toBins(value, 32));
    }

    public static Bins fromLong(long value)
    {
        return new Bins(toBins(value));
    }

    private static byte[] toBins(int value, int digest)
    {
        if (digest < 32 && (value >> digest) != 0)
            throw new IllegalArgumentException("value exceeds " + digest + " bits");
        byte[] buf     = new byte[digest];
        int    charPos = digest;
        int    radix   = 2;
        int    mask    = radix - 1;
        do {
            buf[--charPos] = digits[value & mask];
            value >>>= 1;
        } while (value != 0);

        return buf;
    }

    private static byte[] toBins(long value)
    {
        byte[] buf     = new byte[64];
        int    charPos = 64;
        int    radix   = 2;
        int    mask    = radix - 1;
        do {
            buf[--charPos] = digits[(int) (value & mask)];
            value >>>= 1;
        } while (value != 0);

        return buf;
    }

    private static String toString(byte[] bins)
    {
        StringBuilder bitsStr = new StringBuilder();
        for (byte bin : bins) {
            bitsStr.append(bin);
        }
        return bitsStr.toString();
    }

    private static int toInt(byte[] bins)
    {
        int result = 0;
        for (byte bin : bins) {
            result = (result << 1) | (bin & 0xff);
        }
        return result;
    }

    private static long toLong(byte[] bins)
    {
        long result = 0;
        for (byte bin : bins) {
            result = (result << 1) | (bin & 0xff);
        }

        return result;
    }

    @Override
    public String toString()
    {
        return toString(binaries);
    }

    /**
     * Returns a copy of the bits in most-significant-first order.
     */
    public byte[] getBinaries()
    {
        return binaries.clone();
    }

    public int length()
    {
        return binaries.length;
    }

    public byte get(int index)
    {
        checkIndex(index);
        return binaries[binaries.length - 1 - index];
    }

    public byte getByte(int startIndex, int length)
    {
        return (byte) toInt(copyBits(startIndex, length));
    }

    public short getShort(int startIndex, int length)
    {
        return (short) toInt(copyBits(startIndex, length));
    }

    public int getInt(int startIndex, int length)
    {
        return toInt(copyBits(startIndex, length));
    }

    public long getLong(int startIndex, int length)
    {
        return toLong(copyBits(startIndex, length));
    }

    private byte[] copyBits(int startIndex, int length)
    {
        checkRange(startIndex, length);

        byte[] copy = new byte[length];
        for (int i = 0; i < length; i++) {
            copy[i] = get(startIndex + length - 1 - i);
        }
        return copy;
    }

    public void set(int index, int value)
    {
        checkIndex(index);
        binaries[binaries.length - 1 - index] = checkedBit(value);
    }

    public void set(int index, byte value)
    {
        set(index, (int) value);
    }

    private static byte checkedBit(int value)
    {
        if (value != 0 && value != 1)
            throw new IllegalArgumentException("bit must be 0 or 1: " + value);
        return (byte) value;
    }

    private void checkIndex(int index)
    {
        if (index < 0 || index >= binaries.length)
            throw new IndexOutOfBoundsException("index [" + index + "], length [" + binaries.length + "]");
    }

    private void checkRange(int startIndex, int length)
    {
        if (startIndex < 0 || length < 0 || startIndex > binaries.length - length)
            throw new IndexOutOfBoundsException(
                    "startIndex [" + startIndex + "], length [" + length + "], this length [" + binaries.length + "]");
    }

    public void set1(int index)
    {
        this.set(index, (byte) 1);
    }

    public void set1(int startIndex, int length)
    {
        fillBits(startIndex, length, (byte) 1);
    }

    public void set0(int index)
    {
        this.set(index, (byte) 0);
    }

    public void set0(int startIndex, int length)
    {
        fillBits(startIndex, length, (byte) 0);
    }

    private void fillBits(int startIndex, int length, byte bit)
    {
        checkRange(startIndex, length);
        int end = binaries.length - startIndex;
        Arrays.fill(binaries, end - length, end, bit);
    }

    public void replace(int startIndex, int... bins)
    {
        checkRange(startIndex, bins.length);
        byte[] replacement = new byte[bins.length];
        int targetIndex = replacement.length;
        for (int bin : bins) replacement[--targetIndex] = checkedBit(bin);
        System.arraycopy(replacement, 0, binaries, binaries.length - startIndex - replacement.length, replacement.length);
    }

    public void replace(int startIndex, byte... bins)
    {
        checkRange(startIndex, bins.length);
        byte[] replacement = new byte[bins.length];
        int targetIndex = replacement.length;
        for (byte bin : bins) replacement[--targetIndex] = checkedBit(bin);
        System.arraycopy(replacement, 0, binaries, binaries.length - startIndex - replacement.length, replacement.length);
    }

    public void replace(int startIndex, Bins bins)
    {
        Objects.requireNonNull(bins, "bins");
        checkRange(startIndex, bins.length());
        for (int k = 0; k < bins.length(); k++) {
            this.set(startIndex + k, bins.get(k));
        }
    }

}
