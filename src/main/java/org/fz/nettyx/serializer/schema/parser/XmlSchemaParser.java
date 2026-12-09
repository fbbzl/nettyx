package org.fz.nettyx.serializer.schema.parser;

import lombok.AccessLevel;
import lombok.experimental.FieldDefaults;
import lombok.experimental.UtilityClass;
import org.fz.nettyx.exception.StructDefinitionException;
import org.fz.nettyx.exception.TypeJudgmentException;
import org.fz.nettyx.serializer.schema.SchemaDefinition;
import org.fz.nettyx.serializer.schema.SchemaDefinition.SchemaField;
import org.fz.nettyx.serializer.schema.SchemaContext.SchemaTypeRegister;
import org.w3c.dom.Element;
import org.w3c.dom.NamedNodeMap;
import org.w3c.dom.Node;
import org.xml.sax.EntityResolver;
import org.xml.sax.InputSource;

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

/**
 * Parses XML schema configuration:
 * <pre>{@code
 * <?xml version="1.0" encoding="UTF-8"?>
 * <!DOCTYPE structs PUBLIC "-//fbbzl//DTD Nettyx Struct Config 1.0//EN" "https://github.com/fbbzl/nettyx/dtd/struct-config.dtd">
 * <structs namespace="device">
 *     <struct name="Device" endian="LE">
 *         <int32_t name="id"/>
 *         <string name="name" length="16" charset="GBK"/>
 *         <bytes name="raw" length="4"/>
 *         <array name="values" array-length="10"><int32_t/></array>
 *         <ref name="gps" struct="geo.GpsPoint"/>
 *         <array name="tail" array-length="*"><uint8_t/></array>
 *     </struct>
 * </structs>
 * }</pre>
 * Load the schema that defines {@code geo.GpsPoint} alongside this one.
 * The optional DOCTYPE resolves to a bundled DTD that declares the built-in field tags.
 * An array contains one unnamed scalar or {@code <ref>} element. Its {@code array-length}
 * is a positive integer or {@code *} for an array at the end of the struct.
 * A registered scalar can also be used as a tag if its name is a valid XML element name
 * other than the reserved {@code ref}, {@code array}, and {@code field} names.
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

    SchemaFieldParser fieldParser = new SchemaFieldParser();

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
        String SCHEMA_REF          = Tag.SCHEMA;
        String LENGTH              = "length";
        String ARRAY_LENGTH        = "array-length";
        String CHARSET             = "charset";
        String LEGACY_ARRAY        = Tag.ARRAY;
        String LEGACY_COUNT        = "count";
    }

    public Map<String, SchemaDefinition> parse(String location, InputStream input)
    {
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            harden(factory);

            DocumentBuilder builder = factory.newDocumentBuilder();
            builder.setEntityResolver(schemaDtdResolver());

            Element schemasEl = builder.parse(input).getDocumentElement();
            if (!Tag.SCHEMAS.equals(schemasEl.getTagName()))
                throw new StructDefinitionException("root element must be <structs>, location: [" + location + "]");

            String namespace = requiredAttr(schemasEl, Attributes.NAMESPACE, location);

            Map<String, SchemaDefinition> schemas = new LinkedHashMap<>();
            for (Node child = schemasEl.getFirstChild(); child != null; child = child.getNextSibling()) {
                if (!(child instanceof Element schemaEl)) continue;
                if (!Tag.SCHEMA.equals(schemaEl.getTagName()))
                    throw new StructDefinitionException("only <struct> elements are allowed inside <structs>, found <"
                                                        + schemaEl.getTagName() + ">, location: [" + location + "]");
                SchemaDefinition schema = parseSchema(namespace, schemaEl, location);
                if (schemas.put(schema.fqName(), schema) != null)
                    throw new StructDefinitionException("duplicated struct [" + schema.fqName() + "], location: [" + location + "]");
            }
            return schemas;
        }
        catch (StructDefinitionException definitionError) {
            throw definitionError;
        }
        catch (Exception parseError) {
            throw new StructDefinitionException("failed to parse struct config, location: [" + location + "]", parseError);
        }
    }

    private SchemaDefinition parseSchema(String namespace, Element schemaEl, String location)
    {
        String    name      = requiredAttr(schemaEl, Attributes.NAME, location);
        ByteOrder byteOrder = parseEndian(attr(schemaEl, Attributes.ENDIAN), namespace + "." + name, location);

        List<SchemaField> fields = new ArrayList<>();
        for (Node child = schemaEl.getFirstChild(); child != null; child = child.getNextSibling()) {
            if (child instanceof Element fieldEl) fields.add(fieldParser.parse(fieldEl, namespace + "." + name, location));
        }

        return new SchemaDefinition(namespace, name, byteOrder, fields);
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
            validateArrayAttributes(arrayEl, source, Attributes.NAME, Attributes.ARRAY_LENGTH);
            String name        = requiredAttr(arrayEl, Attributes.NAME, source.location());
            String arrayLength = requiredAttr(arrayEl, Attributes.ARRAY_LENGTH, source.location());

            Element element = arrayElement(arrayEl, source);
            rejectLegacyArrayAttributes(element, source);
            String tag = element.getTagName();
            if (Tag.ARRAY.equals(tag) || Tag.LEGACY_FIELD.equals(tag))
                throw new StructDefinitionException(fieldError(element, "array elements must be scalars or <ref>", source));
            validateFieldContent(element, source, true);

            if (Tag.REF.equals(tag)) {
                validateArrayAttributes(element, source, Attributes.SCHEMA_REF);
                String schemaRef = requiredAttr(element, Attributes.SCHEMA_REF, source.location());
                return parseReferenceArray(name, schemaRef, arrayLength, source);
            }
            validateArrayAttributes(element, source);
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

        private static void validateArrayAttributes(Element element, FieldSource source, String... allowedAttributes)
        {
            NamedNodeMap attributes = element.getAttributes();
            List<String> allowed   = List.of(allowedAttributes);
            for (int i = 0; i < attributes.getLength(); i++) {
                String name = attributes.item(i).getNodeName();
                if (!allowed.contains(name))
                    throw new StructDefinitionException(fieldError(
                            element, "unexpected attribute [" + name + "] in array declaration", source));
            }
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
            return SchemaField.scalarField(name, SchemaTypeRegister.resolve(type));
        }

        private SchemaField parseScalarArray(String name, String type, String length, FieldSource source)
        {
            if ("string".equals(type) || "bytes".equals(type))
                throw definitionError("array element type [" + type + "] is not supported", name, source);

            Integer arrayLength = parseArrayLength(length, name, source);
            return SchemaField.scalarArray(name, SchemaTypeRegister.resolve(type), arrayLength, arrayLength == null);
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
