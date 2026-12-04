package org.fz.nettyx.serializer.schema;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import org.fz.nettyx.exception.SerializeException;
import org.fz.nettyx.exception.StructDefinitionException;
import org.junit.Test;

import java.io.IOException;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

/**
 * Checks that the schema context rejects missing, duplicate, malformed, and unresolved definitions.
 *
 * @author fengbinbin
 * @version 1.0
 * @since 2026-09-14
 */
public class SchemaContextEdgeCoverageTest
{
    @Test
    public void rejectsMissingLocationsAndDuplicateDefinitions()
    {
        assertThrows(StructDefinitionException.class, SchemaContext::load);
        assertThrows(StructDefinitionException.class, () -> SchemaContext.load("missing-schema.xml"));
        assertThrows(StructDefinitionException.class, () -> SchemaContext.load("classpath:missing-schema.xml"));
        assertThrows(StructDefinitionException.class,
                     () -> SchemaContext.load("configured/device.xml", "configured/device.xml"));
    }

    @Test
    public void loadsYamlSchemaFromClasspath()
    {
        SchemaContext context = SchemaContext.load("classpath:configured/packet.yaml");
        Schema packet = context.require("packet.Header");

        assertEquals(ByteOrder.LITTLE_ENDIAN, packet.byteOrder());
        assertEquals(6, context.fixedSizeOf(packet));
    }

    @Test
    public void precomputesNestedAndFlexibleSchemaSizesAtLoad()
    {
        SchemaContext context = SchemaContext.load("configured/device.json", "configured/geo.yml");

        assertEquals(38, context.fixedSizeOf(context.require("device.Device")));
        assertEquals(8, context.fixedSizeOf(context.require("geo.GpsPoint")));
        assertEquals(-1, context.fixedSizeOf(context.require("device.Flexible")));
        assertEquals(0, context.fixedSizeOf(context.require("device.Empty")));
    }

    @Test
    public void computesSizeOfStandaloneSchemaWithRegisteredNestedField()
    {
        SchemaContext     context = SchemaContext.load("configured/device.json", "configured/geo.yml");
        Schema.SchemaField point    = Schema.SchemaField.schemaField("point", "geo.GpsPoint");
        point.setResolvedSchemaRef("geo.GpsPoint");
        Schema standalone = new Schema("device", "Device", ByteOrder.LITTLE_ENDIAN,
                                       List.of(Schema.SchemaField.bytesField("head", 3), point));

        assertEquals(11, context.fixedSizeOf(standalone));
        assertEquals(38, context.fixedSizeOf(context.require("device.Device")));
    }

    @Test
    public void reportsVariableSizeOfStandaloneFlexibleSchemaArray()
    {
        SchemaContext context = SchemaContext.load("configured/packet.yaml");
        Schema.SchemaField rows = Schema.SchemaField.schemaArray("rows", "geo.GpsPoint", null, true);
        Schema standalone = new Schema("packet", "Batch", ByteOrder.BIG_ENDIAN,
                                       List.of(Schema.SchemaField.bytesField("head", 3), rows));

        assertEquals(-1, context.fixedFieldSizeOf(rows));
        assertEquals(-1, context.fixedSizeOf(standalone));
    }

    @Test
    public void rejectsNonTrailingAndRepeatedNestedFlexibleArraysOnLoad()
    {
        for (String fields : List.of(
                "<ref name='child' struct='Child'/><uint8_t name='checksum'/>",
                "<ref name='child' struct='Child'/><ref name='other' struct='Child'/>",
                "<ref name='children' struct='Child' array='2'/>",
                "<ref name='children' struct='Child' array='*'/>")) {
            assertThrows(fields, StructDefinitionException.class, () -> loadNestedPacket(fields));
        }
    }

    @Test
    public void roundTripsSingleNestedFlexibleTail() throws IOException
    {
        SchemaContext context = loadNestedPacket("<uint8_t name='header'/>"
                                                 + "<ref name='children' struct='Child' array='1'/>");
        SchemaSerializer serializer = context.serializer("packet.Batch");
        ByteBuf input = Unpooled.buffer().writeInt(0x11223344);
        ByteBuf output = Unpooled.buffer();
        try {
            Map<String, Object> decoded = serializer.doDeserialize(input);
            assertEquals(Map.of("header", (short) 0x11, "children",
                                List.of(Map.of("data", Map.of("head", (short) 0x22, "tail", List.of(0x3344))))), decoded);
            assertEquals(0, input.readableBytes());
            assertEquals(-1, context.fixedSizeOf(serializer.getSchema()));
            serializer.doSerialize(decoded, output);
            assertEquals(4, output.readableBytes());
            assertEquals(0x11223344, output.readInt());
        }
        finally {
            input.release();
            output.release();
        }
    }

    private static SchemaContext loadNestedPacket(String fields) throws IOException
    {
        Path temp = Files.createTempFile("nested-flexible-schema", ".xml");
        try {
            Files.writeString(temp, """
                    <structs namespace="packet">
                        <struct name="Batch">%s</struct>
                        <struct name="Child"><ref name="data" struct="device.Flexible"/></struct>
                    </structs>
                    """.formatted(fields), StandardCharsets.UTF_8);
            return SchemaContext.load(temp.toString(), "configured/device.json", "configured/geo.yml");
        }
        finally {
            Files.deleteIfExists(temp);
        }
    }

    @Test
    public void rejectsFixedSizeOverflowDuringContextLoad() throws Exception
    {
        Path temp = Files.createTempFile("overflow-schema", ".json");
        try {
            Files.writeString(temp, """
                    {"namespace":"overflow","structs":[{"name":"Large","fields":[
                      {"name":"first","type":"bytes","length":2147483647},
                      {"name":"second","type":"bytes","length":1}
                    ]}]}
                    """, StandardCharsets.UTF_8);

            String location = temp.toString();
            assertThrows(SerializeException.class, () -> SchemaContext.load(location));
        }
        finally {
            Files.deleteIfExists(temp);
        }
    }

    @Test
    public void rejectsFixedArraySizeOverflowDuringContextLoad() throws Exception
    {
        Path temp = Files.createTempFile("overflow-array-schema", ".json");
        try {
            Files.writeString(temp, """
                    {"namespace":"overflow","structs":[{"name":"Large","fields":[
                      {"name":"values","type":"int32_t","array":536870912}
                    ]}]}
                    """, StandardCharsets.UTF_8);

            String location = temp.toString();
            SerializeException overflow = assertThrows(SerializeException.class, () -> SchemaContext.load(location));
            assertTrue(overflow.getMessage().contains("fixed array size exceeds supported integer range: field [values]"));
            assertTrue(overflow.getCause() instanceof ArithmeticException);
        }
        finally {
            Files.deleteIfExists(temp);
        }
    }

    @Test
    public void rejectsUnresolvedReferencesAndMalformedFiles()
            throws Exception
    {
        Path temp = Files.createTempFile("invalid-schema", ".json");
        try {
            Files.writeString(temp, "{\"namespace\":\"x\",\"structs\":[{\"name\":\"S\",\"fields\":[{\"name\":\"nested\",\"struct\":\"Missing\"}]}]}", StandardCharsets.UTF_8);
            String location = temp.toString();
            assertThrows(StructDefinitionException.class, () -> SchemaContext.load(location));
        }
        finally {
            Files.deleteIfExists(temp);
        }
    }
}
