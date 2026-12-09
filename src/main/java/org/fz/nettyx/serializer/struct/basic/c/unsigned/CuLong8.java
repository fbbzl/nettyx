package org.fz.nettyx.serializer.struct.basic.c.unsigned;

import io.netty.buffer.ByteBuf;
import org.fz.nettyx.exception.TooLessBytesException;
import org.fz.nettyx.serializer.struct.basic.c.CBasic;

import java.math.BigInteger;
import java.nio.ByteOrder;

/**
 * this type in C language is unsigned long8
 *
 * @author fengbinbin
 * @version 1.0
 * @since 2023 /12/18 13:30
 */
public class CuLong8 extends CBasic<BigInteger> {

    public CuLong8(BigInteger value) {
        super(value);
        if (value == null || value.signum() < 0)
            throw new IllegalArgumentException("culong8 value must be non-negative");
    }

    public CuLong8(ByteBuf buf, ByteOrder byteOrder) {
        super(readValue(buf, byteOrder));
    }

    @Override
    public boolean hasSigned() {
        return false;
    }

    @Override
    public int size() { return 8; }

    // Keep the concrete BigInteger return type in the wrapper's public API.
    @Override
    public BigInteger value() {
        return value;
    }

    public void write(ByteBuf writingBuf, ByteOrder byteOrder) {
        BigInteger currentValue = value();
        if (currentValue == null || currentValue.signum() < 0 || currentValue.bitLength() > Long.SIZE)
            throw new IllegalArgumentException("culong8 value out of range [0, 2^64-1]: " + currentValue);
        long rawBits = currentValue.longValue();
        if (byteOrder == ByteOrder.LITTLE_ENDIAN) writingBuf.writeLongLE(rawBits);
        else                                      writingBuf.writeLong(rawBits);
    }

    @Override
    protected BigInteger read(ByteBuf readingBuf, ByteOrder byteOrder) {
        return readValue(readingBuf, byteOrder);
    }

    private static BigInteger readValue(ByteBuf readingBuf, ByteOrder byteOrder) {
        int readableBytes = readingBuf.readableBytes();
        if (readableBytes < Long.BYTES) throw new TooLessBytesException(Long.BYTES, readableBytes);
        long rawBits = byteOrder == ByteOrder.LITTLE_ENDIAN
                       ? readingBuf.readLongLE()
                       : readingBuf.readLong();
        BigInteger value = BigInteger.valueOf(rawBits & Long.MAX_VALUE);
        return rawBits < 0 ? value.setBit(Long.SIZE - 1) : value;
    }

    @Override
    public String toString() {
        return String.valueOf(value());
    }

}
