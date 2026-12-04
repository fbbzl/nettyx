package org.fz.nettyx.serializer.struct.basic.cpp.signed;

import io.netty.buffer.ByteBuf;
import org.fz.nettyx.serializer.struct.basic.c.signed.CInt;

import java.nio.ByteOrder;

/**
 * this type in Cpp language is int
 *
 * @author fengbinbin
 * @version 1.0
 * @since 2023/12/27 13:14
 */
public class CppInt extends CInt {

    public CppInt(Integer value) {
        super(value);
    }

    public CppInt(ByteBuf buf, ByteOrder byteOrder) {
        super(buf, byteOrder);
    }

}
