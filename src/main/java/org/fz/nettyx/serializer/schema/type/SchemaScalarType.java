package org.fz.nettyx.serializer.schema.type;

import io.netty.buffer.ByteBuf;

import java.nio.ByteOrder;

/**
 * Reads and writes a fixed-width scalar. A schema can share one instance across threads.
 * Implementations, including any callbacks they use, must be safe for concurrent calls
 * on separate buffers. Each successful read or write must advance the corresponding
 * buffer index by exactly {@link #width()} bytes using the supplied byte order.
 *
 * @author fengbinbin
 * @version 1.0
 * @since 2026-12-08
 */
public interface SchemaScalarType
{
    /** Returns the same positive byte width for every value throughout the lifetime of this instance. */
    int width();

    Object read(ByteBuf buffer, ByteOrder order);

    /** Built-in scalars expect the Java value type returned by {@link #read(ByteBuf, ByteOrder)}. */
    void write(ByteBuf buffer, ByteOrder order, Object value);

    /**
     * Reads one scalar value from the buffer using the supplied byte order.
     *
     * @author fengbinbin
     * @version 1.0
     * @since 2026-12-04
     */
    @FunctionalInterface
    interface Reader
    {
        Object read(ByteBuf buffer, ByteOrder order);
    }

    /**
     * Writes one scalar value to the buffer using the supplied byte order.
     *
     * @author fengbinbin
     * @version 1.0
     * @since 2026-12-04
     */
    @FunctionalInterface
    interface Writer
    {
        void write(ByteBuf buffer, ByteOrder order, Object value);
    }
}
