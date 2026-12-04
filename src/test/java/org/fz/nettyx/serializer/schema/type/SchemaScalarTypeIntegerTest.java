package org.fz.nettyx.serializer.schema.type;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import org.fz.nettyx.exception.TypeJudgmentException;
import org.fz.nettyx.serializer.schema.Schema;
import org.fz.nettyx.serializer.schema.parser.JsonSchemaParser;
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
        SchemaScalarType type = SchemaScalarType.resolve("int32_t");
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
        assertThrows(TypeJudgmentException.class, () -> SchemaScalarType.resolve(typeName));
        SchemaScalarType type = SchemaScalarType.register(
                typeName, Integer.BYTES,
                (buffer, order) -> (order == ByteOrder.LITTLE_ENDIAN ? buffer.readIntLE() : buffer.readInt()) - 10,
                (buffer, order, value) -> {
                    int wireValue = ((Number) value).intValue() + 10;
                    if (order == ByteOrder.LITTLE_ENDIAN) buffer.writeIntLE(wireValue);
                    else buffer.writeInt(wireValue);
                });
        String config = """
                {"namespace":"custom","structs":[{"name":"Message","endian":"LE","fields":[
                  {"name":"scalar","type":"BiasInt32"},{"name":"array","type":"BiasInt32","array":2}
                ]}]}
                """;
        Schema schema = new JsonSchemaParser().parse(
                "custom.json", new ByteArrayInputStream(config.getBytes(StandardCharsets.UTF_8))).get("custom.Message");
        assertSame(type, schema.fields().get(0).scalarType());
        assertSame(type, schema.fields().get(1).scalarType());
        assertEquals(Integer.BYTES, type.width());

        ByteBuf buffer = Unpooled.buffer(Integer.BYTES);
        try {
            Schema.SchemaField field = schema.fields().get(0);
            field.writeScalar(buffer, ByteOrder.LITTLE_ENDIAN, 7);
            assertEquals(17, buffer.getIntLE(0));
            assertEquals(7, field.readScalar(buffer, ByteOrder.LITTLE_ENDIAN));
        }
        finally {
            buffer.release();
        }
    }

    @Test
    public void customRegistrationCannotReplaceABuiltInOrReserveFieldNames()
    {
        SchemaScalarType intType = SchemaScalarType.resolve("int32_t");
        assertThrows(IllegalArgumentException.class,
                     () -> SchemaScalarType.register("int32_t", Integer.BYTES, intType::read, intType::write));
        assertThrows(IllegalArgumentException.class,
                     () -> SchemaScalarType.register("string", Integer.BYTES, intType::read, intType::write));
        assertThrows(IllegalArgumentException.class,
                     () -> SchemaScalarType.register("bytes", Integer.BYTES, intType::read, intType::write));
        assertThrows(IllegalArgumentException.class,
                     () -> SchemaScalarType.register("ZeroWidth", 0, intType::read, intType::write));
        assertSame(intType, SchemaScalarType.resolve("int32_t"));
    }
}