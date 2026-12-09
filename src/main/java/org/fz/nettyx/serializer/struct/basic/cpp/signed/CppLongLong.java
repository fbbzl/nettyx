package org.fz.nettyx.serializer.struct.basic.cpp.signed;

import io.netty.buffer.ByteBuf;

import java.nio.ByteOrder;

/**
 * this type in Cpp language is longlong
 *
 * @author fengbinbin
 * @version 1.0
 * @since 2023/12/27 13:16
 */
public class CppLongLong extends CppLong8 {

    public CppLongLong(Long value) {
        super(value);
    }

    public CppLongLong(ByteBuf buf, ByteOrder byteOrder) {
        super(buf, byteOrder);
    }

}
