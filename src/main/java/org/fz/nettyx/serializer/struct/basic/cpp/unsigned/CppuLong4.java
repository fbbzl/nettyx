package org.fz.nettyx.serializer.struct.basic.cpp.unsigned;

import io.netty.buffer.ByteBuf;

import java.nio.ByteOrder;

/**
 * this type in Cpp language is unsigned long4
 *
 * @author fengbinbin
 * @version 1.0
 * @since 2023 /12/18 13:30
 */
public class CppuLong4 extends CppuInt {

    public CppuLong4(Long value) {
        super(value);
    }

    public CppuLong4(ByteBuf buf, ByteOrder byteOrder) {
        super(buf, byteOrder);
    }
}
