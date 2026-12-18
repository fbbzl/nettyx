package org.fz.nettyx.serializer.schema.parser;

import org.fz.nettyx.exception.StructDefinitionException;
import org.fz.nettyx.serializer.schema.SchemaDefinition;
import org.fz.nettyx.serializer.schema.SchemaDefinition.SchemaField;
import org.fz.nettyx.serializer.schema.type.SchemaType;
import org.fz.nettyx.serializer.schema.SchemaContext.SchemaTypeRegister;
import org.junit.Test;
import org.xml.sax.EntityResolver;
import org.xml.sax.SAXException;
import org.xml.sax.SAXParseException;

import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.PrintStream;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

/**
 * Checks XML schema validation, field definitions, and bundled DTD resolution.
 *
 * @author fengbinbin
 * @version 1.0
 * @since 2026-09-14
 */
public class XmlSchemaParserTest {

    @Test
    public void declaredDoctypeLoadsBundledDtd() {
        Thread thread = Thread.currentThread();
        ClassLoader original = thread.getContextClassLoader();
        AtomicBoolean loaded = new AtomicBoolean();
        ClassLoader tracking = new ClassLoader(original) {
            @Override
            public InputStream getResourceAsStream(String name) {
                InputStream resource = super.getResourceAsStream(name);
                if (name.endsWith("/struct-config.dtd") && resource != null) loaded.set(true);
                return resource;
            }
        };
        List<String> doctypes = List.of(
                "<!DOCTYPE structs PUBLIC \"" + XmlSchemaParser.DOCTYPE_PUBLIC_ID
                + "\" \"" + XmlSchemaParser.DOCTYPE_SYSTEM_ID + "\">",
                "<!DOCTYPE structs SYSTEM \"nettyx-test:/STRUCT-CONFIG.DTD\">");
        try {
            thread.setContextClassLoader(tracking);
            for (String doctype : doctypes) {
                loaded.set(false);
                String xml = doctype + "<structs namespace='bundled'><S><bool name='v'/></S></structs>";
                assertNotNull(parse(xml).get("bundled.S"));
                assertTrue("Parsing must open the bundled DTD: " + doctype, loaded.get());
            }
        }
        finally {
            thread.setContextClassLoader(original);
        }
    }

    @Test
    public void parsesNativeEndianAndRejectsInvalidXmlDefinitions()
    {
        String valid = "<structs namespace=\"x\"><S endian=\"NATIVE\">"
                       + "<int32_t name=\"v\"/><string name=\"text\" length=\"4\" charset=\"UTF-8\"/>"
                       + "<bytes name=\"raw\" length=\"2\"/>"
                       + "<array name=\"values\" array-length=\"*\"><int32_t/></array>"
                       + "</S></structs>";
        assertEquals(1, parse(valid).size());

        String[] invalid = {
                "<wrong namespace=\"x\"/>",
                "<structs><S/></structs>",
                "<structs namespace=\"x\"><S endian=\"middle\"/></structs>",
                "<structs namespace=\"x\"><S/><S/></structs>",
                "<structs namespace=\"x\"><S><ref name=\"f\" struct=\"P\" length=\"1\"/></S></structs>",
                "<structs namespace=\"x\"><S><ref name=\"f\" struct=\"P\" charset=\"UTF-8\"/></S></structs>",
                "<structs namespace=\"x\"><S><char name=\"f\" length=\"1\"/></S></structs>",
                "<structs namespace=\"x\"><S><byte name=\"f\" length=\"1\"/></S></structs>",
                "<structs namespace=\"x\"><S><bytes name=\"f\" length=\"1\" charset=\"UTF-8\"/></S></structs>",
                "<structs namespace=\"x\"><S><bytes name=\"f\"/></S></structs>",
                "<structs namespace=\"x\"><S><int32_t name=\"f\" length=\"1\"/></S></structs>",
                "<structs namespace=\"x\"><S><string name=\"f\" length=\"0\"/></S></structs>",
                "<structs namespace=\"x\"><S><int32_t/></S></structs>"
        };
        for (String xml : invalid)
            assertThrows(StructDefinitionException.class, () -> parse(xml));
    }

    @Test
    public void rejectsUnexpectedAttributesOnStructsRoot()
    {
        StructDefinitionException error = assertThrows(StructDefinitionException.class,
                () -> parse("<structs namespace='x' endian='LE'><S/></structs>"));
        assertTrue(error.getMessage().contains("unexpected attribute [endian]"));
        assertTrue(error.getMessage().contains("<structs>"));
        assertTrue(error.getMessage().contains("edge.xml"));
    }

    @Test
    public void rejectsUnexpectedFieldAttributesWithStructAndLocation()
    {
        for (String field : List.of(
                "<int32_t name='v' signed='false'/>",
                "<string name='v' length='4' charste='UTF-8'/>",
                "<bytes name='v' length='4' padding='0'/>",
                "<ref name='v' struct='Child' signed='false'/>",
                "<array name='v' array-length='2' until='end'><int32_t/></array>",
                "<array name='v' array-length='2'><int32_t signed='false'/></array>",
                "<array name='v' array-length='2'><ref struct='Child' signed='false'/></array>")) {
            StructDefinitionException error = assertThrows(field, StructDefinitionException.class,
                    () -> parseStruct(field));
            assertTrue(error.getMessage().contains("unexpected attribute ["));
            assertTrue(error.getMessage().contains(" on <"));
            assertTrue(error.getMessage().contains("struct [x.S]"));
            assertTrue(error.getMessage().contains("location: [edge.xml]"));
        }
    }

    @Test
    public void rejectsValuesBetweenStructsAndFields()
    {
        for (String value : List.of("42", "<![CDATA[42]]>")) {
            StructDefinitionException root = assertThrows(StructDefinitionException.class,
                    () -> parse("<structs namespace='x'>" + value + "<S/></structs>"));
            assertTrue(root.getMessage().contains("<structs> cannot contain values"));
            assertTrue(root.getMessage().contains("location: [edge.xml]"));

            StructDefinitionException struct = assertThrows(StructDefinitionException.class,
                    () -> parseStruct(value + "<int32_t name='v'/>"));
            assertTrue(struct.getMessage().contains("struct [x.S] cannot contain values"));
            assertTrue(struct.getMessage().contains("location: [edge.xml]"));
        }
    }

    @Test
    public void acceptsWhitespaceCommentsAndBlankCdataBetweenStructsAndFields()
    {
        String xml = """
                <structs namespace='x'>
                    <!-- Struct declarations can be separated by comments. -->
                    <![CDATA[  ]]>
                    <S>
                        <!-- Field declarations can be separated by comments. -->
                        <![CDATA[  ]]>
                        <int32_t name='v'/>
                    </S>
                </structs>
                """;
        assertEquals("v", parse(xml).get("x.S").fields().getFirst().name());
    }

    @Test
    public void readsArrayTypesAndLengths()
    {
        SchemaDefinition schema = parseStruct("""
                <array name='values' array-length='3'>
                    <!-- The outer element defines the name. -->
                    <int16_t/>
                </array>
                <array name='points' array-length='*'><ref struct='Point'/></array>
                """);
        List<SchemaField> fields = schema.fields();
        assertEquals(List.of("values", "points"), fields.stream().map(SchemaField::name).toList());
        assertSame(SchemaTypeRegister.resolve("int16_t"), fields.get(0).scalarType());
        assertEquals(Integer.valueOf(3), fields.get(0).length());
        assertEquals("Point", fields.get(1).schemaRef());
        assertTrue(fields.get(1).flexible());
    }

    @Test
    public void rejectsInvalidArrayLengths()
    {
        for (String length : List.of("0", "-1", "bad", "2147483648")) {
            String field = "<array name='v' array-length='" + length + "'><int16_t/></array>";
            StructDefinitionException error = assertThrows(field, StructDefinitionException.class,
                    () -> parseStruct(field));
            assertTrue(error.getMessage().contains("invalid [array-length] value [" + length + "]"));
        }
    }

    @Test
    public void rejectsAmbiguousOrUnsupportedArrayDeclarations()
    {
        for (String field : List.of(
                "<array array-length='2'><int16_t/></array>",
                "<array name='v'><int16_t/></array>",
                "<array name='v' array-length=' '/>",
                "<array name='v' array-length='2' until='end'><int16_t/></array>",
                "<array name='v' array-length='2'/>",
                "<array name='v' array-length='2'><int16_t/><int32_t/></array>",
                "<array name='v' array-length='2'><int16_t/>value</array>",
                "<array name='v' array-length='2'><int16_t name='other'/></array>",
                "<array name='v' array-length='2'><int16_t>value</int16_t></array>",
                "<array name='v' array-length='2'><ref struct='Point' name='other'/></array>",
                "<array name='v' array-length='2'><ref/></array>",
                "<array name='v' array-length='2'><bytes length='2'/></array>",
                "<array name='v' array-length='2'><unknown_scalar/></array>",
                "<array name='v' array-length='2'><array name='inner' array-length='2'><int16_t/></array></array>")) {
            assertThrows(field, StructDefinitionException.class, () -> parseStruct(field));
        }
    }

    @Test
    public void rejectsUnsupportedArrayElementTypes()
    {
        StructDefinitionException legacy = assertThrows(StructDefinitionException.class,
                () -> parseStruct("<array name='v' array-length='2'><field type='int16_t'/></array>"));
        assertTrue(legacy.getMessage().contains("array elements must be scalars or <ref>"));

        for (String tag : List.of("string", "bytes")) {
            String field = "<array name='v' array-length='2'><" + tag + "/></array>";
            StructDefinitionException error = assertThrows(field, StructDefinitionException.class,
                    () -> parseStruct(field));
            assertTrue(error.getMessage().contains("array element type [" + tag + "] is not supported"));
        }
    }

    @Test
    public void rejectsEntityReferencesAsArrayElementValues()
    {
        String xml = """
                <!DOCTYPE structs [<!ENTITY value '42'>]>
                <structs namespace='x'><S>
                    <array name='v' array-length='2'><int16_t>&value;</int16_t></array>
                </S></structs>
                """;
        StructDefinitionException error = assertThrows(StructDefinitionException.class, () -> parse(xml));
        assertTrue(error.getMessage().contains("field elements cannot contain elements or values"));
    }

    @Test
    public void rejectsLegacyArrayAttributesWithMigrationMessage()
    {
        for (String field : List.of(
                "<int16_t name='v' array='3'/>",
                "<int16_t name='v' count='2'/>",
                "<array name='v' count='3'><int16_t/></array>",
                "<array name='v' count='3' array-length='3'><int16_t/></array>",
                "<array name='v' array-length='3'><int16_t array='3'/></array>")) {
            StructDefinitionException error = assertThrows(field, StructDefinitionException.class,
                    () -> parseStruct(field));
            assertTrue(error.getMessage().contains("<array name=\"…\" array-length=\"…\">"));
        }
    }

    @Test
    public void rejectsArrayLengthOutsideArrayDeclaration()
    {
        for (String field : List.of(
                "<int16_t name='v' array-length='3'/>",
                "<ref name='v' struct='Point' array-length='3'/>")) {
            StructDefinitionException error = assertThrows(field, StructDefinitionException.class,
                    () -> parseStruct(field));
            assertTrue(error.getMessage().contains("only <array> can declare [array-length]"));
        }
        for (String element : List.of("<int16_t array-length='3'/>", "<ref struct='Point' array-length='3'/>")) {
            String field = "<array name='v' array-length='3'>" + element + "</array>";
            StructDefinitionException error = assertThrows(field, StructDefinitionException.class,
                    () -> parseStruct(field));
            assertTrue(error.getMessage().contains("unexpected attribute [array-length]"));
        }
    }

    @Test
    public void readsFieldElementsInDocumentOrder()
    {
        String xml = """
                <structs namespace="x">
                    <S>
                        <int32_t name="first"></int32_t>
                        <!-- Field declarations can be separated by comments. -->
                        <uint8_t name="count"/>
                    </S>
                </structs>
                """;

        List<SchemaField> fields = parse(xml).get("x.S").fields();
        assertEquals(List.of("first", "count"), fields.stream().map(SchemaField::name).toList());
    }

    @Test
    public void rejectsLegacyFieldSyntaxAndTypeAttributes()
    {
        for (String field : List.of("<field name='v' type='int32_t'/>", "<int32_t name='v' type=''/>")) {
            StructDefinitionException rejected = assertThrows(StructDefinitionException.class, () -> parseStruct(field));
            assertTrue(rejected.getMessage().contains("use the field type as the element name"));
        }
    }

    @Test
    public void rejectsMisplacedFieldsAndValues()
    {
        String wrappedStruct = "<structs namespace='x'><wrapper><S/></wrapper></structs>";
        assertThrows(StructDefinitionException.class, () -> parse(wrappedStruct));
        for (String field : List.of("<int32_t name='v'><uint8_t name='nested'/></int32_t>",
                                    "<int32_t name='v'>42</int32_t>", "<ref name='child'/>")) {
            assertThrows(StructDefinitionException.class, () -> parseStruct(field));
        }
    }

    @Test
    public void resolvesCountAsXmlDefinedScalarTag()
    {
        XmlSchemaParser parser = new XmlSchemaParser();
        String types = "<types><count type='integer' length='1' signed='false'/></types>";
        String structs = """
                <structs namespace='x'><S>
                    <count name='v'/>
                    <array name='values' array-length='3'><count/></array>
                </S></structs>
                """;
        List<SchemaField> fields = parser.parseAll(List.of(
                parser.read("structs.xml", new ByteArrayInputStream(structs.getBytes(StandardCharsets.UTF_8))),
                parser.read("types.xml", new ByteArrayInputStream(types.getBytes(StandardCharsets.UTF_8)))))
                .get("x.S").fields();
        SchemaType scalar = SchemaTypeRegister.resolve("uint8_t");
        assertSame(scalar, fields.get(0).scalarType());
        assertSame(scalar, fields.get(1).scalarType());
    }

    @Test
    public void wrapsMalformedXmlWithItsLocationAndCause()
    {
        StructDefinitionException failure = assertThrows(StructDefinitionException.class,
                () -> parse("<structs namespace='x'><S></structs>"));
        assertTrue(failure.getMessage().contains("edge.xml"));
        assertTrue(failure.getCause() instanceof SAXParseException);
    }

    @Test
    public void ignoresWhitespaceAndCommentsInFieldsButRejectsCdataValues()
    {
        SchemaDefinition parsed = parseStruct("<int32_t name='v'>  <!-- comment --><![CDATA[  ]]></int32_t>");
        assertEquals("v", parsed.fields().getFirst().name());

        StructDefinitionException rejected = assertThrows(StructDefinitionException.class,
                () -> parseStruct("<int32_t name='v'><![CDATA[42]]></int32_t>"));
        assertTrue(rejected.getMessage().contains("field elements cannot contain elements or values"));
    }

    @Test
    public void missingBundledDtdDoesNotFallBackToExternalLookup()
    {
        Thread thread = Thread.currentThread();
        ClassLoader original = thread.getContextClassLoader();
        ClassLoader withoutDtd = new ClassLoader(original) {
            @Override
            public InputStream getResourceAsStream(String name)
            {
                return name.equals(XmlSchemaParser.DTD_RESOURCE) ? null : super.getResourceAsStream(name);
            }
        };
        String xml = """
                <!DOCTYPE structs SYSTEM "nettyx-test:/struct-config.dtd">
                <structs namespace="x"><S/></structs>
                """;
        try {
            thread.setContextClassLoader(withoutDtd);
            assertNotNull(parse(xml).get("x.S"));
        }
        finally {
            thread.setContextClassLoader(original);
        }
    }

    @Test
    public void dtdResolverSuppliesEmptyInputForAbsentOrUnrecognizedIdentifiers() throws Exception
    {
        // The SAX parser only invokes the resolver when an external identifier is present.
        Method resolverFactory = XmlSchemaParser.class.getDeclaredMethod("schemaDtdResolver");
        resolverFactory.setAccessible(true);
        EntityResolver resolver = (EntityResolver) resolverFactory.invoke(null);
        assertEquals(-1, resolver.resolveEntity(null, null).getCharacterStream().read());
        assertEquals(-1, resolver.resolveEntity(null, "nettyx-test:/unrecognized.dtd").getCharacterStream().read());
    }

    @Test
    public void rejectsProvidersThatCannotApplyParserSettings()
    {
        String property = DocumentBuilderFactory.class.getName();
        String original = System.getProperty(property);
        try {
            System.setProperty(property, DocumentBuilderFactory.newDefaultInstance().getClass().getName());
            assertEquals("v", parseStruct("<bool name='v'/>").fields().getFirst().name());

            System.setProperty(property, LimitedDocumentBuilderFactory.class.getName());
            StructDefinitionException error = assertThrows(StructDefinitionException.class,
                    () -> parseStruct("<bool name='v'/>"));
            assertTrue(error.getMessage().contains("edge.xml"));
            assertTrue(error.getCause() instanceof ParserConfigurationException);
            assertEquals("Feature unsupported by test provider", error.getCause().getMessage());
        }
        finally {
            if (original == null) System.clearProperty(property);
            else System.setProperty(property, original);
        }
    }

    @Test
    public void distinguishesUnknownTagsFromStructReferences()
    {
        StructDefinitionException unknown = assertThrows(StructDefinitionException.class,
                () -> parseStruct("<unknown_scalar name='v'/>"));
        assertTrue(unknown.getMessage().contains("<unknown_scalar>"));
        assertTrue(unknown.getMessage().contains("x.S"));

        StructDefinitionException misplaced = assertThrows(StructDefinitionException.class,
                () -> parseStruct("<int32_t name='v' struct='Child'/>"));
        assertTrue(misplaced.getMessage().contains("only <ref> can declare [struct]"));
    }

    @Test
    public void malformedXmlFailsWithoutWritingToStandardError()
    {
        PrintStream original = System.err;
        ByteArrayOutputStream stderr = new ByteArrayOutputStream();
        try {
            System.setErr(new PrintStream(stderr, true, StandardCharsets.UTF_8));
            StructDefinitionException error = assertThrows(StructDefinitionException.class,
                    () -> parse("<structs namespace='x'><S></structs>"));
            assertTrue(error.getCause() instanceof SAXParseException);
        }
        finally {
            System.setErr(original);
        }
        assertEquals("", stderr.toString(StandardCharsets.UTF_8));
    }

    @Test
    public void parserErrorsAreRethrownAndWarningsIgnored() throws SAXException
    {
        SAXParseException error = new SAXParseException("expected", null, "edge.xml", 3, 7);
        assertSame(error, assertThrows(SAXParseException.class, () -> XmlSchemaParser.PARSER_ERRORS.error(error)));
        assertSame(error, assertThrows(SAXParseException.class, () -> XmlSchemaParser.PARSER_ERRORS.fatalError(error)));
        XmlSchemaParser.PARSER_ERRORS.warning(error);
    }

    public static final class LimitedDocumentBuilderFactory extends DocumentBuilderFactory
    {
        private final DocumentBuilderFactory delegate = DocumentBuilderFactory.newDefaultInstance();

        @Override
        public DocumentBuilder newDocumentBuilder()
        {
            throw new AssertionError("Parser must not be created after configuration fails");
        }

        @Override
        public void setAttribute(String name, Object value)
        {
            delegate.setAttribute(name, value);
        }

        @Override
        public Object getAttribute(String name)
        {
            return delegate.getAttribute(name);
        }

        @Override
        public void setFeature(String name, boolean value) throws ParserConfigurationException
        {
            throw new ParserConfigurationException("Feature unsupported by test provider");
        }

        @Override
        public boolean getFeature(String name) throws ParserConfigurationException
        {
            return delegate.getFeature(name);
        }
    }

    private static SchemaDefinition parseStruct(String fields)
    {
        return parse("<structs namespace='x'><S>" + fields + "</S></structs>").get("x.S");
    }

    private static Map<String, SchemaDefinition> parse(String xml)
    {
        return new XmlSchemaParser().parse("edge.xml", new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8)));
    }
}
