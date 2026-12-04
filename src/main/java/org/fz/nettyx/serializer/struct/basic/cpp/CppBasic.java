package org.fz.nettyx.serializer.struct.basic.cpp;

import io.netty.buffer.ByteBuf;
import org.fz.nettyx.serializer.struct.basic.c.CBasic;

import java.nio.ByteOrder;

/**
 * The type Cpp basic.
 *
 * @author fengbinbin
 * @version 1.0
 * @since 2023 /12/15 16:04
 */
public abstract class CppBasic<V extends Comparable<V>> extends CBasic<V> {

    protected CppBasic(V value) {
        super(value);
    }

    protected CppBasic(ByteBuf buf, ByteOrder byteOrder) {
        super(buf, byteOrder);
    }

}
