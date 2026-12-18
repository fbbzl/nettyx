package org.fz.nettyx.serializer.schema.parser;

import lombok.AccessLevel;
import lombok.experimental.FieldDefaults;
import lombok.experimental.UtilityClass;
import org.fz.nettyx.exception.StructDefinitionException;
import org.fz.nettyx.exception.TypeJudgmentException;
import org.fz.nettyx.serializer.schema.SchemaDefinition;
import org.fz.nettyx.serializer.schema.SchemaDefinition.SchemaField;
import org.fz.nettyx.serializer.schema.SchemaContext.SchemaTypeRegister;
import org.fz.nettyx.serializer.schema.type.BasicSchemaType;
import org.fz.nettyx.serializer.schema.type.SchemaType;
import org.w3c.dom.Element;
import org.w3c.dom.NamedNodeMap;
import org.w3c.dom.Node;
import org.xml.sax.EntityResolver;
import org.xml.sax.ErrorHandler;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;
import org.xml.sax.SAXParseException;

import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;
import java.io.InputStream;
import java.io.StringReader;
import java.nio.ByteOrder;
import java.nio.charset.Charset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Parses XML type and structure definitions.
 * <pre>{@code
 * <?xml version="1.0" encoding="UTF-8"?>
 * <!DOCTYPE structs PUBLIC "-//fbbzl//DTD Nettyx Struct Config 1.0//EN" "https://github.com/fbbzl/nettyx/dtd/struct-config.dtd">
 * <structs namespace="device">
 *     <Device endian="LE">
 *         <int32_t name="id"/>
 *         <string name="name" length="16" charset="GBK"/>
 *         <bytes name="raw" length="4"/>
 *         <array name="values" array-length="10"><int32_t/></array>
 *         <ref name="gps" struct="geo.GpsPoint"/>
 *         <array name="tail" array-length="*"><uint8_t/></array>
 *     </Device>
 * </structs>
 * }</pre>
 * Load the schema that defines {@code geo.GpsPoint} alongside this one.
 * The optional DOCTYPE resolves to a bundled DTD that declares the built-in field tags.
 * An array contains one unnamed scalar or {@code <ref>} element. Its {@code array-length}
 * is a positive integer or {@code *} for an array at the end of the struct.
 * Custom integers are declared in separate documents rooted at {@code <types>}, for example
 * {@code <types><uint24_t type="integer" length="3" signed="false"/></types>}.
 * All type documents are processed before any structure fields are resolved.
 *
 * @author fengbinbin
 * @version 1.0
 * @since 2026-08-16
 */
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class XmlSchemaParser
{

    public static final String DOCTYPE_PUBLIC_ID = "-//fbbzl//DTD Nettyx Struct Config 1.0//EN";
    public static final String DOCTYPE_SYSTEM_ID = "https://github.com/fbbzl/nettyx/dtd/struct-config.dtd";

    static final String DTD_RESOURCE = "org/fz/nettyx/serializer/schema/struct-config.dtd";

    /**
     * Reports every parser error to the caller as an exception. Without an explicit handler the JDK
     * falls back to one that prints each fatal error to {@code System.err} before the parse fails.
     */
    static final ErrorHandler PARSER_ERRORS = new ErrorHandler()
    {
        @Override
        public void warning(SAXParseException warning)
        {
        }

        @Override
        public void error(SAXParseException error) throws SAXException
        {
            throw error;
        }

        @Override
        public void fatalError(SAXParseException error) throws SAXException
        {
            throw error;
        }
    };

    /**
     * Defines structural and reserved element names.
     *
     * @author fengbinbin
     * @version 1.0
     * @since 2026-09-12
     */
    @UtilityClass
    private class Tag
    {
        private static final String SCHEMAS      = "structs";
        private static final String SCHEMA       = "struct";
        private static final String TYPES        = "types";
        private static final String REF          = "ref";
        private static final String ARRAY        = "array";
        private static final String LEGACY_FIELD = "field";
    }

    /**
     * Defines the attribute names recognized in an XML schema document.
     *
     * @author fengbinbin
     * @version 1.0
     * @since 2026-09-12
     */
    @UtilityClass
    private class Attributes
    {
        private static final
        String NAMESPACE           = "namespace";
        String NAME                = "name";
        String ENDIAN              = "endian";
        String TYPE                = "type";
        String SIGNED              = "signed";
        String SCHEMA_REF          = Tag.SCHEMA;
        String LENGTH              = "length";
        String ARRAY_LENGTH        = "array-length";
        String CHARSET             = "charset";
        String LEGACY_ARRAY        = Tag.ARRAY;
        String LEGACY_COUNT        = "count";
    }

    public Map<String, SchemaDefinition> parse(String location, InputStream input)
    {
        return parseAll(List.of(read(location, input)));
    }

    /** Reads one XML document without resolving any types or structure fields. */
    public DocumentSource read(String location, InputStream input)
    {
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            harden(factory);

            DocumentBuilder builder = factory.newDocumentBuilder();
            builder.setEntityResolver(schemaDtdResolver());
            builder.setErrorHandler(PARSER_ERRORS);

            Element root = builder.parse(input).getDocumentElement();
            if (!Tag.SCHEMAS.equals(root.getTagName()) && !Tag.TYPES.equals(root.getTagName()))
                throw new StructDefinitionException("root element must be <types> or <structs>, location: [" + location + "]");
            return new DocumentSource(location, root);
        }
        catch (StructDefinitionException definitionError) {
            throw definitionError;
        }
        catch (Exception parseError) {
            throw new StructDefinitionException("failed to parse struct config, location: [" + location + "]", parseError);
        }
    }

    /** Collects all custom types into a read-only table before parsing any structures. */
    public Map<String, SchemaDefinition> parseAll(List<DocumentSource> sources)
    {
        Map<String, SchemaType> types = new LinkedHashMap<>(SchemaTypeRegister.builtInTypes());
        for (DocumentSource source : sources) {
            if (Tag.TYPES.equals(source.root.getTagName())) parseTypes(source, types);
        }
        SchemaFieldParser fieldParser = new SchemaFieldParser(Map.copyOf(types));
        Map<String, SchemaDefinition> schemas = new LinkedHashMap<>();
        for (DocumentSource source : sources) {
            if (Tag.SCHEMAS.equals(source.root.getTagName())) parseSchemas(source, fieldParser, schemas);
        }
        return schemas;
    }

    private void parseTypes(DocumentSource source, Map<String, SchemaType> types)
    {
        validateAttributes(source.root, "location: [" + source.location + "]");
        Set<String> reserved = Set.of(Tag.TYPES, Tag.SCHEMAS, Tag.SCHEMA, Tag.REF, Tag.ARRAY,
                                      Tag.LEGACY_FIELD, "string", "bytes");
        for (Node child = source.root.getFirstChild(); child != null; child = child.getNextSibling()) {
            if (!(child instanceof Element typeEl)) {
                rejectValue(child, "type definitions", source.location);
                continue;
            }
            String name = typeEl.getTagName();
            if (reserved.contains(name) || types.containsKey(name))
                throw new StructDefinitionException("duplicated or reserved type [" + name + "], location: [" + source.location + "]");
            validateAttributes(typeEl, "location: [" + source.location + "]", Attributes.TYPE, Attributes.LENGTH, Attributes.SIGNED);
            for (Node content = typeEl.getFirstChild(); content != null; content = content.getNextSibling()) {
                if (content instanceof Element)
                    throw new StructDefinitionException("type definitions must be empty, location: [" + source.location + "]");
                rejectValue(content, "type definitions", source.location);
            }
            types.put(name, parseIntegerType(typeEl, source.location));
        }
    }

    private SchemaType parseIntegerType(Element typeEl, String location)
    {
        String family = requiredAttr(typeEl, Attributes.TYPE, location);
        if (!"integer".equals(family))
            throw new StructDefinitionException("unknown type family [" + family + "], location: [" + location + "]");
        String length = requiredAttr(typeEl, Attributes.LENGTH, location);
        String signed = requiredAttr(typeEl, Attributes.SIGNED, location);
        if (!"true".equals(signed) && !"false".equals(signed))
            throw new StructDefinitionException("invalid [signed] value [" + signed + "], location: [" + location + "]");
        try {
            return BasicSchemaType.integer(Integer.parseInt(length), Boolean.parseBoolean(signed));
        }
        catch (IllegalArgumentException error) {
            throw new StructDefinitionException("invalid integer [length] value [" + length + "], location: [" + location + "]", error);
        }
    }

    private void parseSchemas(DocumentSource source, SchemaFieldParser fieldParser, Map<String, SchemaDefinition> schemas)
    {
        validateAttributes(source.root, "location: [" + source.location + "]", Attributes.NAMESPACE);
        String namespace = requiredAttr(source.root, Attributes.NAMESPACE, source.location);
        for (Node child = source.root.getFirstChild(); child != null; child = child.getNextSibling()) {
            if (!(child instanceof Element schemaEl)) {
                rejectValue(child, "<structs>", source.location);
                continue;
            }
            if (Tag.TYPES.equals(schemaEl.getTagName()) || schemaEl.hasAttribute(Attributes.TYPE))
                throw new StructDefinitionException("type definitions must be inside a <types> root, location: [" + source.location + "]");
            validateAttributes(schemaEl, "location: [" + source.location + "]", Attributes.ENDIAN);
            SchemaDefinition schema = parseSchema(namespace, schemaEl, source.location, fieldParser);
            if (schemas.putIfAbsent(schema.fqName(), schema) != null)
                throw new StructDefinitionException("duplicated struct [" + schema.fqName() + "], location: [" + source.location + "]");
        }
    }

    private static void validateAttributes(Element element, String sourceDescription, String... allowedNames)
    {
        NamedNodeMap attributes = element.getAttributes();
        List<String> allowed = List.of(allowedNames);
        for (int i = 0; i < attributes.getLength(); i++) {
            String name = attributes.item(i).getNodeName();
            if (!allowed.contains(name))
                throw new StructDefinitionException("unexpected attribute [" + name + "] on <" + element.getTagName()
                                                    + ">, " + sourceDescription);
        }
    }

    private static void rejectValue(Node node, String definition, String location)
    {
        if (SchemaFieldParser.hasValue(node, true))
            throw new StructDefinitionException(definition + " cannot contain values, location: [" + location + "]");
    }

    private SchemaDefinition parseSchema(String namespace, Element schemaEl, String location, SchemaFieldParser fieldParser)
    {
        String    name      = schemaEl.getTagName();
        ByteOrder byteOrder = parseEndian(attr(schemaEl, Attributes.ENDIAN), namespace + "." + name, location);

        List<SchemaField> fields = new ArrayList<>();
        for (Node child = schemaEl.getFirstChild(); child != null; child = child.getNextSibling()) {
            if (child instanceof Element fieldEl) fields.add(fieldParser.parse(fieldEl, namespace + "." + name, location));
            else rejectValue(child, "struct [" + namespace + "." + name + "]", location);
        }

        return new SchemaDefinition(namespace, name, byteOrder, fields);
    }

    /** Holds a parsed document snapshot until both initialization phases complete. */
    public static final class DocumentSource
    {
        private final String location;
        private final Element root;

        private DocumentSource(String location, Element root)
        {
            this.location = location;
            this.root = root;
        }
    }

    private static ByteOrder parseEndian(String endian, String schemaName, String location)
    {
        if (endian == null) return ByteOrder.BIG_ENDIAN;

        return switch (endian.toUpperCase(Locale.ROOT)) {
            case "BE", "BIG_ENDIAN" -> ByteOrder.BIG_ENDIAN;
            case "LE", "LITTLE_ENDIAN" -> ByteOrder.LITTLE_ENDIAN;
            case "NATIVE" -> ByteOrder.nativeOrder();
            default -> throw new StructDefinitionException(
                    "unknown endian [" + endian + "] of struct [" + schemaName + "], location: [" + location + "]");
        };
    }

    private static String attr(Element element, String name)
    {
        String value = element.getAttribute(name);
        return value.isBlank() ? null : value.trim();
    }

    private static String requiredAttr(Element element, String name, String location)
    {
        String value = attr(element, name);
        if (value == null)
            throw new StructDefinitionException(
                    "element <" + element.getTagName() + "> missing required attribute [" + name + "], location: [" + location + "]");
        return value;
    }

    private static void harden(DocumentBuilderFactory factory) throws ParserConfigurationException
    {
        factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
        factory.setXIncludeAware(false);
        factory.setExpandEntityReferences(false);
    }

    /**
     * resolves the declared schema configuration DTD to the bundled one like mybatis mapper entity resolver,
     * any other external entity is blocked with an empty source
     */
    private static EntityResolver schemaDtdResolver()
    {
        return (publicId, systemId) -> {
            if (DOCTYPE_PUBLIC_ID.equals(publicId)
                || systemId != null && systemId.toLowerCase().endsWith("struct-config.dtd")) {
                InputStream dtd = Thread.currentThread().getContextClassLoader().getResourceAsStream(DTD_RESOURCE);
                if (dtd != null) return new InputSource(dtd);
            }
            return new InputSource(new StringReader(""));
        };
    }

    /**
     * Parses and validates field elements within a struct.
     *
     * @author fengbinbin
     * @version 1.0
     * @since 2026-11-21
     */
    private static final class SchemaFieldParser
    {
        private final Map<String, SchemaType> types;

        private SchemaFieldParser(Map<String, SchemaType> types)
        {
            this.types = types;
        }

        private SchemaType resolve(String name)
        {
            SchemaType type = types.get(name);
            if (type == null) throw new TypeJudgmentException("unknown scalar type [" + name + "] in struct config");
            return type;
        }

        SchemaField parse(Element fieldEl, String schemaName, String location)
        {
            FieldSource source = new FieldSource(schemaName, location);
            rejectLegacyArrayAttributes(fieldEl, source);
            try {
                if (Tag.ARRAY.equals(fieldEl.getTagName())) return parseArrayField(fieldEl, source);
                return parseSingleField(fieldEl, source);
            }
            catch (TypeJudgmentException error) {
                throw new StructDefinitionException(fieldError(fieldEl, error.getMessage(), source), error);
            }
        }

        private SchemaField parseSingleField(Element fieldEl, FieldSource source)
        {
            String  tag = fieldEl.getTagName();
            boolean ref = Tag.REF.equals(tag);
            if (Tag.LEGACY_FIELD.equals(tag) || fieldEl.hasAttribute(Attributes.TYPE))
                throw new StructDefinitionException(fieldError(
                        fieldEl, "use the field type as the element name instead of <field> or [type]", source));
            if (!ref && fieldEl.hasAttribute(Attributes.SCHEMA_REF))
                throw new StructDefinitionException(fieldError(fieldEl, "only <ref> can declare [struct]", source));
            if (fieldEl.hasAttribute(Attributes.ARRAY_LENGTH))
                throw new StructDefinitionException(fieldError(fieldEl, "only <array> can declare [array-length]", source));
            validateFieldAttributes(fieldEl, source, Attributes.NAME, Attributes.SCHEMA_REF, Attributes.LENGTH, Attributes.CHARSET);
            validateFieldContent(fieldEl, source, false);

            String name    = requiredAttr(fieldEl, Attributes.NAME, source.location());
            String length  = attr(fieldEl, Attributes.LENGTH);
            String charset = attr(fieldEl, Attributes.CHARSET);
            if (ref) return parseReference(name, requiredAttr(fieldEl, Attributes.SCHEMA_REF, source.location()),
                                           length, charset, source);

            return parseTypedField(name, tag, length, charset, source);
        }

        private SchemaField parseArrayField(Element arrayEl, FieldSource source)
        {
            validateFieldAttributes(arrayEl, source, Attributes.NAME, Attributes.ARRAY_LENGTH);
            String name        = requiredAttr(arrayEl, Attributes.NAME, source.location());
            String arrayLength = requiredAttr(arrayEl, Attributes.ARRAY_LENGTH, source.location());

            Element element = arrayElement(arrayEl, source);
            rejectLegacyArrayAttributes(element, source);
            String tag = element.getTagName();
            if (Tag.ARRAY.equals(tag) || Tag.LEGACY_FIELD.equals(tag))
                throw new StructDefinitionException(fieldError(element, "array elements must be scalars or <ref>", source));
            validateFieldContent(element, source, true);

            if (Tag.REF.equals(tag)) {
                validateFieldAttributes(element, source, Attributes.SCHEMA_REF);
                String schemaRef = requiredAttr(element, Attributes.SCHEMA_REF, source.location());
                return parseReferenceArray(name, schemaRef, arrayLength, source);
            }
            validateFieldAttributes(element, source);
            return parseScalarArray(name, tag, arrayLength, source);
        }

        private static Element arrayElement(Element arrayEl, FieldSource source)
        {
            Element element = null;
            for (Node child = arrayEl.getFirstChild(); child != null; child = child.getNextSibling()) {
                if (child instanceof Element type && element == null) element = type;
                else if (child instanceof Element || hasValue(child, true))
                    throw new StructDefinitionException(fieldError(arrayEl, "expected exactly one array element type", source));
            }
            if (element == null)
                throw new StructDefinitionException(fieldError(arrayEl, "expected exactly one array element type", source));
            return element;
        }

        private static void validateFieldAttributes(Element element, FieldSource source, String... allowedAttributes)
        {
            validateAttributes(element, "struct [" + source.schemaName() + "], location: [" + source.location() + "]",
                               allowedAttributes);
        }

        private static void rejectLegacyArrayAttributes(Element element, FieldSource source)
        {
            if (element.hasAttribute(Attributes.LEGACY_ARRAY) || element.hasAttribute(Attributes.LEGACY_COUNT))
                throw new StructDefinitionException(fieldError(
                        element, "replace legacy [array] or [count] with <array name=\"…\" array-length=\"…\">", source));
        }

        private static void validateFieldContent(Element fieldEl, FieldSource source, boolean arrayElement)
        {
            for (Node child = fieldEl.getFirstChild(); child != null; child = child.getNextSibling()) {
                if (child instanceof Element || hasValue(child, arrayElement))
                    throw new StructDefinitionException(fieldError(
                            fieldEl, "field elements cannot contain elements or values", source));
            }
        }

        private static boolean hasValue(Node node, boolean includeEntityReferences)
        {
            short type = node.getNodeType();
            return (includeEntityReferences && type == Node.ENTITY_REFERENCE_NODE)
                   || ((type == Node.TEXT_NODE || type == Node.CDATA_SECTION_NODE) && !node.getNodeValue().isBlank());
        }

        private static String fieldError(Element element, String message, FieldSource source)
        {
            return "element <" + element.getTagName() + "> of struct [" + source.schemaName() + "]: "
                   + message + ", location: [" + source.location() + "]";
        }

        private SchemaField parseReference(
                String name, String schemaRef, String length, String charset, FieldSource source)
        {
            if (length != null) throw definitionError("struct field can not declare [length]", name, source);
            if (charset != null) throw definitionError("struct field can not declare [charset]", name, source);
            return SchemaField.schemaField(name, schemaRef);
        }

        private SchemaField parseTypedField(String name, String type, String length, String charset, FieldSource source)
        {
            boolean string = "string".equals(type);
            if (charset != null && !string)
                throw definitionError("only string field can declare [charset]", name, source);

            if (string || "bytes".equals(type)) {
                if (length == null) throw definitionError(type + " field must declare [length]", name, source);
                int byteLength = parseLength(length, name, source);
                return string ? SchemaField.charField(name, byteLength, parseCharset(charset, name, source))
                              : SchemaField.bytesField(name, byteLength);
            }

            if (length != null) throw definitionError("scalar field can not declare [length]", name, source);
            return SchemaField.scalarField(name, resolve(type));
        }

        private SchemaField parseScalarArray(String name, String type, String length, FieldSource source)
        {
            if ("string".equals(type) || "bytes".equals(type))
                throw definitionError("array element type [" + type + "] is not supported", name, source);

            Integer arrayLength = parseArrayLength(length, name, source);
            return SchemaField.scalarArray(name, resolve(type), arrayLength, arrayLength == null);
        }

        private SchemaField parseReferenceArray(String name, String schemaRef, String length, FieldSource source)
        {
            Integer arrayLength = parseArrayLength(length, name, source);
            return SchemaField.schemaArray(name, schemaRef, arrayLength, arrayLength == null);
        }

        private Charset parseCharset(String charset, String fieldName, FieldSource source)
        {
            if (charset == null) return null;

            try {
                return Charset.forName(charset);
            }
            catch (Exception charsetError) {
                throw definitionError("unknown [charset] value [" + charset + "]", fieldName, source);
            }
        }

        private int parseLength(String length, String fieldName, FieldSource source)
        {
            try {
                int value = Integer.parseInt(length);
                if (value <= 0) throw new NumberFormatException("length must be positive");
                return value;
            }
            catch (NumberFormatException formatError) {
                throw definitionError("invalid [length] value [" + length + "]", fieldName, source);
            }
        }

        private Integer parseArrayLength(String length, String fieldName, FieldSource source)
        {
            if ("*".equals(length)) return null;

            try {
                int value = Integer.parseInt(length);
                if (value <= 0) throw new NumberFormatException("array length must be positive");
                return value;
            }
            catch (NumberFormatException formatError) {
                throw definitionError(
                        "invalid [array-length] value [" + length + "], use a positive integer or *", fieldName, source);
            }
        }

        private StructDefinitionException definitionError(
                String message, String fieldName, FieldSource source)
        {
            return new StructDefinitionException(
                    message + ", field [" + fieldName + "] of struct [" + source.schemaName() + "], location: ["
                    + source.location() + "]");
        }

        /**
         * Carries the enclosing struct name and source location for field errors.
         *
         * @author fengbinbin
         * @version 1.0
         * @since 2026-11-21
         */
        private record FieldSource(String schemaName, String location) {}
    }
}
