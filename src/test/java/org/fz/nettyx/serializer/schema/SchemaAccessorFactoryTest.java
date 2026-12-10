package org.fz.nettyx.serializer.schema;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.ByteBufUtil;
import io.netty.buffer.Unpooled;
import org.fz.nettyx.exception.SerializeException;
import org.fz.nettyx.serializer.schema.SchemaDefinition.SchemaField;
import org.fz.nettyx.serializer.schema.SchemaContext.SchemaTypeRegister;
import org.fz.nettyx.serializer.schema.type.BasicSchemaType;
import org.fz.nettyx.serializer.schema.type.SchemaType;
import org.junit.Test;

import java.lang.invoke.MethodHandles;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.AbstractMap;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.IntStream;

import static org.junit.Assert.*;

public class SchemaAccessorFactoryTest
{
    private static final SchemaContext CONTEXT = SchemaContext.load("configured/benchmark-schema-struct.xml");
    private static final SchemaSerializer SERIALIZER = CONTEXT.serializer("comparison.Small");

    @Test
    public void specializedAndGenericWritersMatchAcrossOrders()
    {
        SchemaField pointField = SchemaField.schemaField("point", "Point");
        SchemaDefinition point = schema("Point", ByteOrder.BIG_ENDIAN, List.of(scalar("x", "int32_t"), scalar("y", "int32_t")));
        pointField.resolveSchema(point.fqName(), point);
        List<SchemaField> fields = List.of(
                scalar("byte", "int8_t"), scalar("short", "int16_t"), scalar("int", "int32_t"),
                scalar("long", "int64_t"), scalar("float", "float"), scalar("double", "double"),
                scalar("bool", "bool"), SchemaField.charField("text", 3, StandardCharsets.UTF_8),
                SchemaField.bytesField("bytes", 3), pointField);

        Map<String, Object> wrappers = Map.of(
                "byte", (byte) -2, "short", (short) 0x1234, "int", 0x12345678, "long", 0x123456789ABCDEF0L,
                "float", Float.intBitsToFloat(0x7FC01000), "double", Double.longBitsToDouble(0x7FF8000000100000L),
                "bool", true, "text", "你a", "bytes", new byte[]{1, 2, 3, 4}, "point", Map.of("x", 8, "y", 9));
        for (ByteOrder order : List.of(ByteOrder.BIG_ENDIAN, ByteOrder.LITTLE_ENDIAN)) {
            SchemaDefinition root = schema("Root", order, fields);
            SchemaAccessor generated = SchemaAccessorFactory.create(root);
            assertNotNull(generated);
            assertBytesMatch(root, generated, wrappers);
            assertBytesMatch(root, generated, Map.of());
            assertBytesMatch(root, generated, mapWithLookup(key -> null));
        }
    }

    @Test
    public void generatedAndGenericWritersRejectMismatchedScalarTypes()
    {
        SchemaField field = scalar("number", "int16_t");
        ByteOrder order = ByteOrder.LITTLE_ENDIAN;
        SchemaAccessor accessor = SchemaAccessorFactory.create(schema("Number", order, List.of(field)));
        Map<String, Object> values = Map.of("number", 1);
        ByteBuf output = Unpooled.buffer();
        try {
            assertThrows(ClassCastException.class, () -> accessor.write(SERIALIZER, values, output));
            assertThrows(ClassCastException.class, () -> SERIALIZER.writeField(field, 1, order, output));
            assertEquals(0, output.writerIndex());
        }
        finally {
            output.release();
        }
    }

    @Test
    public void generatedWriterPassesTheExactSchemaKeysToIdentityMaps()
    {
        SchemaDefinition schema = SERIALIZER.getSchema();
        SchemaDefinition point = CONTEXT.require("comparison.Point");
        Map<String, Object> values = new IdentityHashMap<>();
        Map<String, Object> child = new IdentityHashMap<>();
        values.put(schema.fieldName(0), 0x12345678);
        values.put(schema.fieldName(6), child);
        child.put(point.fieldName(0), 0x76543210);
        child.put(new String(point.fieldName(1)), 42);

        ByteBuf output = Unpooled.buffer();
        try {
            SERIALIZER.doSerialize(values, output);
            assertEquals(0x12345678, output.getIntLE(0));
            assertEquals(0x76543210, output.getIntLE(output.writerIndex() - Integer.BYTES * 2));
            assertEquals(0, output.getIntLE(output.writerIndex() - Integer.BYTES));
        }
        finally {
            output.release();
        }
    }

    @Test
    public void lookupsObserveEarlierWritesAndStopWhenTheNextWriteFails()
    {
        ByteBuf output = Unpooled.buffer(4, 4);
        List<String> calls = new ArrayList<>();
        Map<String, Object> values = mapWithLookup(key -> {
            calls.add(key + ":" + output.writerIndex());
            return switch (key) {
                case "id" -> 0x12345678;
                case "timestamp" -> 1L;
                default -> throw new AssertionError(key);
            };
        });

        try {
            assertThrows(IndexOutOfBoundsException.class, () -> SERIALIZER.doSerialize(values, output));
            assertEquals(List.of("id:0", "timestamp:4"), calls);
            assertEquals(Integer.BYTES, output.writerIndex());
            assertEquals(0x12345678, output.getIntLE(0));
        }
        finally {
            output.release();
        }
    }

    @Test
    public void nestedLookupFailureLeavesThePartialFrameAndPropagatesTheSameError()
    {
        ByteBuf output = Unpooled.buffer();
        List<String> calls = new ArrayList<>();
        IllegalStateException failure = new IllegalStateException("map lookup failed");
        Map<String, Object> child = mapWithLookup(key -> {
            calls.add("child." + key + ":" + output.writerIndex());
            if ("x".equals(key)) return 0x12345678;
            throw failure;
        });
        Map<String, Object> root = mapWithLookup(key -> {
            calls.add(key + ":" + output.writerIndex());
            return "point".equals(key) ? child : null;
        });

        try {
            assertSame(failure, assertThrows(IllegalStateException.class, () -> SERIALIZER.doSerialize(root, output)));
            assertEquals(List.of("id:0", "timestamp:4", "temperature:12", "active:20",
                                 "name:21", "payload:37", "point:69", "child.x:69", "child.y:73"), calls);
            assertEquals(73, output.writerIndex());
            assertEquals(0x12345678, output.getIntLE(69));
        }
        finally {
            output.release();
        }
    }

    @Test
    public void nullMapWritesDefaultsAndNullBufferFailsAtTheFirstWrite()
    {
        ByteBuf output = Unpooled.buffer();
        try {
            SERIALIZER.doSerialize(null, output);
            assertArrayEquals(new byte[77], ByteBufUtil.getBytes(output));
        }
        finally {
            output.release();
        }
        List<String> calls = new ArrayList<>();
        Map<String, Object> values = mapWithLookup(key -> {
            calls.add(key);
            return 1;
        });
        assertThrows(NullPointerException.class, () -> SERIALIZER.doSerialize(values, null));
        assertEquals(List.of("id"), calls);
    }

    @Test
    public void generatedAccessorHandlesArraysAndCustomScalarsInNestedLayouts()
    {
        SchemaType custom = BasicSchemaType.withCheckedReader(
                1, (buffer, order) -> buffer.readByte(),
                (buffer, order, value) -> buffer.writeByte(((Number) value).intValue()));
        SchemaField child = SchemaField.schemaField("child", "Child");
        SchemaField array = SchemaField.scalarArray("samples", SchemaTypeRegister.resolve("int16_t"), 2, false);
        SchemaDefinition inner = schema("Child", ByteOrder.LITTLE_ENDIAN, List.of(SchemaField.scalarField("value", custom), array));
        child.resolveSchema(inner.fqName(), inner);

        SchemaDefinition root = schema("Root", ByteOrder.BIG_ENDIAN, List.of(scalar("id", "int32_t"), child));
        ByteBuf output = Unpooled.buffer();
        try {
            SchemaAccessor accessor = SchemaAccessorFactory.create(root);
            accessor.write(SERIALIZER,
                    Map.of("id", 0x12345678, "child", Map.of("value", 0x7A, "samples", List.of((short) 0x3412, (short) 0x7856))), output);
            assertArrayEquals(new byte[]{0x12, 0x34, 0x56, 0x78, 0x7A, 0x12, 0x34, 0x56, 0x78}, ByteBufUtil.getBytes(output));
            assertEquals(Map.of("id", 0x12345678, "child",
                                Map.of("value", (byte) 0x7A, "samples", List.of((short) 0x3412, (short) 0x7856))),
                         SERIALIZER.readSchema(root, accessor, output));
            assertFalse(output.isReadable());
        }
        finally {
            output.release();
        }
    }

    @Test
    public void generatedWriterWritesMoreThan64ExpandedFields()
    {
        List<SchemaField> fields = IntStream.range(0, 64).mapToObj(i -> scalar("f" + i, "int32_t")).toList();
        SchemaDefinition child = schema("Child", ByteOrder.BIG_ENDIAN, fields);
        SchemaField first = SchemaField.schemaField("first", "Child");
        SchemaField second = SchemaField.schemaField("second", "Child");
        first.resolveSchema(child.fqName(), child);
        second.resolveSchema(child.fqName(), child);
        SchemaDefinition root = schema("Root", ByteOrder.BIG_ENDIAN, List.of(first, second));

        ByteBuf output = Unpooled.buffer();
        try {
            SchemaAccessorFactory.create(root).write(SERIALIZER,
                    Map.of("first", Map.of("f63", 1), "second", Map.of("f0", 2)), output);
            assertEquals(128 * Integer.BYTES, output.readableBytes());
            assertEquals(1, output.getInt(63 * Integer.BYTES));
            assertEquals(2, output.getInt(64 * Integer.BYTES));
        }
        finally {
            output.release();
        }
    }

    @Test
    public void generatedAccessorHandlesWideLayoutsInFieldOrder()
    {
        int count = 6000;
        List<SchemaField> fields = IntStream.range(0, count).mapToObj(i -> scalar("f" + i, "int32_t")).toList();
        SchemaDefinition root = schema("Wide", ByteOrder.BIG_ENDIAN, fields);
        int[] next = { 0 };
        Map<String, Object> values = mapWithLookup(key -> {
            int index = next[0]++;
            assertEquals("f" + index, key);
            return index + 1;
        });

        ByteBuf output = Unpooled.buffer();
        try {
            SchemaAccessor accessor = SchemaAccessorFactory.create(root);
            accessor.write(SERIALIZER, values, output);
            assertEquals(count * Integer.BYTES, output.readableBytes());
            for (int i = 0; i < count; i++) assertEquals(i + 1, output.getInt(i * Integer.BYTES));

            Map<String, Object> decoded = SERIALIZER.readSchema(root, accessor, output);
            assertEquals(count, decoded.size());
            for (int i = 0; i < count; i++) assertEquals(i + 1, decoded.get("f" + i));
            assertFalse(output.isReadable());
        }
        finally {
            output.release();
        }
    }

    @Test
    public void aLookupWithoutClassDefinitionAccessThrows()
    {
        SchemaDefinition root = SERIALIZER.getSchema();
        MethodHandles.Lookup lookup = MethodHandles.publicLookup();
        SerializeException failure = assertThrows(SerializeException.class,
                () -> SchemaAccessorFactory.create(root, lookup));
        assertTrue(failure.getMessage().contains(root.fqName()));
        assertTrue(failure.getCause() instanceof IllegalAccessException);
    }

    private static void assertBytesMatch(SchemaDefinition schema, SchemaAccessor generated, Map<String, Object> values)
    {
        ByteBuf generic = Unpooled.buffer();
        ByteBuf specialized = Unpooled.buffer();
        try {
            generic.writeByte(0x55);
            specialized.writeByte(0x55);
            for (SchemaField field : schema.fields())
                SERIALIZER.writeField(field, values.get(field.name()), schema.byteOrder(), generic);
            generated.write(SERIALIZER, values, specialized);
            assertArrayEquals(ByteBufUtil.getBytes(generic), ByteBufUtil.getBytes(specialized));
        }
        finally {
            specialized.release();
            generic.release();
        }
    }

    private static SchemaDefinition schema(String name, ByteOrder order, List<SchemaField> fields)
    {
        return new SchemaDefinition("encoder-test", name, order, fields);
    }

    private static SchemaField scalar(String name, String type)
    {
        return SchemaField.scalarField(name, SchemaTypeRegister.resolve(type));
    }

    private static Map<String, Object> mapWithLookup(Function<String, Object> lookup)
    {
        return new AbstractMap<>() {
            @Override
            public Object get(Object key)
            {
                return lookup.apply((String) key);
            }

            @Override
            public Set<Entry<String, Object>> entrySet()
            {
                throw new AssertionError("only get is allowed");
            }
        };
    }
}
