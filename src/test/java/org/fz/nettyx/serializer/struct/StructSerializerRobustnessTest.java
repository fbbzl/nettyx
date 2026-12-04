package org.fz.nettyx.serializer.struct;

import com.google.common.reflect.TypeToken;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import org.fz.nettyx.codec.model.EmptyStruct;
import org.fz.nettyx.codec.model.ProtectedConstructorStruct;
import org.fz.nettyx.exception.SerializeException;
import org.fz.nettyx.exception.StructDefinitionException;
import org.fz.nettyx.serializer.struct.annotation.Chunk;
import org.fz.nettyx.serializer.struct.annotation.ToCharSequence;
import org.junit.BeforeClass;
import org.junit.Test;

import java.lang.reflect.Field;
import java.lang.reflect.Type;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;

/**
 * Checks buffer ownership, text padding, length validation, and constructor access under serialization edge cases.
 *
 * @author fengbinbin
 * @version 1.0
 * @since 2026-07-11
 */
public class StructSerializerRobustnessTest {

    @BeforeClass
    public static void init()
    {
        new StructContext("org.fz.nettyx.codec.model");
    }

    @Test
    public void serializeFailureDoesNotReleaseCallerBuffer()
    {
        StructSerializer serializer = new StructSerializer(String.class);
        ByteBuf buffer = Unpooled.buffer();
        try {
            assertThrows(RuntimeException.class,
                         () -> serializer.doSerialize("unsupported", buffer));
            assertEquals(1, buffer.refCnt());
        }
        finally {
            buffer.release();
        }
    }

    @Test
    public void unregisteredGenericRootIsRejectedWithoutChangingBuffer()
    {
        Type root = new TypeToken<List<String>>() {}.getType();
        List<String> value = List.of("unsupported");
        ByteBuf buffer = Unpooled.buffer();
        try {
            buffer.writeByte(0x42);
            assertThrows(StructDefinitionException.class, () -> StructSerializer.toStruct(root, buffer));
            assertThrows(StructDefinitionException.class, () -> StructSerializer.toByteBuf(root, value, buffer));

            assertEquals(0, buffer.readerIndex());
            assertEquals(1, buffer.writerIndex());
            assertEquals(0x42, buffer.getUnsignedByte(0));
            assertEquals(1, buffer.refCnt());
        }
        finally {
            buffer.release();
        }
    }

    @Test
    public void fixedLengthStringDropsZeroPadding() throws Exception
    {
        Field field = ValidFields.class.getDeclaredField("text");
        ToCharSequence annotation = field.getAnnotation(ToCharSequence.class);
        ByteBuf buffer = Unpooled.wrappedBuffer(new byte[]{'a', 'b', 'c', 0, 0});

        Object value = new ToCharSequence.ToStringHandler()
                .doRead(null, null, null, null, field.getGenericType(), buffer, annotation);

        assertEquals("abc", value);
    }

    @Test
    public void fixedLengthStringPreservesEmbeddedNullCharacters() throws Exception
    {
        Field field = ValidFields.class.getDeclaredField("text");
        ToCharSequence annotation = field.getAnnotation(ToCharSequence.class);
        ByteBuf buffer = Unpooled.wrappedBuffer(new byte[]{'a', 0, 'b', 0, 0});

        Object value = new ToCharSequence.ToStringHandler()
                .doRead(null, null, null, null, field.getGenericType(), buffer, annotation);

        assertEquals("a\0b", value);
    }

    @Test
    public void flexibleStructArrayRejectsElementsThatConsumeNoBytes()
    {
        ByteBuf buffer = Unpooled.wrappedBuffer(new byte[]{1});
        StructSerializer serializer = new StructSerializer(EmptyStruct.class);

        assertThrows(SerializeException.class,
                     () -> serializer.readStructArray(EmptyStruct.class, buffer, 0, true));
    }

    @Test
    public void negativeAnnotationLengthsAreRejected() throws Exception
    {
        Field chunkField = InvalidFields.class.getDeclaredField("chunk");
        Field textField = InvalidFields.class.getDeclaredField("text");

        var chunkHandler = new Chunk.ChunkHandler();
        var textHandler  = new ToCharSequence.ToStringHandler();
        Chunk chunk = chunkField.getAnnotation(Chunk.class);
        ToCharSequence text = textField.getAnnotation(ToCharSequence.class);

        assertThrows(IllegalArgumentException.class, () -> chunkHandler.doValid(chunk, chunkField));
        assertThrows(IllegalArgumentException.class, () -> textHandler.doValid(text, textField));
    }

    @Test
    public void fixedArrayByteLengthOverflowIsRejected()
    {
        ByteBuf buffer = Unpooled.buffer();
        try {
            StructSerializer serializer = new StructSerializer(EmptyStruct.class);
            assertThrows(SerializeException.class,
                         () -> serializer.writeBasicArray(null, 8, Integer.MAX_VALUE, buffer, false, null));
            assertEquals(0, buffer.writerIndex());
        }
        finally {
            buffer.release();
        }
    }

    @Test
    public void generatedReaderCanCallProtectedNoArgConstructor()
    {
        ProtectedConstructorStruct value = StructSerializer.toStruct(
                ProtectedConstructorStruct.class, Unpooled.EMPTY_BUFFER);
        assertEquals(ProtectedConstructorStruct.class, value.getClass());
    }


    /**
     * Provides a correctly annotated fixed-width text field for testing string serialization.
     *
     * @author fengbinbin
     * @version 1.0
     * @since 2026-07-11
     */
    private static class ValidFields {
        @ToCharSequence(bufferLength = 5)
        String text;
    }

    /**
     * Provides chunk and text fields with negative annotation lengths.
     *
     * @author fengbinbin
     * @version 1.0
     * @since 2026-07-11
     */
    private static class InvalidFields {
        @Chunk(length = -1)
        byte[] chunk;

        @ToCharSequence(bufferLength = -1)
        String text;
    }
}
