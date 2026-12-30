package org.fz.nettyx.serializer.struct.annotation;

import io.netty.buffer.ByteBuf;
import org.fz.erwin.exception.Throws;
import org.fz.nettyx.exception.TooLessBytesException;
import org.fz.nettyx.exception.TypeJudgmentException;
import org.fz.nettyx.serializer.struct.AnnotatedStructFieldHandler;
import org.fz.nettyx.serializer.struct.StructSerializer;
import org.fz.nettyx.serializer.struct.StructContext.StructDefinition.StructField;

import java.lang.annotation.Retention;
import java.lang.annotation.Target;
import java.lang.reflect.Field;
import java.lang.reflect.Type;

import static java.lang.annotation.ElementType.FIELD;
import static java.lang.annotation.RetentionPolicy.RUNTIME;

/**
 * chunk only support for byte[] type field
 * Chunks can be used as placeholders directly, when you don't need to parse certain fields, but have to maintain an offset
 *
 * @author fengbinbin
 * @version 1.0
 * @since 2025/5/11 13:05
 */

@Target(FIELD)
@Retention(RUNTIME)
public @interface Chunk {

    /**
     * the number of bytes that need to be occupied
     */
    int length();

    /**
     * Reads and writes fixed length chunks declared with {@link Chunk}.
     *
     * @author fengbinbin
     * @version 1.0
     * @since 2025-05-11
     */
    class ChunkHandler implements AnnotatedStructFieldHandler<Chunk> {

        @Override
        public boolean isSingleton() {
            return true;
        }

        @Override
        public Object doRead(
                StructSerializer serializer,
                Type             root,
                Object           earlyStruct,
                StructField      field,
                Type             fieldType,
                ByteBuf          reading,
                Chunk            chunk)
        {
            return readChunk(reading, chunk.length());
        }

        @Override
        public void doWrite(
                StructSerializer serializer,
                Type             root,
                Object           struct,
                StructField      field,
                Type             fieldType,
                Object           fieldVal,
                ByteBuf          writing,
                Chunk            chunk)
        {
            writeChunk((byte[]) fieldVal, writing, chunk.length());
        }

        /** Reads a validated chunk length for accessors generated in the model package. */
        public static byte[] readChunk(ByteBuf reading, int length)
        {
            if (reading.readableBytes() < length)
                throw new TooLessBytesException(length, reading.readableBytes());

            byte[] bytes = new byte[length];
            reading.readBytes(bytes);
            return bytes;
        }

        /** Writes a validated chunk length for accessors generated in the model package. */
        public static void writeChunk(byte[] bytes, ByteBuf writing, int length)
        {
            if (bytes == null) {
                writing.writeZero(length);
                return;
            }
            int padding = computePadding(length, bytes.length);
            writing.writeBytes(bytes);
            if (padding > 0) writing.writeZero(padding);
        }

        @Override
        public void doValid(Chunk chunk, Field field) {
            Class<?> fieldType = field.getType();
            Throws.ifFalse(byte[].class.isAssignableFrom(fieldType),
                           () -> new TypeJudgmentException("chunk only support byte[] type field, but got [" + fieldType + "]"));
            Throws.ifTrue(chunk.length() < 0,
                          () -> "chunk length must not be negative, but got [" + chunk.length() + "]");
        }

        private static int computePadding(int chunkLength, int valueLength)
        {
            int padding = chunkLength - valueLength;
            Throws.ifTrue(padding < 0,
                          () -> "chunk buffer length is: [" + chunkLength + "], but got length: [" + valueLength + "]");
            return padding;
        }
    }

}

