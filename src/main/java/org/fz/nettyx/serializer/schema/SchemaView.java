package org.fz.nettyx.serializer.schema;

import io.netty.buffer.ByteBuf;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.experimental.Accessors;
import lombok.experimental.FieldDefaults;
import org.fz.nettyx.exception.SerializeException;

import java.math.BigInteger;
import java.util.List;
import java.util.Map;

/**
 * An immutable, zero-copy view over a fixed-length schema.
 * Typed getters require the matching decoded field type.
 * The caller must keep the source buffer valid and unchanged while using the view.
 *
 * @author fengbinbin
 * @version 1.0
 * @since 2026-08-16
 */
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public final class SchemaView
{
    SchemaSerializer serializer;
    SchemaDefinition schema;
    ByteBuf          source;
    int              startIndex;
    @Getter
    @Accessors(fluent = true)
    int byteLength;

    SchemaView(SchemaSerializer serializer, ByteBuf source)
    {
        this.serializer = serializer;
        this.schema     = serializer.getSchema();
        this.source     = source;
        this.byteLength = serializer.viewByteLength();
        this.startIndex = source.readerIndex();
    }

    public byte getByte(String fieldName)
    {
        return readScalar(fieldName, "byte", Byte.class);
    }

    public short getShort(String fieldName)
    {
        return readScalar(fieldName, "short", Short.class);
    }

    public int getInt(String fieldName)
    {
        return readScalar(fieldName, "int", Integer.class);
    }

    public long getLong(String fieldName)
    {
        return readScalar(fieldName, "long", Long.class);
    }

    public BigInteger getBigInteger(String fieldName)
    {
        return readScalar(fieldName, BigInteger.class.getTypeName(), BigInteger.class);
    }

    public float getFloat(String fieldName)
    {
        return readScalar(fieldName, "float", Float.class);
    }

    public double getDouble(String fieldName)
    {
        return readScalar(fieldName, "double", Double.class);
    }

    public boolean getBoolean(String fieldName)
    {
        return readScalar(fieldName, "boolean", Boolean.class);
    }

    private <T> T readScalar(String fieldName, String expectedType, Class<T> wrapper)
    {
        int fieldIndex = requireKind(fieldName, expectedType, SchemaDefinition.SchemaField.Kind.SCALAR);
        Object value = readValue(fieldIndex);
        if (wrapper.isInstance(value)) return wrapper.cast(value);
        throw typeError(fieldName, expectedType, value);
    }

    public String getString(String fieldName)
    {
        int fieldIndex = requireKind(fieldName, "String", SchemaDefinition.SchemaField.Kind.CHAR);
        return (String) readValue(fieldIndex);
    }

    public byte[] getBytes(String fieldName)
    {
        int fieldIndex = requireKind(fieldName, "byte[]", SchemaDefinition.SchemaField.Kind.BYTES);
        return (byte[]) readValue(fieldIndex);
    }

    @SuppressWarnings("unchecked")
    public List<Object> getList(String fieldName)
    {
        int fieldIndex = requireKind(fieldName, "List", SchemaDefinition.SchemaField.Kind.ARRAY);
        return (List<Object>) readValue(fieldIndex);
    }

    @SuppressWarnings("unchecked")
    public Map<String, Object> getMap(String fieldName)
    {
        int fieldIndex = requireKind(fieldName, "Map<String, Object>", SchemaDefinition.SchemaField.Kind.SCHEMA);
        return (Map<String, Object>) readValue(fieldIndex);
    }

    private Object readValue(int fieldIndex)
    {
        ByteBuf reading = source.duplicate();
        reading.readerIndex(startIndex + serializer.fieldOffset(fieldIndex));
        return serializer.readField(schema.fields().get(fieldIndex), schema.byteOrder(), reading);
    }

    private int requireKind(String fieldName, String expectedType, SchemaDefinition.SchemaField.Kind expectedKind)
    {
        if (fieldName == null) throw typeError(null, expectedType, MissingField.INSTANCE);

        Integer fieldIndex = schema.fieldIndex(fieldName);
        if (fieldIndex != null) {
            SchemaDefinition.SchemaField field = schema.fields().get(fieldIndex);
            if (field.kind() == expectedKind) return fieldIndex;

            Object value = readValue(fieldIndex);
            throw typeError(fieldName, expectedType, value);
        }
        throw typeError(fieldName, expectedType, MissingField.INSTANCE);
    }

    private SerializeException typeError(String fieldName, String expectedType, Object actual)
    {
        return new SerializeException(
                "struct [" + schema.fqName() + "], field [" + fieldName + "], expected [" + expectedType
                + "], actual [" + actualType(actual) + "]");
    }

    private static String actualType(Object value)
    {
        if (value == MissingField.INSTANCE) return "missing";
        if (value == null) return "null";
        return value.getClass().getTypeName();
    }

    /**
     * Marks a field lookup that found no matching schema field.
     *
     * @author fengbinbin
     * @version 1.0
     * @since 2026-09-18
     */
    private enum MissingField
    {
        INSTANCE
    }
}
