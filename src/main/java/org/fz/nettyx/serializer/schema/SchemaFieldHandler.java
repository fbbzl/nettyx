package org.fz.nettyx.serializer.schema;

import io.netty.buffer.ByteBuf;
import org.fz.nettyx.exception.TooLessBytesException;

import java.nio.charset.Charset;

/**
 * Reads and writes fixed-length string and byte array fields.
 *
 * @author fengbinbin
 * @version 1.0
 * @since 2026-12-08
 */
final class SchemaFieldHandler
{
    private SchemaFieldHandler() {}

    static String readCharString(int length, Charset charset, ByteBuf byteBuf)
    {
        if (byteBuf.readableBytes() < length)
            throw new TooLessBytesException(length, byteBuf.readableBytes());

        int readerIndex = byteBuf.readerIndex();
        String value = byteBuf.toString(readerIndex, length, charset);
        byteBuf.skipBytes(length);
        return value;
    }

    static byte[] readBytes(int length, ByteBuf byteBuf)
    {
        if (byteBuf.readableBytes() < length)
            throw new TooLessBytesException(length, byteBuf.readableBytes());

        byte[] bytes = new byte[length];
        byteBuf.readBytes(bytes);
        return bytes;
    }

    static void writeCharString(int length, String value, Charset charset, ByteBuf writing)
    {
        writeBytes(length, value == null ? null : value.getBytes(charset), writing);
    }

    static void writeBytes(int length, byte[] value, ByteBuf writing)
    {
        if (value == null) {
            writing.writeZero(length);
            return;
        }

        int writeLength = Math.min(value.length, length);
        writing.writeBytes(value, 0, writeLength);
        if (writeLength < length) writing.writeZero(length - writeLength);
    }
}
