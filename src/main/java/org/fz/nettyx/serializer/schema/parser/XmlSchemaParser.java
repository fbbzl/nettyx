package org.fz.nettyx.serializer.schema.parser;

import lombok.AccessLevel;
import lombok.experimental.FieldDefaults;
import lombok.experimental.UtilityClass;
import org.fz.nettyx.exception.StructDefinitionException;
import org.fz.nettyx.exception.TypeJudgmentException;
import org.fz.nettyx.serializer.schema.Schema;
import org.fz.nettyx.serializer.schema.Schema.SchemaField;
import org.fz.nettyx.serializer.schema.parser.SchemaFieldParser.FieldSource;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.xml.sax.EntityResolver;
import org.xml.sax.InputSource;

import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import java.io.InputStream;
import java.io.StringReader;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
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
 *         <int32_t name="values" array="10"/>
 *         <ref name="gps" struct="geo.GpsPoint"/>
 *         <uint8_t name="tail" array="*"/>
 *     </struct>
 * </structs>
 * }</pre>
 * Load the schema that defines {@code geo.GpsPoint} alongside this one.
 * The optional DOCTYPE resolves to a bundled DTD that declares the built-in field tags.
 * A registered scalar can also be used as a tag if its name is a valid XML element name
 * other than the reserved {@code ref} and {@code field} names.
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
        String NAMESPACE = "namespace";
        String NAME       = "name";
        String ENDIAN     = "endian";
        String TYPE       = "type";
        String SCHEMA_REF = Tag.SCHEMA;
        String LENGTH     = "length";
        String ARRAY      = "array";
        String CHARSET    = "charset";
    }

    public Map<String, Schema> parse(String location, InputStream input)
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

            Map<String, Schema> schemas = new LinkedHashMap<>();
            for (Node child = schemasEl.getFirstChild(); child != null; child = child.getNextSibling()) {
                if (!(child instanceof Element schemaEl)) continue;
                if (!Tag.SCHEMA.equals(schemaEl.getTagName()))
                    throw new StructDefinitionException("only <struct> elements are allowed inside <structs>, found <"
                                                        + schemaEl.getTagName() + ">, location: [" + location + "]");
                Schema schema = parseSchema(namespace, schemaEl, location);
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

    private Schema parseSchema(String namespace, Element schemaEl, String location)
    {
        String    name      = requiredAttr(schemaEl, Attributes.NAME, location);
        ByteOrder byteOrder = SchemaParser.parseEndian(attr(schemaEl, Attributes.ENDIAN), namespace + "." + name, location);

        List<SchemaField> fields = new ArrayList<>();
        for (Node child = schemaEl.getFirstChild(); child != null; child = child.getNextSibling()) {
            if (child instanceof Element fieldEl) fields.add(parseField(fieldEl, namespace + "." + name, location));
        }

        return new Schema(namespace, name, byteOrder, fields);
    }

    private SchemaField parseField(Element fieldEl, String schemaName, String location)
    {
        String tag = fieldEl.getTagName();
        if (Tag.LEGACY_FIELD.equals(tag) || fieldEl.hasAttribute(Attributes.TYPE))
            throw new StructDefinitionException(fieldError(
                    tag, "use the field type as the element name instead of <field> or [type]", schemaName, location));
        if (!Tag.REF.equals(tag) && fieldEl.hasAttribute(Attributes.SCHEMA_REF))
            throw new StructDefinitionException(fieldError(tag, "only <ref> can declare [struct]", schemaName, location));
        validateFieldContent(fieldEl, schemaName, location);

        String name      = requiredAttr(fieldEl, Attributes.NAME, location);
        boolean ref      = Tag.REF.equals(tag);
        String schemaRef = ref ? requiredAttr(fieldEl, Attributes.SCHEMA_REF, location) : null;
        String length    = attr(fieldEl, Attributes.LENGTH);
        String array     = attr(fieldEl, Attributes.ARRAY);
        String charset   = attr(fieldEl, Attributes.CHARSET);

        try {
            return fieldParser.fromConfig(name, ref ? null : tag, schemaRef, length, array, charset,
                                          new FieldSource(schemaName, location));
        }
        catch (TypeJudgmentException error) {
            throw new StructDefinitionException(fieldError(tag, error.getMessage(), schemaName, location), error);
        }
    }

    private static void validateFieldContent(Element fieldEl, String schemaName, String location)
    {
        for (Node child = fieldEl.getFirstChild(); child != null; child = child.getNextSibling()) {
            short nodeType = child.getNodeType();
            if (nodeType == Node.ELEMENT_NODE || ((nodeType == Node.TEXT_NODE || nodeType == Node.CDATA_SECTION_NODE)
                                                 && !child.getNodeValue().isBlank()))
                throw new StructDefinitionException(fieldError(
                        fieldEl.getTagName(), "field elements cannot contain elements or values", schemaName, location));
        }
    }

    private static String fieldError(String tag, String message, String schemaName, String location)
    {
        return "element <" + tag + "> of struct [" + schemaName + "]: " + message + ", location: [" + location + "]";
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

    private static void harden(DocumentBuilderFactory factory)
    {
        try {
            factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
            factory.setXIncludeAware(false);
            factory.setExpandEntityReferences(false);
        }
        catch (Exception ignored) {
            // Keep parsing if the XML provider rejects a setting. The resolver still limits external lookups.
        }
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
}
