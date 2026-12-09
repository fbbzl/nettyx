package org.fz.nettyx.serializer.struct.basic.c.unsigned;

import io.netty.buffer.ByteBuf;

import java.math.BigInteger;
import java.nio.ByteOrder;

/**
 * this type in C language is unsigned longlong
 *
 * @author fengbinbin
 * @version 1.0
 * @since 2023 /12/18 13:30
 */
public class CuLongLong extends CuLong8 {

    public CuLongLong(BigInteger value) {
        super(value);
    }

    public CuLongLong(ByteBuf buf, ByteOrder byteOrder) {
        super(buf, byteOrder);
    }
}
