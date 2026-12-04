package org.fz.nettyx.serializer.struct.basic.cpp.unsigned;

import io.netty.buffer.ByteBuf;
import org.fz.nettyx.serializer.struct.basic.c.unsigned.CuChar;

import java.nio.ByteOrder;
import java.util.Objects;

/**
 * this type in Cpp language is unsigned char
 *
 * @author fengbinbin
 * @version 1.0
 * @since 2023/12/27 14:07
 */
public class CppuChar extends CuChar {

    public CppuChar(Integer value) {
        super(value);
    }

    public CppuChar(ByteBuf buf, ByteOrder byteOrder) {
        super(buf, byteOrder);
    }

    @Override
    public String toString() {
        return Objects.toString(value, "");
    }

}
