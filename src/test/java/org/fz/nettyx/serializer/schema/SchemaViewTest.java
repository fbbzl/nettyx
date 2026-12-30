package org.fz.nettyx.serializer.schema;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import org.fz.nettyx.exception.SerializeException;
import org.fz.nettyx.exception.TooLessBytesException;
import org.fz.nettyx.serializer.schema.SchemaContext.SchemaTypeRegister;
import org.fz.nettyx.serializer.schema.type.BasicSchemaType;
import org.fz.nettyx.serializer.schema.type.SchemaType;
import org.junit.Test;

import java.lang.reflect.Method;
import java.lang.reflect.Constructor;
import java.lang.reflect.Modifier;
import java.math.BigInteger;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

import static org.junit.Assert.*;

/**
 * Checks typed reads, independent offsets, and buffer ownership for schema views.
 *
 * @author fengbinbin
 * @version 1.0
 * @since 2026-09-18
 */
public class SchemaViewTest
{
    private static final SchemaContext CONTEXT = SchemaContext.load("schema/device.xml");
    private static final SchemaContext UNSIGNED_CONTEXT = SchemaContext.load("schema/device.xml", "schema/unsigned.xml");
    private static final int MESSAGE_LENGTH = 67;

    @Test
    public void contextCachesSerializersAndConstructorIsNotPublic()
    {
        SchemaSerializer first = CONTEXT.serializer("device.Message");
        SchemaSerializer second = CONTEXT.serializer("device.Message");

        assertSame(first, second);
        assertFalse(Modifier.isPublic(SchemaSerializer.class.getDeclaredConstructors()[0].getModifiers()));
    }

    @Test
    public void schemaMetadataCannotBeChangedThroughCollectionOrArrayAliases()
    {
        List<SchemaDefinition.SchemaField> fields = new ArrayList<>(List.of(SchemaDefinition.SchemaField.scalarField("id", SchemaTypeRegister.resolve("int32_t"))));
        SchemaDefinition                   schema = new SchemaDefinition("device", "Message", ByteOrder.BIG_ENDIAN, fields);

        fields.clear();
        List<SchemaDefinition.SchemaField> schemaFields = schema.fields();
        assertEquals(1, schemaFields.size());
        assertThrows(UnsupportedOperationException.class, schemaFields::clear);

        String[] names = schema.fieldNames();
        names[0] = "changed";
        assertArrayEquals(new String[]{"id"}, schema.fieldNames());
    }

    @Test
    public void documentedUsageAndAllTypedGettersWork()
    {
        SchemaContext context = SchemaContext.load("schema/device.xml");
        SchemaSerializer serializer = context.serializer("device.Message");
        SchemaView view = serializer.view(messageBuffer(false, 7, 1_234_567_890_123L));

        int id = view.getInt("id");
        long timestamp = view.getLong("timestamp");
        String name = view.getString("name");
        byte[] payload = view.getBytes("payload");

        assertEquals(7, id);
        assertEquals(1_234_567_890_123L, timestamp);
        assertEquals("netty\u0000\u0000\u0000", name);
        assertArrayEquals(new byte[]{9, 8, 7}, payload);
        assertEquals(-5, view.getByte("byteValue"));
        assertEquals(1234, view.getShort("shortValue"));
        assertEquals(1.5F, view.getFloat("ratio"), 0.0F);
        assertEquals(36.6D, view.getDouble("temperature"), 0.0D);
        assertTrue(view.getBoolean("active"));
        assertEquals(List.of((short) 11, (short) 22), view.getList("values"));
        assertEquals(Map.of("x", 100, "y", 200), view.getMap("point"));
        assertEquals(2, view.getList("points").size());
        assertEquals(MESSAGE_LENGTH, view.byteLength());
    }

    @Test
    public void viewAdvancesReaderIndexAndIndependentViewsKeepTheirOwnStart()
    {
        SchemaSerializer serializer = CONTEXT.serializer("device.Message");
        ByteBuf source = Unpooled.buffer();
        source.writeByte(99);
        source.writeBytes(messageBytes(1, 10L));
        source.writeBytes(messageBytes(2, 20L));
        source.readerIndex(1);

        SchemaView first = serializer.view(source);
        SchemaView second = serializer.view(source);

        assertEquals(1 + MESSAGE_LENGTH * 2, source.readerIndex());
        assertEquals(1, first.getInt("id"));
        assertEquals(10L, first.getLong("timestamp"));
        assertEquals(2, second.getInt("id"));
        assertEquals(20L, second.getLong("timestamp"));
    }

    @Test
    public void concurrentViewDoesNotWaitForSchemaContextMonitor() throws Exception
    {
        SchemaSerializer serializer = CONTEXT.serializer("device.Message");
        ExecutorService executor = Executors.newSingleThreadExecutor();

        try {
            synchronized (CONTEXT) {
                Future<Integer> result = executor.submit(() -> {
                    ByteBuf source = messageBuffer(false, 19, 190L);
                    try {
                        return serializer.view(source).getInt("id");
                    }
                    finally {
                        source.release();
                    }
                });
                assertEquals(Integer.valueOf(19), result.get(5, TimeUnit.SECONDS));
            }
        }
        finally {
            executor.shutdownNow();
            assertTrue(executor.awaitTermination(5, TimeUnit.SECONDS));
        }
    }

    @Test
    public void viewReadsOutOfOrderFieldsWithoutSharingMutableValues()
    {
        ByteBuf source = messageBuffer(false, 7, 70L);
        SchemaView view = CONTEXT.serializer("device.Message").view(source);
        int readerIndexAfterView = source.readerIndex();

        assertEquals(2, view.getList("points").size());
        assertEquals(7, view.getInt("id"));
        source.setIntLE(3, 17);
        assertEquals(17, view.getInt("id"));
        byte[] payload = view.getBytes("payload");
        payload[0] = 0;
        assertArrayEquals(new byte[]{9, 8, 7}, view.getBytes("payload"));
        assertEquals(readerIndexAfterView, source.readerIndex());
    }

    @Test
    public void heapAndDirectBuffersAreSupportedWithoutReferenceCountChanges()
    {
        SchemaSerializer serializer = CONTEXT.serializer("device.Message");
        ByteBuf heap = messageBuffer(false, 3, 30L);
        ByteBuf direct = messageBuffer(true, 4, 40L);
        try {
            int directRefCount = direct.refCnt();
            assertEquals(3, serializer.view(heap).getInt("id"));
            assertEquals(4, serializer.view(direct).getInt("id"));
            assertEquals(directRefCount, direct.refCnt());
        }
        finally {
            direct.release();
        }
    }

    @Test
    public void invalidViewsAndTypedReadsReportTheirContracts() throws Exception
    {
        SchemaSerializer serializer = CONTEXT.serializer("device.Message");
        assertThrows(NullPointerException.class, () -> serializer.view(null));
        ByteBuf shortSource = Unpooled.wrappedBuffer(new byte[MESSAGE_LENGTH - 1]);
        try {
            assertThrows(TooLessBytesException.class, () -> serializer.view(shortSource));
            assertEquals(0, shortSource.readerIndex());
        }
        finally {
            shortSource.release();
        }

        SchemaContext configured = SchemaContext.load("configured/device.xml", "configured/geo.xml");
        SchemaSerializer flexibleSerializer = configured.serializer("device.Flexible");
        ByteBuf flexibleSource = Unpooled.wrappedBuffer(new byte[8]);
        try {
            assertThrows(SerializeException.class, () -> flexibleSerializer.view(flexibleSource));
        }
        finally {
            flexibleSource.release();
        }

        SchemaView view = serializer.view(messageBuffer(false, 5, Long.MAX_VALUE));
        assertTypeError(() -> view.getInt("missing"), "device.Message", "missing", "int", "missing");
        assertTypeError(() -> view.getInt("name"), "device.Message", "name", "int", "java.lang.String");
        assertTypeError(() -> view.getInt("temperature"), "device.Message", "temperature", "int", "java.lang.Double");
        assertTypeError(() -> view.getInt("timestamp"), "device.Message", "timestamp", "int", "java.lang.Long");
        assertTypeError(() -> view.getDouble("timestamp"), "device.Message", "timestamp", "double", "java.lang.Long");
        assertTypeError(() -> view.getFloat("temperature"), "device.Message", "temperature", "float", "java.lang.Double");
        assertTypeError(() -> view.getDouble("ratio"), "device.Message", "ratio", "double", "java.lang.Float");
        assertTypeError(() -> view.getBoolean("id"), "device.Message", "id", "boolean", "java.lang.Integer");
        assertTypeError(() -> view.getInt(null), "device.Message", "null", "int", "missing");
        assertTypeError(() -> view.getString("payload"), "device.Message", "payload", "String", "byte[]");

        ByteBuf nullableSource = Unpooled.wrappedBuffer(new byte[1]);
        try {
            SchemaType nullableType = BasicSchemaType.withCheckedReader(1,
                    (buffer, order) -> { buffer.readByte(); return null; },
                    (buffer, order, value) -> buffer.writeByte(0));
            SchemaView nullable = customView("Nullable", nullableType, nullableSource);
            assertTypeError(() -> nullable.getInt("value"), "device.Nullable", "value", "int", "null");
        }
        finally {
            nullableSource.release();
        }
    }

    @Test
    public void numericGettersRejectOtherIntegerTypesEvenWhenValuesFit()
    {
        ByteBuf source = messageBuffer(false, 5, 50L);
        try {
            SchemaView view = CONTEXT.serializer("device.Message").view(source);
            assertTypeError(() -> view.getByte("id"), "device.Message", "id", "byte", "java.lang.Integer");
            assertTypeError(() -> view.getShort("id"), "device.Message", "id", "short", "java.lang.Integer");
            assertTypeError(() -> view.getInt("shortValue"), "device.Message", "shortValue", "int", "java.lang.Short");
            assertTypeError(() -> view.getLong("id"), "device.Message", "id", "long", "java.lang.Integer");
        }
        finally {
            source.release();
        }

        ByteBuf unsigned = Unpooled.buffer(Long.BYTES).writeLong(42L);
        try {
            SchemaView view = UNSIGNED_CONTEXT.serializer("device.Unsigned").view(unsigned);
            assertTypeError(() -> view.getByte("value"), "device.Unsigned", "value", "byte", "java.math.BigInteger");
            assertTypeError(() -> view.getShort("value"), "device.Unsigned", "value", "short", "java.math.BigInteger");
            assertTypeError(() -> view.getInt("value"), "device.Unsigned", "value", "int", "java.math.BigInteger");
            assertTypeError(() -> view.getLong("value"), "device.Unsigned", "value", "long", "java.math.BigInteger");
            assertEquals(BigInteger.valueOf(42), view.getBigInteger("value"));
            assertTypeError(() -> view.getFloat("value"), "device.Unsigned", "value", "float", "java.math.BigInteger");
            assertTypeError(() -> view.getDouble("value"), "device.Unsigned", "value", "double", "java.math.BigInteger");
        }
        finally {
            unsigned.release();
        }
    }

    @Test
    public void bigIntegerGetterReadsTheFullUnsignedLongRange()
    {
        BigInteger maximum = BigInteger.ONE.shiftLeft(Long.SIZE).subtract(BigInteger.ONE);
        ByteBuf source = Unpooled.buffer(Long.BYTES).writeLong(-1L);
        ByteBuf signed = messageBuffer(false, 5, 50L);
        try {
            SchemaView view = UNSIGNED_CONTEXT.serializer("device.Unsigned").view(source);
            assertEquals(maximum, view.getBigInteger("value"));
            SchemaView signedView = CONTEXT.serializer("device.Message").view(signed);
            assertTypeError(() -> signedView.getBigInteger("timestamp"),
                            "device.Message", "timestamp", BigInteger.class.getTypeName(), "java.lang.Long");
        }
        finally {
            source.release();
            signed.release();
        }
    }

    @Test
    public void floatingPointGettersRejectIntegerFields()
    {
        SchemaSerializer serializer = CONTEXT.serializer("device.Message");
        ByteBuf source = messageBuffer(false, 5, 50L);
        try {
            SchemaView view = serializer.view(source);
            assertTypeError(() -> view.getFloat("id"), "device.Message", "id", "float", "java.lang.Integer");
            assertTypeError(() -> view.getDouble("id"), "device.Message", "id", "double", "java.lang.Integer");
            assertTypeError(() -> view.getFloat("timestamp"), "device.Message", "timestamp", "float", "java.lang.Long");
            assertTypeError(() -> view.getDouble("timestamp"), "device.Message", "timestamp", "double", "java.lang.Long");
        }
        finally {
            source.release();
        }
    }

    @Test
    public void floatingPointGettersRejectBigIntegerFromCustomScalar() throws Exception
    {
        ByteBuf source = Unpooled.buffer(8).writeZero(8);
        try {
            SchemaView view = customView("HugeInteger", hugeIntegerType(), source);
            assertTypeError(() -> view.getFloat("value"), "device.HugeInteger", "value", "float", "java.math.BigInteger");
            assertTypeError(() -> view.getDouble("value"), "device.HugeInteger", "value", "double", "java.math.BigInteger");
        }
        finally {
            source.release();
        }
    }

    @Test
    public void floatingPointGettersRejectBigIntegerSubclassFromCustomScalar() throws Exception
    {
        ByteBuf source = Unpooled.buffer(Long.BYTES).writeLong(1L);
        try {
            SchemaView view = customView("HugeInteger", hugeIntegerType(), source);
            assertTypeError(() -> view.getFloat("value"), "device.HugeInteger", "value", "float",
                            "FractionalConversion");
            assertTypeError(() -> view.getDouble("value"), "device.HugeInteger", "value", "double",
                            "FractionalConversion");
        }
        finally {
            source.release();
        }
    }

    @Test
    public void directViewConstructionRejectsVariableLengthFields()
    {
        SchemaContext configured = SchemaContext.load("configured/device.xml", "configured/geo.xml");
        SchemaSerializer flexibleSerializer = configured.serializer("device.Flexible");
        ByteBuf source = Unpooled.buffer(2);
        try {
            assertThrows(SerializeException.class,
                         () -> new SchemaView(flexibleSerializer, source));
        }
        finally {
            source.release();
        }
    }

    @Test
    public void schemaViewExposesOnlyTheTypedReadApi()
    {
        Set<String> methods = Arrays.stream(SchemaView.class.getDeclaredMethods())
                                    .filter(method -> Modifier.isPublic(method.getModifiers()))
                                    .map(Method::getName)
                                    .collect(Collectors.toSet());

        assertEquals(Set.of("byteLength", "getByte", "getShort", "getInt", "getLong", "getFloat",
                            "getBigInteger", "getDouble", "getBoolean", "getString", "getBytes", "getList", "getMap"), methods);
    }

    private static SchemaType hugeIntegerType()
    {
        return BasicSchemaType.withCheckedReader(Long.BYTES, (buffer, order) -> {
            long bits = order == ByteOrder.LITTLE_ENDIAN ? buffer.readLongLE() : buffer.readLong();
            return bits == 0 ? BigInteger.ONE.shiftLeft(2048) : new FractionalConversion();
        }, (buffer, order, value) -> buffer.writeLong(((BigInteger) value).longValue()));
    }

    private static SchemaView customView(String name, SchemaType type, ByteBuf source) throws Exception
    {
        SchemaDefinition schema = new SchemaDefinition("device", name, ByteOrder.BIG_ENDIAN,
                List.of(SchemaDefinition.SchemaField.scalarField("value", type)));
        Constructor<SchemaContext> constructor = SchemaContext.class.getDeclaredConstructor(Map.class);
        constructor.setAccessible(true);
        SchemaContext context = constructor.newInstance(Map.of(schema.fqName(), schema));
        return context.serializer(schema.fqName()).view(source);
    }

    private static ByteBuf messageBuffer(boolean direct, int id, long timestamp)
    {
        ByteBuf buffer = direct ? Unpooled.directBuffer(MESSAGE_LENGTH) : Unpooled.buffer(MESSAGE_LENGTH);
        writeMessage(buffer, id, timestamp);
        return buffer;
    }

    private static byte[] messageBytes(int id, long timestamp)
    {
        ByteBuf buffer = messageBuffer(false, id, timestamp);
        byte[] bytes = new byte[buffer.readableBytes()];
        buffer.readBytes(bytes);
        return bytes;
    }

    private static void writeMessage(ByteBuf buffer, int id, long timestamp)
    {
        buffer.writeByte(-5);
        buffer.writeShortLE(1234);
        buffer.writeIntLE(id);
        buffer.writeLongLE(timestamp);
        buffer.writeFloatLE(1.5F);
        buffer.writeDoubleLE(36.6D);
        buffer.writeByte(1);
        buffer.writeBytes(new byte[]{'n', 'e', 't', 't', 'y', 0, 0, 0});
        buffer.writeBytes(new byte[]{9, 8, 7});
        buffer.writeShortLE(11);
        buffer.writeShortLE(22);
        buffer.writeInt(100);
        buffer.writeInt(200);
        buffer.writeInt(1);
        buffer.writeInt(2);
        buffer.writeInt(3);
        buffer.writeInt(4);
    }

    private static void assertTypeError(
            Runnable action,
            String schema,
            String field,
            String expected,
            String actual)
    {
        SerializeException error = assertThrows(SerializeException.class, action::run);
        assertTrue(error.getMessage(), error.getMessage().contains(schema));
        assertTrue(error.getMessage(), error.getMessage().contains(field));
        assertTrue(error.getMessage(), error.getMessage().contains(expected));
        assertTrue(error.getMessage(), error.getMessage().contains(actual));
    }

    private static final class FractionalConversion extends BigInteger
    {
        private FractionalConversion()
        {
            super("1");
        }

        @Override
        public float floatValue()
        {
            return 1.5F;
        }

        @Override
        public double doubleValue()
        {
            return 1.5D;
        }
    }
}
