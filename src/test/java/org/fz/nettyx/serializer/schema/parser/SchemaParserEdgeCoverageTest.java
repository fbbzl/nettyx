package org.fz.nettyx.serializer.schema.parser;

import org.fz.nettyx.exception.StructDefinitionException;
import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

/**
 * Covers validation branches shared by JSON and YAML schema parsers.
 *
 * @author fengbinbin
 * @version 1.0
 * @since 2026-09-14
 */
public class SchemaParserEdgeCoverageTest
{
    @Test
    public void acceptsNativeEndianAndSchemaArrays()
    {
        String json = "{\"namespace\":\"edge\",\"structs\":["
                      + "{\"name\":\"Point\",\"endian\":\"NATIVE\",\"fields\":[{\"name\":\"x\",\"type\":\"int32_t\"}]},"
                      + "{\"name\":\"Line\",\"fields\":[{\"name\":\"points\",\"struct\":\"Point\",\"array\":\"2\"}]}]}";

        assertEquals(2, new JsonSchemaParser().parse("native.json", input(json)).size());
    }

    @Test
    public void rejectsMalformedRootAndNodes()
    {
        assertParseError("[]");
        assertParseError("{\"namespace\":\"x\",\"structs\":{}}");
        assertParseError("{\"namespace\":\"x\",\"structs\":[1]}");
        assertParseError("{\"namespace\":\"x\",\"structs\":[{\"name\":\"S\",\"fields\":[1]}]}");
        assertParseError("{\"structs\":[]}");
        assertParseError("{\"namespace\":\"x\",\"unknown\":1}");
        assertParseError("{\"namespace\":\"x\",\"structs\":[{\"name\":\"S\",\"unknown\":1}]}");
        assertParseError("{\"namespace\":\"x\",\"structs\":[{\"name\":\"S\",\"fields\":[{\"type\":\"int32_t\"}]}]}");
        assertParseError("{\"namespace\":\"x\",\"structs\":[{\"name\":\"S\",\"fields\":\"not-an-array\"}]}");
        assertParseError("{\"namespace\":\"x\",\"structs\":[{\"name\":\"S\",\"fields\":[{\"name\":\"f\",\"type\":[] }]}]}");
    }

    @Test
    public void rejectsInvalidFieldCombinationsAndValues()
    {
        String[] invalid = {
                "{\"name\":\"f\"}",
                "{\"name\":\"f\",\"type\":\"int32_t\",\"struct\":\"P\"}",
                "{\"name\":\"f\",\"struct\":\"P\",\"charset\":\"UTF-8\"}",
                "{\"name\":\"f\",\"struct\":\"P\",\"length\":\"1\"}",
                "{\"name\":\"f\",\"type\":\"string\"}",
                "{\"name\":\"f\",\"type\":\"string\",\"length\":\"1\",\"array\":\"1\"}",
                "{\"name\":\"f\",\"type\":\"bytes\"}",
                "{\"name\":\"f\",\"type\":\"bytes\",\"length\":\"1\",\"array\":\"1\"}",
                "{\"name\":\"f\",\"type\":\"int32_t\",\"charset\":\"UTF-8\"}",
                "{\"name\":\"f\",\"type\":\"int32_t\",\"length\":\"1\"}",
                "{\"name\":\"f\",\"type\":\"string\",\"length\":\"0\"}",
                "{\"name\":\"f\",\"type\":\"int32_t\",\"array\":\"0\"}",
                "{\"name\":\"f\",\"type\":\"string\",\"length\":\"1\",\"charset\":\"no-such-charset\"}",
                "{\"name\":\"f\",\"type\":\"int32_t\",\"array\":\"no\"}",
                "{\"name\":\"f\",\"type\":\"int32_t\",\"array\":\"*\",\"extra\":1}"
        };
        for (String field : invalid) {
            String json = "{\"namespace\":\"x\",\"structs\":[{\"name\":\"S\",\"fields\":[" + field + "]}]}";
            assertParseError(json);
        }
    }

    @Test
    public void rejectsUnknownEndianAndDuplicateSchemas()
    {
        assertParseError("{\"namespace\":\"x\",\"structs\":[{\"name\":\"S\",\"endian\":\"middle\"}]}");
        assertParseError("{\"namespace\":\"x\",\"structs\":[{\"name\":\"S\"},{\"name\":\"S\"}]}");
    }

    @Test
    public void rejectsDuplicateFieldNamesAcrossSchemaFormats()
    {
        String json = "{\"namespace\":\"x\",\"structs\":[{\"name\":\"S\",\"fields\":["
                      + "{\"name\":\"id\",\"type\":\"uint8_t\"},"
                      + "{\"name\":\"id\",\"type\":\"int32_t\"}]}]}";
        String yaml = """
                namespace: x
                structs:
                  - name: S
                    fields:
                      - name: id
                        type: uint8_t
                      - name: id
                        type: int32_t
                """;
        String xml = "<structs namespace=\"x\"><struct name=\"S\">"
                     + "<uint8_t name=\"id\"/><int32_t name=\"id\"/>"
                     + "</struct></structs>";

        assertDuplicateFieldNameRejected(() -> new JsonSchemaParser().parse("duplicate.json", input(json)));
        assertDuplicateFieldNameRejected(() -> new YamlSchemaParser().parse("duplicate.yml", input(yaml)));
        assertDuplicateFieldNameRejected(() -> new XmlSchemaParser().parse("duplicate.xml", input(xml)));
    }

    @Test
    public void rejectsFieldAfterFlexibleArray()
    {
        String xml = """
                <structs namespace="x"><struct name="S">
                    <uint8_t name="payload" array="*"/>
                    <uint8_t name="checksum" %s/>
                </struct></structs>
                """;
        XmlSchemaParser parser = new XmlSchemaParser();
        for (String tail : new String[]{"", "array=\"*\""}) {
            ByteArrayInputStream stream = input(xml.formatted(tail));
            StructDefinitionException error = assertThrows(StructDefinitionException.class,
                    () -> parser.parse("tail.xml", stream));
            assertTrue(error.getMessage().contains("payload"));
            assertTrue(error.getMessage().contains("x.S"));
        }
    }

    @Test
    public void acceptsExplicitCharset()
    {
        String json = "{\"namespace\":\"x\",\"structs\":[{\"name\":\"S\",\"fields\":["
                      + "{\"name\":\"text\",\"type\":\"string\",\"length\":\"4\",\"charset\":\"UTF-16\"}]}]}";
        assertEquals(1, new JsonSchemaParser().parse("charset.json", input(json)).size());
    }

    private static void assertParseError(String json)
    {
        JsonSchemaParser parser = new JsonSchemaParser();
        ByteArrayInputStream stream = input(json);
        assertThrows(StructDefinitionException.class, () -> parser.parse("edge.json", stream));
    }

    private static void assertDuplicateFieldNameRejected(Runnable parse)
    {
        StructDefinitionException error = assertThrows(StructDefinitionException.class, parse::run);
        assertTrue(error.getMessage().contains("duplicated field name [id] in struct [x.S]"));
    }

    private static ByteArrayInputStream input(String json)
    {
        return new ByteArrayInputStream(json.getBytes(StandardCharsets.UTF_8));
    }
}
