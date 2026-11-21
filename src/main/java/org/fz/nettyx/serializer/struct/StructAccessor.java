package org.fz.nettyx.serializer.struct;

import io.netty.buffer.ByteBuf;

import java.lang.reflect.Type;

/**
 * Generated constructor, reader and writer for a struct type.
 * @author fengbinbin
 * @version 1.0
 * @since 2022 -01-16 16:39
 */
public interface StructAccessor
{

    Object newInstance();

    Object read(StructSerializer serializer, Type root, Type structType, ByteBuf buf);

    void write(StructSerializer serializer, Type root, Type structType, Object struct, ByteBuf buf);
}
