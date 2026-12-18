package org.fz.nettyx.serializer.schema;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import org.fz.nettyx.exception.SerializeException;
import org.fz.nettyx.exception.TooLessBytesException;
import org.fz.nettyx.serializer.schema.SchemaContext.SchemaTypeRegister;
import org.fz.nettyx.serializer.schema.type.SchemaType;
import org.junit.Test;

import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.AbstractCollection;
import java.util.AbstractMap;
import java.util.Arrays;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.Spliterator;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.junit.Assert.*;

/**
 * Exercises independent results, flexible arrays, direct buffers, and scalar type conversion.
 *
 * @author fengbinbin
 * @version 1.0
 * @since 2026-09-02
 */
public class SchemaSerializerCoverageTest
{

    private static final SchemaContext  CONTEXT = SchemaContext.load(
            "configured/device.xml", "configured/geo.xml");
    private static final SchemaSerializer SERIALIZER = CONTEXT.serializer("device.Device");

    @Test
    public void deserializingAgainKeepsPriorResultsIndependent()
    {
        ByteBuf firstInput = deviceBuffer(1, "first", new byte[]{1, 2});
        ByteBuf secondInput = deviceBuffer(2, "second", new byte[]{3, 4});
        try {
            Map<String, Object> first  = SERIALIZER.doDeserialize(firstInput);
            Map<String, Object> second = SERIALIZER.doDeserialize(secondInput);

            assertNotSame(first, second);
            assertNotSame(first.get("raw"), second.get("raw"));
            assertNotSame(first.get("values"), second.get("values"));
            assertNotSame(first.get("gps"), second.get("gps"));
            assertEquals(List.of("id", "speed", "temperature", "name", "raw", "values", "gps"),
                         List.copyOf(first.keySet()));
            assertEquals(1, first.get("id"));
            assertEquals(2, second.get("id"));
            assertArrayEquals(new byte[]{1, 2}, (byte[]) first.get("raw"));
            assertArrayEquals(new byte[]{3, 4}, (byte[]) second.get("raw"));
            assertEquals(Map.of("longitude", 100, "latitude", 200), first.get("gps"));
        }
        finally {
            firstInput.release();
            secondInput.release();
        }
    }

    @Test
    public void decodedMapExposesReadAndMutableViewsOfTheSameEntries() throws Exception
    {
        Map<String, Object> values;
        ByteBuf input = deviceBuffer(1, "first", new byte[]{1, 2});
        try {
            values = SERIALIZER.doDeserialize(input);
        }
        finally {
            input.release();
        }

        assertEquals(7, values.size());
        assertTrue(values.containsKey("id"));
        assertFalse(values.containsKey(null));
        assertEquals(1, values.get("id"));
        assertNull(values.get("missing"));

        try (var pool = Executors.newFixedThreadPool(2)) {
            var begin = new CountDownLatch(1);
            var entries = pool.submit(() -> {
                begin.await();
                return values.entrySet();
            });
            var keys = pool.submit(() -> {
                begin.await();
                assertEquals(1, values.get("id"));
                return values.keySet();
            });
            begin.countDown();
            var entrySet = entries.get(5, TimeUnit.SECONDS);
            var keySet = keys.get(5, TimeUnit.SECONDS);
            var valueView = values.values();
            assertEquals(List.of("id", "speed", "temperature", "name", "raw", "values", "gps"), List.copyOf(keySet));
            assertTrue(keySet.spliterator().hasCharacteristics(Spliterator.ORDERED));
            assertTrue(valueView.spliterator().hasCharacteristics(Spliterator.ORDERED));
            assertTrue(entrySet.spliterator().hasCharacteristics(Spliterator.ORDERED));

            var iterator = entrySet.iterator();
            var id = iterator.next();
            assertEquals(1, id.setValue(99));
            assertEquals(99, values.get("id"));
            assertTrue(valueView.contains(99));
            iterator.remove();
            assertFalse(keySet.contains("id"));
            assertFalse(values.containsKey("id"));
            assertNull(values.get("id"));
            assertEquals(6, values.size());
            values.put(null, null);
            assertTrue(keySet.contains(null));
            assertTrue(entrySet.contains(new AbstractMap.SimpleEntry<>(null, null)));
            assertEquals(values, new LinkedHashMap<>(values));
            assertEquals(new LinkedHashMap<>(values), values);
        }
    }

    @Test
    public void nullMapSerializesAsZeroFilledFixedLengthBytes()
    {
        ByteBuf writing = Unpooled.buffer();
        try {
            SERIALIZER.doSerialize(null, writing);

            assertEquals(CONTEXT.fixedSizeOf(SERIALIZER.getSchema()), writing.readableBytes());
            byte[] actual = new byte[writing.readableBytes()];
            writing.readBytes(actual);
            assertArrayEquals(new byte[actual.length], actual);
        }
        finally {
            writing.release();
        }
    }

    @Test
    public void flexibleArraysRejectZeroSizedSchemaElements()
    {
        SchemaContext context = SchemaContext.load("configured/device.xml", "configured/geo.xml");
        SchemaDefinition.SchemaField field = SchemaDefinition.SchemaField.schemaArray("empty", "Empty", null, true);
        field.setResolvedSchemaRef("device.Empty");
        SchemaSerializer serializer = context.serializer("device.Device");
        ByteBuf input = Unpooled.buffer().writeByte(1);

        try {
            SerializeException error = assertThrows(SerializeException.class,
                                                     () -> serializer.readField(field, ByteOrder.BIG_ENDIAN, input));
            assertTrue(error.getMessage(), error.getMessage().contains("empty"));
        }
        finally {
            input.release();
        }
    }

    @Test
    public void flexibleArraysViewsDirectBuffersAndArrayInputsFollowTheirContracts()
    {
        Map<String, Object> first = SchemaSerializer.toMap(CONTEXT, "device.Flexible", flexibleBuffer(11, 22, 33));
        Map<String, Object> second = SchemaSerializer.toMap(CONTEXT, "device.Flexible", flexibleBuffer(44));
        assertEquals(List.of(11, 22, 33), first.get("tail"));
        assertEquals(List.of(44), second.get("tail"));

        SchemaView view = CONTEXT.serializer("device.Device")
                                  .view(deviceBuffer(5, "view", new byte[]{9, 10}));
        assertEquals(5, view.getInt("id"));
        SchemaSerializer flexibleSerializer = CONTEXT.serializer("device.Flexible");
        ByteBuf flexible = flexibleBuffer(1);
        ByteBuf shortInput = Unpooled.wrappedBuffer(new byte[1]);
        try {
            assertThrows(SerializeException.class, () -> flexibleSerializer.view(flexible));
            assertThrows(TooLessBytesException.class, () -> SERIALIZER.view(shortInput));
        }
        finally {
            flexible.release();
            shortInput.release();
        }

        ByteBuf direct = Unpooled.directBuffer(4);
        try {
            direct.writeBytes(new byte[]{'o', 'k', 0, 0});
            assertEquals("ok\u0000\u0000", SERIALIZER.readField(
                    SchemaDefinition.SchemaField.charField("text", 4, StandardCharsets.UTF_8), ByteOrder.BIG_ENDIAN, direct));
        }
        finally {
            direct.release();
        }

        SchemaDefinition.SchemaField shortArray = SchemaDefinition.SchemaField.scalarArray("values", SchemaTypeRegister.resolve("int16_t"), 2, false);
        ByteBuf            writing    = Unpooled.buffer();
        try {
            SERIALIZER.writeField(shortArray, new LinkedHashSet<>(List.of((short) 1, (short) 2)), ByteOrder.LITTLE_ENDIAN, writing);
            assertArrayEquals(new byte[]{1, 0, 2, 0}, readableBytes(writing));
            writing.clear();
            SERIALIZER.writeField(shortArray, new short[]{3, 4}, ByteOrder.LITTLE_ENDIAN, writing);
            assertArrayEquals(new byte[]{3, 0, 4, 0}, readableBytes(writing));
            writing.clear();
            assertThrows(SerializeException.class,
                         () -> SERIALIZER.writeField(shortArray, 1, ByteOrder.LITTLE_ENDIAN, writing));
        }
        finally {
            writing.release();
        }
    }

    @Test
    public void structArraysWhoseReferenceIsNotResolvedWriteThroughTheContext()
    {
        SchemaDefinition.SchemaField points = SchemaDefinition.SchemaField.schemaArray("points", "geo.GpsPoint", 2, false);
        points.setResolvedSchemaRef("geo.GpsPoint");
        ByteBuf writing = Unpooled.buffer();
        try {
            SERIALIZER.writeField(points, Arrays.asList(Map.of("longitude", 1, "latitude", 2), null), ByteOrder.BIG_ENDIAN, writing);
            assertArrayEquals(new byte[]{0, 0, 0, 1, 0, 0, 0, 2, 0, 0, 0, 0, 0, 0, 0, 0}, readableBytes(writing));
        }
        finally {
            writing.release();
        }
    }

    @Test
    public void decodedMapHashesAndIgnoresNonStringKeysInBothStorageForms()
    {
        ByteBuf input = deviceBuffer(3, "hash", new byte[]{7, 8});
        Map<String, Object> values;
        try {
            values = SERIALIZER.doDeserialize(input);
        }
        finally {
            input.release();
        }

        assertNull(values.get(42));
        assertFalse(values.containsKey(42));
        int fieldOrderHashCode = values.hashCode();

        assertEquals(new LinkedHashMap<>(values).hashCode(), fieldOrderHashCode);
        assertEquals(3, values.put("id", 30));
        assertNull(values.get(42));
        assertFalse(values.containsKey(42));
        assertEquals(new LinkedHashMap<>(values).hashCode(), values.hashCode());
    }

    @Test
    public void genericCollectionsUseIterators()
    {
        Collection<Short> iteratorOnly = new AbstractCollection<>()
        {
            @Override
            public Iterator<Short> iterator()
            {
                return List.of((short) 5, (short) 6).iterator();
            }

            @Override
            public int size()
            {
                return 2;
            }

            @Override
            public Object[] toArray()
            {
                throw new AssertionError("writeArray must iterate generic collections");
            }
        };
        ByteBuf writing = Unpooled.buffer();
        SERIALIZER.writeField(SchemaDefinition.SchemaField.scalarArray("values", SchemaTypeRegister.resolve("int16_t"), 2, false), iteratorOnly, ByteOrder.LITTLE_ENDIAN, writing);
        assertArrayEquals(new byte[]{5, 0, 6, 0}, readableBytes(writing));
    }

    @Test
    public void sequentialListsAreWrittenWithoutIndexedAccess()
    {
        List<Short> values = new LinkedList<>(List.of((short) 5, (short) 6))
        {
            @Override
            public Short get(int index)
            {
                throw new AssertionError("Sequential lists must be traversed with an iterator");
            }
        };
        SchemaDefinition.SchemaField field = SchemaDefinition.SchemaField.scalarArray("values", SchemaTypeRegister.resolve("int16_t"), 3, false);
        ByteBuf writing = Unpooled.buffer();
        try {
            SERIALIZER.writeField(field, values, ByteOrder.LITTLE_ENDIAN, writing);
            assertArrayEquals(new byte[]{5, 0, 6, 0, 0, 0}, readableBytes(writing));
        }
        finally {
            writing.release();
        }
    }

    @Test
    public void fieldReaderReportsMissingBytes()
    {
        SchemaDefinition.SchemaField bytes = SchemaDefinition.SchemaField.bytesField("bytes", 2);
        SchemaDefinition.SchemaField text = SchemaDefinition.SchemaField.charField("text", 2, StandardCharsets.UTF_8);
        ByteBuf bytesInput = Unpooled.wrappedBuffer(new byte[]{1});
        ByteBuf textInput = Unpooled.wrappedBuffer(new byte[]{1});
        try {
            assertThrows(TooLessBytesException.class,
                         () -> SERIALIZER.readField(bytes, ByteOrder.BIG_ENDIAN, bytesInput));
            assertThrows(TooLessBytesException.class,
                         () -> SERIALIZER.readField(text, ByteOrder.BIG_ENDIAN, textInput));
        }
        finally {
            bytesInput.release();
            textInput.release();
        }
    }

    @Test
    public void scalarReadersReportUnderflowAndDecodeBooleans()
    {
        assertUnderflow(SchemaTypeRegister.resolve("int8_t"));
        assertUnderflow(SchemaTypeRegister.resolve("uint8_t"));
        assertUnderflow(SchemaTypeRegister.resolve("int16_t"));
        assertUnderflow(SchemaTypeRegister.resolve("uint16_t"));
        assertUnderflow(SchemaTypeRegister.resolve("int32_t"));
        assertUnderflow(SchemaTypeRegister.resolve("int64_t"));
        assertUnderflow(SchemaTypeRegister.resolve("float"));
        assertUnderflow(SchemaTypeRegister.resolve("double"));

        SchemaType flag = SchemaTypeRegister.resolve("bool");
        assertEquals(1, flag.width());
        ByteBuf input = Unpooled.wrappedBuffer(new byte[]{1});
        try {
            assertEquals(Boolean.TRUE, flag.read(input, ByteOrder.BIG_ENDIAN));
        }
        finally {
            input.release();
        }
    }

    @Test
    public void resolverRejectsUnknownNamesAndResolvesTypedWriters()
    {
        assertThrows(org.fz.nettyx.exception.TypeJudgmentException.class,
                     () -> SchemaTypeRegister.resolve("does_not_exist"));

        ByteBuf writing = Unpooled.buffer();
        SchemaTypeRegister.resolve("int32_t").write(writing, ByteOrder.BIG_ENDIAN, 42);
        SchemaTypeRegister.resolve("int16_t").write(writing, ByteOrder.LITTLE_ENDIAN, (short) 258);
        assertEquals(42, writing.readInt());
        assertEquals((short) 258, writing.readShortLE());
    }

    private static void assertUnderflow(SchemaType reader)
    {
        assertThrows(TooLessBytesException.class, () -> reader.read(Unpooled.EMPTY_BUFFER, ByteOrder.BIG_ENDIAN));
    }

    private static ByteBuf deviceBuffer(int id, String name, byte[] raw)
    {
        ByteBuf buffer = Unpooled.buffer();
        buffer.writeIntLE(id);
        buffer.writeShortLE(0xAABB);
        buffer.writeDoubleLE(36.6D);
        byte[] nameBytes = name.getBytes(StandardCharsets.UTF_8);
        buffer.writeBytes(nameBytes, 0, Math.min(nameBytes.length, 8));
        buffer.writeZero(8 - Math.min(nameBytes.length, 8));
        buffer.writeBytes(raw);
        buffer.writeShortLE(1);
        buffer.writeShortLE(2);
        buffer.writeShortLE(3);
        buffer.writeInt(100);
        buffer.writeInt(200);
        return buffer;
    }

    private static ByteBuf flexibleBuffer(int... values)
    {
        ByteBuf buffer = Unpooled.buffer();
        buffer.writeByte(0x7F);
        for (int value : values) buffer.writeShort(value);
        return buffer;
    }

    private static byte[] readableBytes(ByteBuf buffer)
    {
        byte[] bytes = new byte[buffer.readableBytes()];
        buffer.getBytes(buffer.readerIndex(), bytes);
        return bytes;
    }
}
