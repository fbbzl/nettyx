package org.fz.nettyx.serializer.schema;

import io.netty.buffer.ByteBuf;

import java.util.Map;

/**
 * Generated read and write operations for a schema layout.
 *
 * @author fengbinbin
 * @version 1.0
 * @since 2026-12-08
 */
interface SchemaAccessor
{
    void read(SchemaSerializer serializer, ByteBuf buffer, Object[] values, int offset);

    void write(SchemaSerializer serializer, Map<String, Object> values, ByteBuf buffer);
}
