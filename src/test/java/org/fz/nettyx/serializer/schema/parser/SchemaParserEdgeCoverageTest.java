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
                      + "{\"name\":\"Point\",\"endian\":\"NATIVE\",\"fields\":[{\"name\":\"x\",\"type\":\"CInt\"}]},"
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
        assertParseError("{\"namespace\":\"x\",\"structs\":[{\"name\":\"S\",\"fields\":[{\"type\":\"CInt\"}]}]}");
        assertParseError("{\"namespace\":\"x\",\"structs\":[{\"name\":\"S\",\"fields\":\"not-an-array\"}]}");
        assertParseError("{\"namespace\":\"x\",\"structs\":[{\"name\":\"S\",\"fields\":[{\"name\":\"f\",\"type\":[] }]}]}");
    }

    @Test
    public void rejectsInvalidFieldCombinationsAndValues()
    {
        String[] invalid = {
                "{\"name\":\"f\"}",
                "{\"name\":\"f\",\"type\":\"CInt\",\"struct\":\"P\"}",
                "{\"name\":\"f\",\"struct\":\"P\",\"charset\":\"UTF-8\"}",
                "{\"name\":\"f\",\"struct\":\"P\",\"length\":\"1\"}",
                "{\"name\":\"f\",\"type\":\"char\"}",
                "{\"name\":\"f\",\"type\":\"char\",\"length\":\"1\",\"array\":\"1\"}",
                "{\"name\":\"f\",\"type\":\"byte\"}",
                "{\"name\":\"f\",\"type\":\"byte\",\"length\":\"1\",\"array\":\"1\"}",
                "{\"name\":\"f\",\"type\":\"CInt\",\"charset\":\"UTF-8\"}",
                "{\"name\":\"f\",\"type\":\"CInt\",\"length\":\"1\"}",
                "{\"name\":\"f\",\"type\":\"char\",\"length\":\"0\"}",
                "{\"name\":\"f\",\"type\":\"CInt\",\"array\":\"0\"}",
                "{\"name\":\"f\",\"type\":\"char\",\"length\":\"1\",\"charset\":\"no-such-charset\"}",
                "{\"name\":\"f\",\"type\":\"CInt\",\"array\":\"no\"}",
                "{\"name\":\"f\",\"type\":\"CInt\",\"array\":\"*\",\"extra\":1}"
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
                      + "{\"name\":\"id\",\"type\":\"CuChar\"},"
                      + "{\"name\":\"id\",\"type\":\"CInt\"}]}]}";
        String yaml = """
                namespace: x
                structs:
                  - name: S
                    fields:
                      - name: id
                        type: CuChar
                      - name: id
                        type: CInt
                """;
        String xml = "<structs namespace=\"x\"><struct name=\"S\">"
                     + "<field name=\"id\" type=\"CuChar\"/><field name=\"id\" type=\"CInt\"/>"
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
                    <field name="payload" type="CuChar" array="*"/>
                    <field name="checksum" type="CuChar" %s/>
                </struct></structs>
                """;
        for (String tail : new String[]{"", "array=\"*\""}) {
            StructDefinitionException error = assertThrows(StructDefinitionException.class,
                    () -> new XmlSchemaParser().parse("tail.xml", input(xml.formatted(tail))));
            assertTrue(error.getMessage().contains("payload"));
            assertTrue(error.getMessage().contains("x.S"));
        }
    }

    @Test
    public void acceptsExplicitCharset()
    {
        String json = "{\"namespace\":\"x\",\"structs\":[{\"name\":\"S\",\"fields\":["
                      + "{\"name\":\"text\",\"type\":\"char\",\"length\":\"4\",\"charset\":\"UTF-16\"}]}]}";
        assertEquals(1, new JsonSchemaParser().parse("charset.json", input(json)).size());
    }

    private static void assertParseError(String json)
    {
        assertThrows(StructDefinitionException.class,
                     () -> new JsonSchemaParser().parse("edge.json", input(json)));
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
