package org.fz.nettyx.serializer.schema.type;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import org.junit.Test;

import java.nio.ByteOrder;
import java.util.Locale;
import java.util.Optional;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;

public class SchemaScalarTypeCoercionTest
{
    @Test
    public void numericCoercionsPreserveTheWireValue()
    {
        Locale previous = Locale.getDefault(Locale.Category.FORMAT);
        try {
            Locale.setDefault(Locale.Category.FORMAT, Locale.US);
            assertEquals(1234, writeAndRead("int32_t", " 1,234.5 "));
            assertEquals(67305985, writeAndRead("int32_t", new byte[] {1, 2, 3, 4}));
            assertEquals(100L, writeAndRead("int64_t", Optional.of("1e2")));
            assertEquals(Double.POSITIVE_INFINITY, writeAndRead("double", "Infinity d"));
            assertEquals((short) 0, writeAndRead("uint8_t", " "));
            assertEquals((short) 255, writeAndRead("uint8_t", "255.9"));
        }
        finally {
            Locale.setDefault(Locale.Category.FORMAT, previous);
        }
    }

    @Test
    public void booleanWriterRejectsNonBooleanValuesWithoutWritingBytes()
    {
        SchemaScalarType type = SchemaScalarType.resolve("bool");
        ByteBuf buffer = Unpooled.buffer();
        try {
            assertThrows(ClassCastException.class, () -> type.write(buffer, ByteOrder.BIG_ENDIAN, "true"));
            assertThrows(ClassCastException.class, () -> type.write(buffer, ByteOrder.BIG_ENDIAN, " YES "));
            assertThrows(ClassCastException.class, () -> type.write(buffer, ByteOrder.BIG_ENDIAN, 2));
            Optional<Boolean> optionalTrue = Optional.of(true);
            assertThrows(ClassCastException.class, () -> type.write(buffer, ByteOrder.BIG_ENDIAN, optionalTrue));
            assertEquals(0, buffer.writerIndex());
        }
        finally {
            buffer.release();
        }
    }

    @Test
    public void characterCoercionPreservesTheWireValue()
    {
        assertEquals(' ', writeAndRead("char16_t", " a"));
        assertEquals((char) 1, writeAndRead("char16_t", true));
    }

    @Test
    public void invalidSignedInputFailsWithoutWritingBytes()
    {
        SchemaScalarType type = SchemaScalarType.resolve("int32_t");
        ByteBuf buffer = Unpooled.buffer();
        try {
            buffer.writeByte(42);
            assertThrows(NullPointerException.class, () -> type.write(buffer, ByteOrder.BIG_ENDIAN, "1e2"));
            assertThrows(NullPointerException.class, () -> type.write(buffer, ByteOrder.BIG_ENDIAN, new byte[] {1, 2, 3}));
            assertEquals(1, buffer.writerIndex());
            assertEquals(42, buffer.getByte(0));
        }
        finally {
            buffer.release();
        }
    }

    private static Object writeAndRead(String typeName, Object value)
    {
        SchemaScalarType type = SchemaScalarType.resolve(typeName);
        ByteBuf buffer = Unpooled.buffer(type.width());
        try {
            type.write(buffer, ByteOrder.LITTLE_ENDIAN, value);
            return type.read(buffer, ByteOrder.LITTLE_ENDIAN);
        }
        finally {
            buffer.release();
        }
    }
}