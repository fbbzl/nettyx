package org.fz.nettyx.serializer.schema.type;


import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import org.fz.nettyx.serializer.schema.SchemaContext.SchemaTypeRegister;
import org.fz.nettyx.exception.TypeJudgmentException;
import org.fz.nettyx.serializer.schema.SchemaDefinition;
import org.fz.nettyx.serializer.schema.parser.XmlSchemaParser;
import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertThrows;

public class SchemaScalarTypeIntegerTest
{
    private static final int[] VALUES = {Integer.MIN_VALUE, -1, 0, 0x12345678, Integer.MAX_VALUE};

    @Test
    public void int32UsesExpectedWireEncodingInBothByteOrders()
    {
        SchemaScalarType type = SchemaTypeRegister.resolve("int32_t");
        for (ByteOrder byteOrder : List.of(ByteOrder.BIG_ENDIAN, ByteOrder.LITTLE_ENDIAN)) {
            for (int value : VALUES) {
                ByteBuf buffer = Unpooled.buffer(Integer.BYTES);
                try {
                    type.write(buffer, byteOrder, value);

                    byte[] expected = ByteBuffer.allocate(Integer.BYTES).order(byteOrder).putInt(value).array();
                    byte[] actual = new byte[Integer.BYTES];
                    buffer.getBytes(buffer.readerIndex(), actual);
                    assertArrayEquals(byteOrder + " " + value, expected, actual);
                    assertEquals(byteOrder + " " + value, value, type.read(buffer, byteOrder));
                }
                finally {
                    buffer.release();
                }
            }
        }
    }

    @Test
    public void explicitlyRegisteredCodecIsUsedByConfiguredFields()
    {
        String typeName = "BiasInt32";
        assertThrows(TypeJudgmentException.class, () -> SchemaTypeRegister.resolve(typeName));
        SchemaScalarType zeroWidth = new BiasedInt32(0);
        assertThrows(IllegalArgumentException.class,
                     () -> SchemaTypeRegister.register(typeName, zeroWidth));
        SchemaScalarType type = new BiasedInt32(Integer.BYTES);
        assertSame(type, SchemaTypeRegister.register(typeName, type));
        String config = """
                <structs namespace="custom"><struct name="Message" endian="LE">
                    <BiasInt32 name="scalar"/>
                    <array name="array" array-length="2"><BiasInt32/></array>
                </struct></structs>
                """;
        SchemaDefinition schema = new XmlSchemaParser().parse(
                "custom.xml", new ByteArrayInputStream(config.getBytes(StandardCharsets.UTF_8))).get("custom.Message");
        assertSame(type, schema.fields().get(0).scalarType());
        assertSame(type, schema.fields().get(1).scalarType());
        assertEquals(Integer.BYTES, type.width());

        ByteBuf buffer = Unpooled.buffer(Integer.BYTES);
        try {
            SchemaDefinition.SchemaField field = schema.fields().get(0);
            field.scalarType().write(buffer, ByteOrder.LITTLE_ENDIAN, 7);
            assertEquals(17, buffer.getIntLE(0));
            assertEquals(7, field.scalarType().read(buffer, ByteOrder.LITTLE_ENDIAN));
        }
        finally {
            buffer.release();
        }
    }

    @Test
    public void customRegistrationCannotReplaceABuiltInOrReserveFieldNames()
    {
        SchemaScalarType intType = SchemaTypeRegister.resolve("int32_t");
        assertThrows(IllegalArgumentException.class,
                     () -> SchemaTypeRegister.register("int32_t", Integer.BYTES, intType::read, intType::write));
        for (String reserved : List.of("string", "bytes", "array", "ref", "field")) {
            assertThrows(IllegalArgumentException.class,
                         () -> SchemaTypeRegister.register(reserved, Integer.BYTES, intType::read, intType::write));
            assertThrows(IllegalArgumentException.class, () -> SchemaTypeRegister.register(reserved, intType));
        }
        assertThrows(IllegalArgumentException.class,
                     () -> SchemaTypeRegister.register("ZeroWidth", 0, intType::read, intType::write));
        assertThrows(IllegalArgumentException.class,
                     () -> SchemaTypeRegister.register(" ", Integer.BYTES, intType::read, intType::write));
        assertThrows(IllegalArgumentException.class,
                     () -> SchemaTypeRegister.register(" PaddedInt32", Integer.BYTES, intType::read, intType::write));
        assertSame(intType, SchemaTypeRegister.resolve("int32_t"));
    }

    private record BiasedInt32(int width) implements SchemaScalarType
    {
        @Override
        public Object read(ByteBuf buffer, ByteOrder order)
        {
            return (order == ByteOrder.LITTLE_ENDIAN ? buffer.readIntLE() : buffer.readInt()) - 10;
        }

        @Override
        public void write(ByteBuf buffer, ByteOrder order, Object value)
        {
            int wireValue = ((Number) value).intValue() + 10;
            if (order == ByteOrder.LITTLE_ENDIAN) buffer.writeIntLE(wireValue);
            else buffer.writeInt(wireValue);
        }
    }
}