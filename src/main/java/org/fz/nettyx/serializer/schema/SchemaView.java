package org.fz.nettyx.serializer.schema;

import io.netty.buffer.ByteBuf;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.experimental.Accessors;
import lombok.experimental.FieldDefaults;
import org.fz.nettyx.exception.SerializeException;
import org.objectweb.asm.Type;

import java.math.BigInteger;
import java.util.HashMap;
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

    SchemaSerializer     serializer;
    Schema               schema;
    ByteBuf              source;
    Map<String, Integer> fieldIndexes;
    int[]                fieldOffsets;
    @Getter
    @Accessors(fluent = true)
    int byteLength;

    SchemaView(SchemaSerializer serializer, SchemaContext context, ByteBuf source, int startIndex, int byteLength)
    {
        this.serializer   = serializer;
        this.schema       = serializer.getSchema();
        this.source       = source;
        this.byteLength   = byteLength;
        List<Schema.SchemaField> fields = schema.fields();
        this.fieldIndexes = HashMap.newHashMap(fields.size());
        this.fieldOffsets = new int[fields.size()];
        int offset = startIndex;
        for (int i = 0; i < fields.size(); i++) {
            this.fieldIndexes.put(fields.get(i).name(), i);
            this.fieldOffsets[i] = offset;
            int fieldSize = context.fixedFieldSizeOf(fields.get(i));
            if (fieldSize < 0)
                throw new SerializeException("zero-copy view only supports fixed-length struct: [" + schema.fqName() + "]");
            offset += fieldSize;
        }
    }

    public byte getByte(String fieldName)
    {
        String expectedType = Type.BYTE_TYPE.getClassName();
        int fieldIndex = requireKind(fieldName, expectedType, Schema.SchemaField.Kind.SCALAR);
        Object value = readValue(fieldIndex);
        if (value instanceof Byte number) return number;
        throw typeError(fieldName, expectedType, value);
    }

    public short getShort(String fieldName)
    {
        String expectedType = Type.SHORT_TYPE.getClassName();
        int fieldIndex = requireKind(fieldName, expectedType, Schema.SchemaField.Kind.SCALAR);
        Object value = readValue(fieldIndex);
        if (value instanceof Short number) return number;
        throw typeError(fieldName, expectedType, value);
    }

    public int getInt(String fieldName)
    {
        String expectedType = Type.INT_TYPE.getClassName();
        int fieldIndex = requireKind(fieldName, expectedType, Schema.SchemaField.Kind.SCALAR);
        Object value = readValue(fieldIndex);
        if (value instanceof Integer number) return number;
        throw typeError(fieldName, expectedType, value);
    }

    public long getLong(String fieldName)
    {
        String expectedType = Type.LONG_TYPE.getClassName();
        int fieldIndex = requireKind(fieldName, expectedType, Schema.SchemaField.Kind.SCALAR);
        Object value = readValue(fieldIndex);
        if (value instanceof Long number) return number;
        throw typeError(fieldName, expectedType, value);
    }

    public BigInteger getBigInteger(String fieldName)
    {
        String expectedType = BigInteger.class.getTypeName();
        int fieldIndex = requireKind(fieldName, expectedType, Schema.SchemaField.Kind.SCALAR);
        Object value = readValue(fieldIndex);
        if (value instanceof BigInteger number) return number;
        throw typeError(fieldName, expectedType, value);
    }

    public float getFloat(String fieldName)
    {
        String expectedType = Type.FLOAT_TYPE.getClassName();
        int fieldIndex = requireKind(fieldName, expectedType, Schema.SchemaField.Kind.SCALAR);
        Object value = readValue(fieldIndex);
        if (value instanceof Float number) return number;
        throw typeError(fieldName, expectedType, value);
    }

    public double getDouble(String fieldName)
    {
        String expectedType = Type.DOUBLE_TYPE.getClassName();
        int fieldIndex = requireKind(fieldName, expectedType, Schema.SchemaField.Kind.SCALAR);
        Object value = readValue(fieldIndex);
        if (value instanceof Double number) return number;
        throw typeError(fieldName, expectedType, value);
    }

    public boolean getBoolean(String fieldName)
    {
        String expectedType = Type.BOOLEAN_TYPE.getClassName();
        int fieldIndex = requireKind(fieldName, expectedType, Schema.SchemaField.Kind.SCALAR);
        Object value = readValue(fieldIndex);
        if (value instanceof Boolean bool) return bool;
        throw typeError(fieldName, expectedType, value);
    }

    public String getString(String fieldName)
    {
        int fieldIndex = requireKind(fieldName, "String", Schema.SchemaField.Kind.CHAR);
        return (String) readValue(fieldIndex);
    }

    public byte[] getBytes(String fieldName)
    {
        int fieldIndex = requireKind(fieldName, "byte[]", Schema.SchemaField.Kind.BYTES);
        return (byte[]) readValue(fieldIndex);
    }

    @SuppressWarnings("unchecked")
    public List<Object> getList(String fieldName)
    {
        int fieldIndex = requireKind(fieldName, "List", Schema.SchemaField.Kind.ARRAY);
        return (List<Object>) readValue(fieldIndex);
    }

    @SuppressWarnings("unchecked")
    public Map<String, Object> getMap(String fieldName)
    {
        int fieldIndex = requireKind(fieldName, "Map<String, Object>", Schema.SchemaField.Kind.SCHEMA);
        return (Map<String, Object>) readValue(fieldIndex);
    }

    private Object readValue(int fieldIndex)
    {
        ByteBuf reading = source.duplicate();
        reading.readerIndex(fieldOffsets[fieldIndex]);
        return serializer.readField(schema.fields().get(fieldIndex), schema.byteOrder(), reading);
    }

    private int requireKind(String fieldName, String expectedType, Schema.SchemaField.Kind expectedKind)
    {
        if (fieldName == null) throw typeError(null, expectedType, MissingField.INSTANCE);

        Integer fieldIndex = fieldIndexes.get(fieldName);
        if (fieldIndex != null) {
            Schema.SchemaField field = schema.fields().get(fieldIndex);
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
