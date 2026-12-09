package org.fz.nettyx.serializer.schema.type;


import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import org.fz.nettyx.serializer.schema.SchemaContext.SchemaTypeRegister;
import org.junit.Test;

import java.math.BigDecimal;
import java.nio.ByteOrder;
import java.util.Optional;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;

public class SchemaScalarTypeCoercionTest
{
    @Test
    public void builtInWritersRejectValuesOutsideTheirJavaTypes()
    {
        assertWrongType("int8_t", 1);
        assertWrongType("uint8_t", 1);
        assertWrongType("char8_t", "1");
        assertWrongType("int16_t", 1);
        assertWrongType("uint16_t", 1L);
        assertWrongType("int32_t", " 1,234.5 ");
        assertWrongType("int32_t", new byte[]{1, 2, 3, 4});
        assertWrongType("uint32_t", BigDecimal.ONE);
        assertWrongType("char32_t", 1);
        assertWrongType("int64_t", Optional.of(1L));
        assertWrongType("uint64_t", 1L);
        assertWrongType("float", 1.0D);
        assertWrongType("double", "Infinity d");
        assertWrongType("bool", "true");
        assertWrongType("char16_t", "A");
    }

    private static void assertWrongType(String typeName, Object value)
    {
        SchemaScalarType type = SchemaTypeRegister.resolve(typeName);
        ByteBuf buffer = Unpooled.buffer();
        try {
            buffer.writeByte(42);
            assertThrows(typeName, ClassCastException.class, () -> type.write(buffer, ByteOrder.BIG_ENDIAN, value));
            assertEquals(1, buffer.writerIndex());
            assertEquals(42, buffer.getByte(0));
        }
        finally {
            buffer.release();
        }
    }

}
