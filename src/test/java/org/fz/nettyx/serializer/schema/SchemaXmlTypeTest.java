package org.fz.nettyx.serializer.schema;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.ByteBufUtil;
import io.netty.buffer.Unpooled;
import org.fz.nettyx.exception.StructDefinitionException;
import org.fz.nettyx.exception.TypeJudgmentException;
import org.fz.nettyx.serializer.schema.SchemaContext.SchemaTypeRegister;
import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.junit.Assert.*;

public class SchemaXmlTypeTest
{
    private static final String TYPES = """
            <types>
                <uint24_t type="integer" length="3" signed="false">
                    <!-- Shared unsigned identifiers use three bytes. -->
                </uint24_t>
                <int24_t type="integer" length="3" signed="true"/>
            </types>
            """;
    private static final String PACKETS = """
            <structs namespace="device">
                <packet endian="LE">
                    <uint24_t name="id"/>
                    <array name="values" array-length="2"><int24_t/></array>
                    <ref name="point" struct="geo.Point"/>
                    <array name="points" array-length="1"><ref struct="geo.Point"/></array>
                </packet>
                <Packet><uint8_t name="id"/></Packet>
            </structs>
            """;
    private static final String POINTS = """
            <structs namespace="geo"><Point><uint24_t name="x"/></Point></structs>
            """;

    @Test
    public void typesLoadBeforeAllStructuresAndPreserveArraysReferencesAndCase()
    {
        Map<String, String> documents = Map.of("types.xml", TYPES, "packets.xml", PACKETS, "points.xml", POINTS);
        for (String[] locations : List.of(new String[]{"packets.xml", "points.xml", "types.xml"},
                                         new String[]{"types.xml", "points.xml", "packets.xml"})) {
            SchemaContext context = load(documents, locations);
            SchemaDefinition packet = context.require("device.packet");
            assertEquals("packet", packet.name());
            assertEquals("Packet", context.require("device.Packet").name());
            assertEquals(15, context.fixedSizeOf(packet));
            assertSame(packet.fields().get(0).scalarType(), context.require("geo.Point").fields().get(0).scalarType());
            Map<String, Object> values = Map.of("id", 0x123456, "values", List.of(-8_388_608, 8_388_607),
                    "point", Map.of("x", 0xAABBCC), "points", List.of(Map.of("x", 0x010203)));
            ByteBuf buffer = Unpooled.buffer();
            try {
                context.serializer("device.packet").doSerialize(values, buffer);
                assertArrayEquals(new byte[]{0x56, 0x34, 0x12, 0, 0, (byte) 0x80, (byte) 0xFF, (byte) 0xFF, 0x7F,
                                            (byte) 0xAA, (byte) 0xBB, (byte) 0xCC, 1, 2, 3}, ByteBufUtil.getBytes(buffer));
                SchemaView view = context.serializer("device.packet").view(buffer);
                assertEquals(0x123456, view.getInt("id"));
                assertEquals(List.of(-8_388_608, 8_388_607), view.getList("values"));
                assertEquals(Map.of("x", 0xAABBCC), view.getMap("point"));
                buffer.readerIndex(0);
                assertEquals(values, context.serializer("device.packet").doDeserialize(buffer));
            }
            finally {
                buffer.release();
            }
        }
    }

    @Test
    public void rejectsDuplicateTypesBuiltInsReservedNamesAndInvalidDefinitions()
    {
        for (String definition : List.of(
                "<uint24_t type='integer' length='0' signed='false'/>",
                "<uint24_t type='integer' length='9' signed='false'/>",
                "<uint24_t type='integer' length='three' signed='false'/>",
                "<uint24_t type='integer' signed='false'/>",
                "<uint24_t type='integer' length='3'/>",
                "<uint24_t type='integer' length='3' signed='yes'/>",
                "<uint24_t type='integer' length='3' signed='TRUE'/>",
                "<uint24_t length='3' signed='false'/>",
                "<uint24_t type='decimal' length='3' signed='false'/>",
                "<uint24_t type='integer' length='3' signed='false' endian='LE'/>",
                "<uint24_t type='integer' length='3' signed='false'>42</uint24_t>",
                "<uint24_t type='integer' length='3' signed='false'><other/></uint24_t>")) {
            assertThrows(definition, StructDefinitionException.class,
                         () -> load(Map.of("bad.xml", "<types>" + definition + "</types>"), "bad.xml"));
        }
        for (String name : List.of("int8_t", "uint8_t", "char8_t", "int16_t", "uint16_t", "int32_t", "uint32_t",
                                  "char32_t", "int64_t", "uint64_t", "float", "double", "bool", "char16_t",
                                  "types", "structs", "struct", "ref", "array", "field", "string", "bytes")) {
            String xml = "<types><" + name + " type='integer' length='3' signed='false'/></types>";
            assertThrows(name, StructDefinitionException.class, () -> load(Map.of("bad.xml", xml), "bad.xml"));
        }
        assertThrows(StructDefinitionException.class,
                     () -> load(Map.of("a.xml", TYPES, "b.xml", TYPES), "a.xml", "b.xml"));
        String duplicates = """
                <types>
                    <counter type="integer" length="3" signed="false"/>
                    <counter type="integer" length="5" signed="false"/>
                </types>
                """;
        assertThrows(StructDefinitionException.class,
                     () -> load(Map.of("bad.xml", duplicates), "bad.xml"));
    }

    @Test
    public void rejectsMisplacedTypesAndLegacyStructureNames()
    {
        for (String xml : List.of(
                "<uint24_t type='integer' length='3' signed='false'/>",
                "<structs namespace='x'><types><uint24_t type='integer' length='3' signed='false'/></types></structs>",
                "<structs namespace='x'><uint24_t type='integer' length='3' signed='false'/></structs>",
                "<structs namespace='x'><packet><uint24_t type='integer' length='3' signed='false'/></packet></structs>",
                "<structs namespace='x'><struct name='packet'/></structs>",
                "<types namespace='x'/>", "<types>value</types>")) {
            assertThrows(xml, StructDefinitionException.class, () -> load(Map.of("bad.xml", xml), "bad.xml"));
        }
    }

    @Test
    public void failedInitializationAndSeparateContextsDoNotPublishCustomTypes() throws Exception
    {
        String schema = "<structs namespace='x'><packet><counter name='value'/></packet></structs>";
        String threeBytes = "<types><counter type='integer' length='3' signed='false'/></types>";
        String fiveBytes = "<types><counter type='integer' length='5' signed='false'/></types>";
        String invalid = "<types><invalid type='integer' length='0' signed='true'/></types>";
        Map<String, String> documents = Map.of("schema.xml", schema, "types.xml", threeBytes, "invalid.xml", invalid);
        assertThrows(StructDefinitionException.class, () -> load(documents, "schema.xml", "types.xml", "invalid.xml"));
        assertThrows(StructDefinitionException.class, () -> load(documents, "schema.xml"));
        SchemaContext first = load(documents, "schema.xml", "types.xml");
        SchemaContext second = load(Map.of("schema.xml", schema, "types.xml", fiveBytes), "types.xml", "schema.xml");
        assertEquals(3, first.fixedSizeOf(first.require("x.packet")));
        assertEquals(5, second.fixedSizeOf(second.require("x.packet")));
        assertThrows(TypeJudgmentException.class, () -> SchemaTypeRegister.resolve("counter"));
        try (var executor = Executors.newFixedThreadPool(2)) {
            Callable<Integer> three = () -> {
                SchemaContext context = load(documents, "schema.xml", "types.xml");
                return context.fixedSizeOf(context.require("x.packet"));
            };
            Callable<Integer> five = () -> {
                SchemaContext context = load(Map.of("schema.xml", schema, "types.xml", fiveBytes), "types.xml", "schema.xml");
                return context.fixedSizeOf(context.require("x.packet"));
            };
            var results = executor.invokeAll(List.of(three, five));
            assertEquals(Integer.valueOf(3), results.get(0).get(5, TimeUnit.SECONDS));
            assertEquals(Integer.valueOf(5), results.get(1).get(5, TimeUnit.SECONDS));
        }
    }

    private static SchemaContext load(Map<String, String> documents, String... locations)
    {
        Thread thread = Thread.currentThread();
        ClassLoader original = thread.getContextClassLoader();
        thread.setContextClassLoader(new ClassLoader(original) {
            @Override
            public InputStream getResourceAsStream(String name)
            {
                String xml = documents.get(name);
                return xml == null ? super.getResourceAsStream(name)
                                   : new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8));
            }
        });
        try {
            String[] classpathLocations = new String[locations.length];
            for (int i = 0; i < locations.length; i++) classpathLocations[i] = "classpath:" + locations[i];
            return SchemaContext.load(classpathLocations);
        }
        finally {
            thread.setContextClassLoader(original);
        }
    }
}
