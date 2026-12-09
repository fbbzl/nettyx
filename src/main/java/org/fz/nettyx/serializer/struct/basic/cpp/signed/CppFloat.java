package org.fz.nettyx.serializer.struct.basic.cpp.signed;

import io.netty.buffer.ByteBuf;
import org.fz.nettyx.serializer.struct.basic.c.signed.CFloat;

import java.nio.ByteOrder;

/**
 * this type in Cpp language is double
 *
 * @author fengbinbin
 * @version 1.0
 * @since 2023/12/27 13:13
 */
public class CppFloat extends CFloat {

    public CppFloat(Float value) {
        super(value);
    }

    public CppFloat(ByteBuf buf, ByteOrder byteOrder) {
        super(buf, byteOrder);
    }

}
