package org.fz.nettyx.serializer.struct.basic.cpp.unsigned;

import io.netty.buffer.ByteBuf;

import java.math.BigInteger;
import java.nio.ByteOrder;

/**
 * this type in Cpp language is unsigned longlong
 *
 * @author fengbinbin
 * @version 1.0
 * @since 2023 /12/18 13:30
 */
public class CppuLongLong extends CppuLong8 {

    public CppuLongLong(BigInteger value) {
        super(value);
    }

    public CppuLongLong(ByteBuf buf, ByteOrder byteOrder) {
        super(buf, byteOrder);
    }

}
