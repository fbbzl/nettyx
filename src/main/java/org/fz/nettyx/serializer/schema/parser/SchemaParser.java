package org.fz.nettyx.serializer.schema.parser;

import cn.hutool.core.text.CharSequenceUtil;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.fz.nettyx.exception.StructDefinitionException;
import org.fz.nettyx.serializer.schema.Schema;
import org.fz.nettyx.serializer.schema.Schema.SchemaField;
import org.fz.nettyx.serializer.schema.parser.SchemaFieldParser.FieldSource;

import java.io.InputStream;
import java.nio.ByteOrder;
import java.util.*;

/**
 * Shared validation and mapping for tree-based schema configuration formats.
 *
 * @author fengbinbin
 * @version 1.0
 * @since 2026-09-02
 */
interface SchemaParser
{

    String NAMESPACE_KEY = "namespace";
    String STRUCTS_KEY   = "structs";
    String NAME_KEY      = "name";
    String ENDIAN_KEY    = "endian";
    String FIELDS_KEY    = "fields";
    String TYPE_KEY      = "type";
    String STRUCT_KEY    = "struct";
    String LENGTH_KEY    = "length";
    String ARRAY_KEY     = "array";
    String CHARSET_KEY   = "charset";

    String ROOT_CONTEXT       = "root";
    String LOCATION_SEPARATOR = "], location: [";

    Set<String> ROOT_KEYS  = Set.of(NAMESPACE_KEY, STRUCTS_KEY);
    Set<String> SCHEMA_KEYS = Set.of(NAME_KEY, ENDIAN_KEY, FIELDS_KEY);
    Set<String> FIELD_KEYS = Set.of(NAME_KEY, TYPE_KEY, STRUCT_KEY, LENGTH_KEY, ARRAY_KEY, CHARSET_KEY);

    Map<String, Schema> parse(String location, InputStream input);

    default Map<String, Schema> parseTree(String location, JsonNode root)
    {
        ObjectNode rootObject = object(root, ROOT_CONTEXT, location);
        rejectUnknownKeys(rootObject, ROOT_KEYS, ROOT_CONTEXT, location);

        String    namespace = requiredText(rootObject, NAMESPACE_KEY, ROOT_CONTEXT, location);
        ArrayNode schemas   = arrayOrEmpty(rootObject.get(STRUCTS_KEY), "root field [structs]", location);

        SchemaFieldParser fieldParser = new SchemaFieldParser();
        Map<String, Schema> parsed    = new LinkedHashMap<>();
        for (int index = 0; index < schemas.size(); index++) {
            Schema schema = parseSchema(namespace, schemas.get(index), index, location, fieldParser);
            if (parsed.put(schema.fqName(), schema) != null)
                throw new StructDefinitionException("duplicated struct [" + schema.fqName() + LOCATION_SEPARATOR + location + "]");
        }
        return parsed;
    }

    private Schema parseSchema(String namespace, JsonNode node, int index, String location, SchemaFieldParser fieldParser)
    {
        String     context      = "struct at index [" + index + "]";
        ObjectNode schemaObject = object(node, context, location);
        rejectUnknownKeys(schemaObject, SCHEMA_KEYS, context, location);

        String    name      = requiredText(schemaObject, NAME_KEY, context, location);
        String    fqName    = namespace + "." + name;
        ByteOrder byteOrder = parseEndian(optionalText(schemaObject, ENDIAN_KEY, context, location), fqName, location);
        ArrayNode fields    = arrayOrEmpty(schemaObject.get(FIELDS_KEY), context + " field [fields]", location);

        List<SchemaField> parsedFields = new ArrayList<>();
        for (int fieldIndex = 0; fieldIndex < fields.size(); fieldIndex++)
            parsedFields.add(parseField(fields.get(fieldIndex), fieldIndex, fqName, location, fieldParser));

        return new Schema(namespace, name, byteOrder, parsedFields);
    }

    private SchemaField parseField(
            JsonNode node, int index, String schemaName, String location, SchemaFieldParser fieldParser)
    {
        String     context     = "field at index [" + index + "] of struct [" + schemaName + "]";
        ObjectNode fieldObject = object(node, context, location);
        rejectUnknownKeys(fieldObject, FIELD_KEYS, context, location);

        String name      = requiredText(fieldObject, NAME_KEY, context, location);
        String type      = optionalText(fieldObject, TYPE_KEY, context, location);
        String schemaRef = optionalText(fieldObject, STRUCT_KEY, context, location);
        String length    = optionalText(fieldObject, LENGTH_KEY, context, location);
        String array     = optionalText(fieldObject, ARRAY_KEY, context, location);
        String charset   = optionalText(fieldObject, CHARSET_KEY, context, location);

        return fieldParser.fromConfig(name, type, schemaRef, length, array, charset,
                                      new FieldSource(schemaName, location));
    }

    private static ObjectNode object(JsonNode node, String context, String location)
    {
        if (node instanceof ObjectNode object) return object;
        throw new StructDefinitionException(context + " must be an object, location: [" + location + "]");
    }

    private static ArrayNode array(JsonNode node, String context, String location)
    {
        if (node instanceof ArrayNode array) return array;
        throw new StructDefinitionException(context + " must be an array, location: [" + location + "]");
    }

    private static ArrayNode arrayOrEmpty(JsonNode node, String context, String location)
    {
        if (node == null || node.isNull()) return JsonNodeFactory.instance.arrayNode();
        return array(node, context, location);
    }

    private static void rejectUnknownKeys(ObjectNode node, Set<String> allowedKeys, String context, String location)
    {
        Iterator<String> keys = node.fieldNames();
        while (keys.hasNext()) {
            String key = keys.next();
            if (!allowedKeys.contains(key))
                throw new StructDefinitionException("unknown field [" + key + "] in " + context + ", location: [" + location + "]");
        }
    }

    private static String requiredText(ObjectNode node, String key, String context, String location)
    {
        String value = optionalText(node, key, context, location);
        if (value != null) return value;
        throw new StructDefinitionException(context + " missing required field [" + key + LOCATION_SEPARATOR + location + "]");
    }

    private static String optionalText(ObjectNode node, String key, String context, String location)
    {
        JsonNode value = node.get(key);
        if (value == null || value.isNull()) return null;
        if (!value.isValueNode())
            throw new StructDefinitionException(context + " field [" + key + "] must be a scalar value, location: [" + location + "]");

        String text = value.asText().trim();
        return CharSequenceUtil.emptyToNull(text);
    }

    static ByteOrder parseEndian(String endian, String schemaName, String location)
    {
        if (endian == null) return ByteOrder.BIG_ENDIAN;

        return switch (endian.toUpperCase(Locale.ROOT)) {
            case "BE", "BIG_ENDIAN" -> ByteOrder.BIG_ENDIAN;
            case "LE", "LITTLE_ENDIAN" -> ByteOrder.LITTLE_ENDIAN;
            case "NATIVE" -> ByteOrder.nativeOrder();
            default -> throw new StructDefinitionException(
                    "unknown endian [" + endian + "] of struct [" + schemaName + LOCATION_SEPARATOR + location + "]");
        };
    }

}
