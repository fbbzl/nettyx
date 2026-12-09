package org.fz.nettyx.serializer.struct.basic.c.stdint.signed;

import io.netty.buffer.ByteBuf;
import org.fz.nettyx.serializer.struct.basic.c.signed.CLong8;

import java.nio.ByteOrder;

/**
 * this type in C language is int64_t
 *
 * @author fengbinbin
 * @version 1.0
 * @since 2023/12/15 14:38
 */
public class CInt64T extends CLong8 {

    public CInt64T(Long value) {
        super(value);
    }

    public CInt64T(ByteBuf buf, ByteOrder byteOrder) {
        super(buf, byteOrder);
    }
}
