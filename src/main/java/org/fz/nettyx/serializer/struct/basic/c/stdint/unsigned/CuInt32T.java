package org.fz.nettyx.serializer.struct.basic.c.stdint.unsigned;

import io.netty.buffer.ByteBuf;
import org.fz.nettyx.serializer.struct.basic.c.unsigned.CuInt;

import java.nio.ByteOrder;

/**
 * this type in C language is unit32_t
 *
 * @author fengbinbin
 * @version 1.0
 * @since 2023/12/15 14:38
 */
public class CuInt32T extends CuInt {

    public CuInt32T(Long value) {
        super(value);
    }

    public CuInt32T(ByteBuf buf, ByteOrder byteOrder) {
        super(buf, byteOrder);
    }
}
