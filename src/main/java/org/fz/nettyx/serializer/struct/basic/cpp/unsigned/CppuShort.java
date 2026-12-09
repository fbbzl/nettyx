package org.fz.nettyx.serializer.struct.basic.cpp.unsigned;

import io.netty.buffer.ByteBuf;
import org.fz.nettyx.serializer.struct.basic.c.unsigned.CuShort;

import java.nio.ByteOrder;

/**
 * this type in Cpp language is unsigned short
 *
 * @author fengbinbin
 * @version 1.0
 * @since 2023 /12/15 14:39
 */
public class CppuShort extends CuShort {

    public CppuShort(Integer value) {
        super(value);
    }

    public CppuShort(ByteBuf buf, ByteOrder byteOrder) {
        super(buf, byteOrder);
    }
}
