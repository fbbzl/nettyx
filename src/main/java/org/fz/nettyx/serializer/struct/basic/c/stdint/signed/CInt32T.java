package org.fz.nettyx.serializer.struct.basic.c.stdint.signed;

import io.netty.buffer.ByteBuf;
import org.fz.nettyx.serializer.struct.basic.c.signed.CInt;

import java.nio.ByteOrder;

/**
 * this type in C language is int32_t
 *
 * @author fengbinbin
 * @version 1.0
 * @since 2023/12/15 14:38
 */
public class CInt32T extends CInt {

    public CInt32T(Integer value) {
        super(value);
    }

    public CInt32T(ByteBuf buf, ByteOrder byteOrder) {
        super(buf, byteOrder);
    }
}
