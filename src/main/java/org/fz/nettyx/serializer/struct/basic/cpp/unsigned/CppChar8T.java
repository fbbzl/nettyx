package org.fz.nettyx.serializer.struct.basic.cpp.unsigned;

import io.netty.buffer.ByteBuf;
import org.fz.nettyx.serializer.struct.basic.c.unsigned.CuChar;

import java.nio.ByteOrder;

/**
 * this type in Cpp language is char8_t
 *
 * @author fengbinbin
 * @version 1.0
 * @since 2023/12/27 13:12
 */
public class CppChar8T extends CuChar {

    public CppChar8T(Integer value) {
        super(value);
    }

    public CppChar8T(ByteBuf buf, ByteOrder byteOrder) {
        super(buf, byteOrder);
    }

}
