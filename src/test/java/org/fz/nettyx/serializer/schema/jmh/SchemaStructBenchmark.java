package org.fz.nettyx.serializer.schema.jmh;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import lombok.Data;
import org.fz.nettyx.serializer.schema.SchemaContext;
import org.fz.nettyx.serializer.schema.SchemaSerializer;
import org.fz.nettyx.serializer.struct.StructContext;
import org.fz.nettyx.serializer.struct.StructSerializer;
import org.fz.nettyx.serializer.struct.annotation.Chunk;
import org.fz.nettyx.serializer.struct.annotation.Struct;
import org.fz.nettyx.serializer.struct.annotation.ToCharSequence;
import org.fz.nettyx.serializer.struct.basic.c.signed.CDouble;
import org.fz.nettyx.serializer.struct.basic.c.stdint.signed.CInt32T;
import org.fz.nettyx.serializer.struct.basic.c.stdint.signed.CInt64T;
import org.fz.nettyx.serializer.struct.basic.cpp.CppBool;
import org.openjdk.jmh.annotations.*;
import org.openjdk.jmh.infra.Blackhole;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.TimeUnit;

/**
 * Compares full SchemaDefinition and Struct operations on the same independently generated wire data.
 */
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.NANOSECONDS)
@State(Scope.Thread)
@Fork(value = 2, jvmArgsAppend = {"-Xms512m", "-Xmx512m", "-XX:+UseG1GC"})
@Warmup(iterations = 3, time = 1)
@Measurement(iterations = 5, time = 1)
public class SchemaStructBenchmark
{
    private static final int SAMPLES = 16;

    @Param({"32", "1024"})
    public int payloadSize;

    private SchemaSerializer schema;
    private StructSerializer struct;
    private Message[] messages;
    private Map<String, Object>[] maps;
    private byte[][] frames;
    private ByteBuf[] reading;
    private ByteBuf writing;
    private int frameSize;
    private int cursor;

    @Setup
    @SuppressWarnings("unchecked")
    public void setup()
    {
        SchemaContext context = SchemaContext.load("configured/benchmark-schema-struct.xml");
        new StructContext(SchemaStructBenchmark.class.getPackageName());
        schema = context.serializer(payloadSize == 32 ? "comparison.Small" : "comparison.Large");
        struct = new StructSerializer(payloadSize == 32 ? Small.class : Large.class);
        frameSize = Integer.BYTES + Long.BYTES + Double.BYTES + 1 + 16 + payloadSize + 2 * Integer.BYTES;
        messages = new Message[SAMPLES];
        maps = new Map[SAMPLES];
        frames = new byte[SAMPLES][];
        reading = new ByteBuf[SAMPLES];
        writing = Unpooled.buffer(frameSize, frameSize);

        Random random = new Random(20261205);
        for (int i = 0; i < SAMPLES; i++) {
            Message message = payloadSize == 32 ? new Small() : new Large();
            byte[] payload = new byte[payloadSize];
            random.nextBytes(payload);
            message.setId(new CInt32T(random.nextInt()));
            message.setTimestamp(new CInt64T(random.nextLong()));
            message.setTemperature(new CDouble(random.nextDouble() * 100));
            message.setActive(new CppBool((i & 1) == 0));
            message.setName(String.format(Locale.ROOT, "sample-%09d", i));
            message.setPayload(payload);
            Point point = new Point();
            point.setX(new CInt32T(random.nextInt()));
            point.setY(new CInt32T(random.nextInt()));
            message.setPoint(point);
            messages[i] = message;
            maps[i] = asMap(message);
            frames[i] = referenceFrame(message);
            reading[i] = Unpooled.wrappedBuffer(frames[i]);
            verifySample(i);
        }
    }

    private byte[] referenceFrame(Message message)
    {
        return ByteBuffer.allocate(frameSize).order(ByteOrder.LITTLE_ENDIAN)
                         .putInt(message.getId().value()).putLong(message.getTimestamp().value())
                         .putDouble(message.getTemperature().value())
                         .put((byte) (message.getActive().value() ? 1 : 0))
                         .put(message.getName().getBytes(StandardCharsets.UTF_8)).put(message.getPayload())
                         .putInt(message.getPoint().getX().value()).putInt(message.getPoint().getY().value()).array();
    }

    private static Map<String, Object> asMap(Message value)
    {
        return Map.of("id", value.getId().value(), "timestamp", value.getTimestamp().value(),
                      "temperature", value.getTemperature().value(), "active", value.getActive().value(),
                      "name", value.getName(), "payload", value.getPayload(),
                      "point", Map.of("x", value.getPoint().getX().value(), "y", value.getPoint().getY().value()));
    }

    private void verifySample(int index)
    {
        writing.clear();
        schema.doSerialize(maps[index], writing);
        verifyBytes(index);
        writing.clear();
        struct.doSerialize(messages[index], writing);
        verifyBytes(index);

        ByteBuf input = reading[index];
        Map<String, Object> decoded = schema.doDeserialize(input);
        verifyMap(maps[index], decoded);
        if (input.isReadable()) throw new IllegalStateException("SchemaDefinition did not consume the complete frame");
        input.readerIndex(0);
        Message message = struct.doDeserialize(input);
        verifyMap(maps[index], asMap(message));
        if (input.isReadable()) throw new IllegalStateException("Struct did not consume the complete frame");
        input.readerIndex(0);
    }

    private void verifyBytes(int index)
    {
        byte[] output = new byte[writing.readableBytes()];
        writing.getBytes(0, output);
        if (!Arrays.equals(frames[index], output)) throw new IllegalStateException("Encoded bytes differ from reference");
    }

    private static void verifyMap(Map<String, Object> expected, Map<String, Object> actual)
    {
        if (actual.size() != expected.size()) throw new IllegalStateException("Decoded field count differs");
        for (String key : expected.keySet()) {
            boolean equal = key.equals("payload")
                            ? Arrays.equals((byte[]) expected.get(key), (byte[]) actual.get(key))
                            : expected.get(key).equals(actual.get(key));
            if (!equal) throw new IllegalStateException("Decoded value differs: " + key);
        }
    }

    private int next()
    {
        return cursor++ & (SAMPLES - 1);
    }

    @Benchmark
    public ByteBuf schemaWriteBuffer()
    {
        writing.clear();
        schema.doSerialize(maps[next()], writing);
        return writing;
    }

    @Benchmark
    public ByteBuf structWriteBuffer()
    {
        writing.clear();
        struct.doSerialize(messages[next()], writing);
        return writing;
    }

    @Benchmark
    public Map<String, Object> schemaReadBuffer()
    {
        ByteBuf input = reading[next()];
        input.readerIndex(0);
        return schema.doDeserialize(input);
    }

    @Benchmark
    public void schemaReadFields(Blackhole sink)
    {
        Map<String, Object> values = schemaReadBuffer();
        sink.consume(values.get("id"));
        sink.consume(values.get("timestamp"));
        sink.consume(values.get("temperature"));
        sink.consume(values.get("active"));
        sink.consume(values.get("name"));
        sink.consume(values.get("payload"));
        Map<?, ?> point = (Map<?, ?>) values.get("point");
        sink.consume(point.get("x"));
        sink.consume(point.get("y"));
    }

    @Benchmark
    public void schemaReadEntries(Blackhole sink)
    {
        consumeEntries(schemaReadBuffer(), sink);
    }

    private static void consumeEntries(Map<?, ?> values, Blackhole sink)
    {
        for (Map.Entry<?, ?> entry : values.entrySet()) {
            sink.consume(entry.getKey());
            Object value = entry.getValue();
            if (value instanceof Map<?, ?> nested) consumeEntries(nested, sink);
            else sink.consume(value);
        }
    }

    @Benchmark
    public Message structReadBuffer()
    {
        ByteBuf input = reading[next()];
        input.readerIndex(0);
        return struct.doDeserialize(input);
    }

    @Benchmark
    public byte[] schemaWriteBytes()
    {
        schemaWriteBuffer();
        byte[] result = new byte[writing.readableBytes()];
        writing.getBytes(0, result);
        return result;
    }

    @Benchmark
    public byte[] structWriteBytes()
    {
        structWriteBuffer();
        byte[] result = new byte[writing.readableBytes()];
        writing.getBytes(0, result);
        return result;
    }

    @Benchmark
    public Map<String, Object> schemaReadBytes()
    {
        ByteBuf input = Unpooled.wrappedBuffer(frames[next()]);
        try {
            return schema.doDeserialize(input);
        }
        finally {
            input.release();
        }
    }

    @Benchmark
    public Message structReadBytes()
    {
        ByteBuf input = Unpooled.wrappedBuffer(frames[next()]);
        try {
            return struct.doDeserialize(input);
        }
        finally {
            input.release();
        }
    }

    @TearDown
    public void tearDown()
    {
        if (writing != null) writing.release();
        if (reading != null) {
            for (ByteBuf input : reading) {
                if (input != null) input.release();
            }
        }
    }

    public interface Message
    {
        CInt32T getId();
        void setId(CInt32T value);
        CInt64T getTimestamp();
        void setTimestamp(CInt64T value);
        CDouble getTemperature();
        void setTemperature(CDouble value);
        CppBool getActive();
        void setActive(CppBool value);
        String getName();
        void setName(String value);
        byte[] getPayload();
        void setPayload(byte[] value);
        Point getPoint();
        void setPoint(Point value);
    }

    @Data
    @Struct(endian = Struct.Endian.LE)
    public static class Point
    {
        private CInt32T x;
        private CInt32T y;
    }

    @Data
    @Struct(endian = Struct.Endian.LE)
    public static class Small implements Message
    {
        private CInt32T id;
        private CInt64T timestamp;
        private CDouble temperature;
        private CppBool active;
        @ToCharSequence(bufferLength = 16)
        private String name;
        @Chunk(length = 32)
        private byte[] payload;
        private Point point;
    }

    @Data
    @Struct(endian = Struct.Endian.LE)
    public static class Large implements Message
    {
        private CInt32T id;
        private CInt64T timestamp;
        private CDouble temperature;
        private CppBool active;
        @ToCharSequence(bufferLength = 16)
        private String name;
        @Chunk(length = 1024)
        private byte[] payload;
        private Point point;
    }
}