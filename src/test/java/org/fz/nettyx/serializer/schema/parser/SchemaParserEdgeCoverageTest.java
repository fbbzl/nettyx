package org.fz.nettyx.serializer.schema.parser;

import org.fz.nettyx.exception.StructDefinitionException;
import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;

import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

/**
 * Checks that XML field definitions obey struct layout constraints.
 *
 * @author fengbinbin
 * @version 1.0
 * @since 2026-09-14
 */
public class SchemaParserEdgeCoverageTest
{
    @Test
    public void rejectsDuplicateFieldNames()
    {
        String xml = "<structs namespace=\"x\"><struct name=\"S\">"
                     + "<uint8_t name=\"id\"/><int32_t name=\"id\"/>"
                     + "</struct></structs>";

        assertDuplicateFieldNameRejected(() -> new XmlSchemaParser().parse("duplicate.xml", input(xml)));
    }

    @Test
    public void rejectsFieldAfterFlexibleArray()
    {
        String xml = """
                <structs namespace="x"><struct name="S">
                    <array name="payload" array-length="*"><uint8_t/></array>
                    %s
                </struct></structs>
                """;
        XmlSchemaParser parser = new XmlSchemaParser();
        for (String tail : new String[]{"<uint8_t name='checksum'/>",
                                        "<array name='checksum' array-length='*'><uint8_t/></array>"}) {
            ByteArrayInputStream stream = input(xml.formatted(tail));
            StructDefinitionException error = assertThrows(StructDefinitionException.class,
                    () -> parser.parse("tail.xml", stream));
            assertTrue(error.getMessage().contains("payload"));
            assertTrue(error.getMessage().contains("x.S"));
        }
    }

    private static void assertDuplicateFieldNameRejected(Runnable parse)
    {
        StructDefinitionException error = assertThrows(StructDefinitionException.class, parse::run);
        assertTrue(error.getMessage().contains("duplicated field name [id] in struct [x.S]"));
    }

    private static ByteArrayInputStream input(String xml)
    {
        return new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8));
    }
}
