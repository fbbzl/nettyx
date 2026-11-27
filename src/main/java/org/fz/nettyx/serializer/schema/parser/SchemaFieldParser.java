package org.fz.nettyx.serializer.schema.parser;

import org.fz.nettyx.exception.StructDefinitionException;
import org.fz.nettyx.serializer.basic.Basic;
import org.fz.nettyx.serializer.schema.Schema.SchemaField;
import org.fz.nettyx.serializer.schema.type.BasicTypeResolver;

import java.nio.charset.Charset;

/**
 * Builds schema fields from configuration values shared by the XML, JSON, and YAML parsers.
 */
final class SchemaFieldParser
{
    SchemaField fromConfig(
            String name,
            String type,
            String schemaRef,
            String length,
            String array,
            String charset,
            FieldSource source)
    {
        validateFieldAttributes(name, type, schemaRef, length, array, charset, source);

        if (schemaRef != null) {
            if (array == null) return SchemaField.schemaField(name, schemaRef);
            Integer arrayLength = parseArrayLength(array, name, source);
            return SchemaField.schemaArray(name, schemaRef, arrayLength, arrayLength == null);
        }

        return switch (type) {
            case "char" -> SchemaField.charField(name, parseLength(length, name, source),
                                                 parseCharset(charset, name, source));
            case "byte" -> SchemaField.bytesField(name, parseLength(length, name, source));
            default -> {
                Class<? extends Basic<?>> basicType = BasicTypeResolver.resolve(type);
                if (array == null) yield SchemaField.basicField(name, basicType);
                Integer arrayLength = parseArrayLength(array, name, source);
                yield SchemaField.basicArray(name, basicType, arrayLength, arrayLength == null);
            }
        };
    }

    private void validateFieldAttributes(
            String name,
            String type,
            String schemaRef,
            String length,
            String array,
            String charset,
            FieldSource source)
    {
        boolean hasSchemaRef = schemaRef != null;
        if ((type != null) == hasSchemaRef)
            throw definitionError("field must declare exactly one of [type] or [struct]", name, source);

        if (hasSchemaRef) {
            if (length != null) throw definitionError("struct field can not declare [length]", name, source);
            if (charset != null) throw definitionError("struct field can not declare [charset]", name, source);
            return;
        }

        if (charset != null && !"char".equals(type))
            throw definitionError("only char field can declare [charset]", name, source);

        switch (type) {
            case "char", "byte" -> {
                if (length == null) throw definitionError(type + " field must declare [length]", name, source);
                if (array != null) throw definitionError(type + " field can not declare [array]", name, source);
            }
            default -> {
                if (length != null) throw definitionError("basic field can not declare [length]", name, source);
            }
        }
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
            int value = Integer.parseInt(length.trim());
            if (value <= 0) throw new NumberFormatException("length must be positive");
            return value;
        }
        catch (NumberFormatException formatError) {
            throw definitionError("invalid [length] value [" + length + "]", fieldName, source);
        }
    }

    private Integer parseArrayLength(String array, String fieldName, FieldSource source)
    {
        if ("*".equals(array.trim())) return null;

        try {
            int value = Integer.parseInt(array.trim());
            if (value <= 0) throw new NumberFormatException("array length must be positive");
            return value;
        }
        catch (NumberFormatException formatError) {
            throw definitionError("invalid [array] value [" + array + "], use positive number or *", fieldName, source);
        }
    }

    private StructDefinitionException definitionError(
            String message, String fieldName, FieldSource source)
    {
        return new StructDefinitionException(
                message + ", field [" + fieldName + "] of struct [" + source.schemaName() + "], location: ["
                + source.location() + "]");
    }

    record FieldSource(String schemaName, String location) {}
}
