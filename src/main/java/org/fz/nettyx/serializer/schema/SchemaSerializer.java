package org.fz.nettyx.serializer.schema;

import io.netty.buffer.ByteBuf;
import lombok.AccessLevel;
import lombok.experimental.FieldDefaults;
import org.fz.nettyx.exception.SerializeException;
import org.fz.nettyx.exception.TooLessBytesException;
import org.fz.nettyx.serializer.Serializer;
import org.fz.nettyx.serializer.schema.SchemaDefinition.SchemaField;

import java.lang.reflect.Array;
import java.nio.ByteOrder;
import java.util.AbstractMap;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.RandomAccess;
import java.util.Set;

/**
 * Serializes values and reads binary data into a {@link Map} using a schema.
 * loaded from config files, no POJO and no annotation required
 *
 * @author fengbinbin
 * @version 1.0
 * @since 2026-08-16
 */
@SuppressWarnings("unchecked")
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public final class SchemaSerializer implements Serializer
{

    SchemaContext    context;
    SchemaDefinition root;
    SchemaAccessor   accessor;
    int[]            fieldOffsets;

    SchemaSerializer(SchemaContext context, String schemaName)
    {
        this.context      = context;
        this.root         = context.require(schemaName);
        this.accessor     = SchemaAccessorFactory.create(root);
        this.fieldOffsets = computeFieldOffsets();
    }

    private int[] computeFieldOffsets()
    {
        if (context.fixedSizeOf(root) < 0) return null;

        List<SchemaField> fields = root.fields();
        // The final offset is the frame length, including for an empty schema.
        int[] offsets = new int[fields.size() + 1];
        for (int i = 0; i < fields.size(); i++)
            offsets[i + 1] = offsets[i] + context.fixedFieldSizeOf(fields.get(i));
        return offsets;
    }

    int viewByteLength()
    {
        if (fieldOffsets == null)
            throw new SerializeException("zero-copy view only supports fixed-length struct: [" + root.fqName() + "]");
        return fieldOffsets[fieldOffsets.length - 1];
    }

    int fieldOffset(int index)
    {
        return fieldOffsets[index];
    }

    public SchemaDefinition getSchema()
    {
        return root;
    }

    public static Map<String, Object> toMap(SchemaContext context, String schemaName, ByteBuf byteBuf)
    {
        return context.serializer(schemaName).doDeserialize(byteBuf);
    }

    public static void toByteBuf(SchemaContext context, String schemaName, Map<String, Object> values, ByteBuf writing)
    {
        context.serializer(schemaName).doSerialize(values, writing);
    }

    @Override
    public <S> S doDeserialize(ByteBuf reading)
    {
        return (S) readSchema(root, accessor, reading);
    }

    public SchemaView view(ByteBuf source)
    {
        Objects.requireNonNull(source, "source");

        SchemaView view = new SchemaView(this, source);
        if (source.readableBytes() < view.byteLength())
            throw new TooLessBytesException(view.byteLength(), source.readableBytes());

        source.skipBytes(view.byteLength());
        return view;
    }

    @Override
    public <T> void doSerialize(T data, ByteBuf writing)
    {
        if (data != null && !(data instanceof Map))
            throw new SerializeException("configured serializer only accepts java.util.Map, but got [" + data.getClass().getName() + "]");

        Map<String, Object> values = (Map<String, Object>) data;
        accessor.write(this, values == null ? Map.of() : values, writing);
    }

    Map<String, Object> readSchema(SchemaDefinition schema, SchemaAccessor reader, ByteBuf byteBuf)
    {
        Object[] values = new Object[schema.fields().size()];
        reader.read(this, byteBuf, values, 0);
        return new DecodedFields(schema, values);
    }

    private Map<String, Object> readSchema(SchemaDefinition schema, ByteBuf byteBuf)
    {
        List<SchemaField> fields = schema.fields();
        ByteOrder order = schema.byteOrder();
        Object[] values = new Object[fields.size()];
        for (int i = 0; i < values.length; i++)
            values[i] = readField(fields.get(i), order, byteBuf);
        return new DecodedFields(schema, values);
    }

    Object readField(SchemaField field, ByteOrder byteOrder, ByteBuf byteBuf)
    {
        return switch (field.kind()) {
            case SCALAR -> field.scalarType().read(byteBuf, byteOrder);
            case CHAR -> SchemaFieldHandler.readCharString(field.length(), field.charset(), byteBuf);
            case BYTES -> SchemaFieldHandler.readBytes(field.length(), byteBuf);
            case SCHEMA -> readSchema(referencedSchema(field), byteBuf);
            case ARRAY -> readArray(field, byteOrder, byteBuf);
        };
    }

    List<Object> readArray(SchemaField field, ByteOrder byteOrder, ByteBuf byteBuf)
    {
        List<Object> elements = new ArrayList<>(field.flexible() ? 10 : field.length());
        SchemaDefinition nested = field.resolvedSchema();

        if (field.flexible()) {
            while (byteBuf.isReadable()) {
                int readerIndex = byteBuf.readerIndex();
                elements.add(readArrayElement(field, nested, byteOrder, byteBuf));
                if (byteBuf.readerIndex() == readerIndex)
                    throw new SerializeException("flexible array element did not consume any bytes, field: [" + field.name() + "]");
            }
        } else {
            for (int i = 0; i < field.length(); i++)
                 elements.add(readArrayElement(field, nested, byteOrder, byteBuf));
        }

        return elements;
    }

    private Object readArrayElement(SchemaField field, SchemaDefinition nested, ByteOrder byteOrder, ByteBuf byteBuf)
    {
        if (nested != null) return readSchema(nested, byteBuf);
        return switch (field.elementKind()) {
            case SCALAR -> field.scalarType().read(byteBuf, byteOrder);
            case SCHEMA -> readSchema(referencedSchema(field), byteBuf);
        };
    }

    private void writeSchema(SchemaDefinition schema, Map<String, Object> values, ByteBuf writing)
    {
        List<SchemaField> fields = schema.fields();
        ByteOrder order = schema.byteOrder();
        for (int i = 0, size = fields.size(); i < size; i++) {
            SchemaField field = fields.get(i);
            writeField(field, values == null ? null : values.get(field.name()), order, writing);
        }
    }

    void writeField(SchemaField field, Object value, ByteOrder byteOrder, ByteBuf writing)
    {
        writeByKind(field, value, byteOrder, writing);
    }

    /**
     * Dispatches on the field kind as a switch expression, so a new {@link SchemaField.Kind} without a write
     * path fails to compile. The generated accessors call {@link #writeField}, whose void signature is bound
     * into their bytecode.
     */
    private ByteBuf writeByKind(SchemaField field, Object value, ByteOrder byteOrder, ByteBuf writing)
    {
        return switch (field.kind()) {
            case SCALAR -> { writeScalarValue(field, value, byteOrder, writing); yield writing; }
            case CHAR   -> { SchemaFieldHandler.writeCharString(field.length(), (String) value, field.charset(), writing); yield writing; }
            case BYTES  -> { SchemaFieldHandler.writeBytes(field.length(), (byte[]) value, writing); yield writing; }
            case SCHEMA -> { writeSchema(referencedSchema(field), (Map<String, Object>) value, writing); yield writing; }
            case ARRAY  -> { writeArray(field, value, byteOrder, writing); yield writing; }
        };
    }

    private SchemaDefinition referencedSchema(SchemaField field)
    {
        SchemaDefinition resolved = field.resolvedSchema();
        return resolved == null ? context.require(field.resolvedSchemaRef()) : resolved;
    }

    private void writeArray(SchemaField field, Object value, ByteOrder byteOrder, ByteBuf writing)
    {
        int valueCount = elementCount(value);
        int writeCount = field.flexible() ? valueCount : field.length();
        Iterator<?> iterator = value instanceof Collection<?> collection
                               && !(collection instanceof List<?> && collection instanceof RandomAccess)
                               ? collection.iterator()
                               : null;

        SchemaDefinition nested = field.resolvedSchema();
        for (int i = 0; i < writeCount; i++) {
            Object element = null;
            if (i < valueCount) {
                element = iterator == null ? elementAt(value, i) : iterator.next();
            }
            writeArrayElement(field, nested, element, byteOrder, writing);
        }
    }

    private void writeArrayElement(SchemaField field, SchemaDefinition nested, Object element, ByteOrder byteOrder, ByteBuf writing)
    {
        if (nested != null) writeSchema(nested, (Map<String, Object>) element, writing);
        else if (field.elementKind() == SchemaField.ElementKind.SCALAR) writeScalarValue(field, element, byteOrder, writing);
        else writeSchema(referencedSchema(field), (Map<String, Object>) element, writing);
    }

    private void writeScalarValue(SchemaField field, Object value, ByteOrder byteOrder, ByteBuf writing)
    {
        if (value == null) writing.writeZero(field.scalarType().width());
        else field.scalarType().write(writing, byteOrder, value);
    }

    private static int elementCount(Object value)
    {
        if (value == null) return 0;
        if (value instanceof Collection<?>) return ((Collection<?>) value).size();
        if (value.getClass().isArray()) return Array.getLength(value);

        throw new SerializeException("array field value must be a collection or an array, but got [" + value.getClass().getName() + "]");
    }

    private static Object elementAt(Object value, int index)
    {
        if (value instanceof List<?>) return ((List<?>) value).get(index);
        return Array.get(value, index);
    }

    /**
     * Stores decoded values in field order until a mutable collection view or edit is requested.
     *
     * @author fengbinbin
     * @version 1.0
     * @since 2026-12-05
     */
    private static final class DecodedFields extends AbstractMap<String, Object>
    {
        private final SchemaDefinition schema;
        private volatile Object storage;

        private DecodedFields(SchemaDefinition schema, Object[] values)
        {
            this.schema = schema;
            this.storage = values;
        }

        @Override
        public int size()
        {
            Object current = storage;
            return current instanceof Object[] values ? values.length : ((Map<?, ?>) current).size();
        }

        @Override
        public boolean containsKey(Object key)
        {
            Object current = storage;
            return current instanceof Object[] ? indexOf(key) != null : ((Map<?, ?>) current).containsKey(key);
        }

        @Override
        public Object get(Object key)
        {
            Object current = storage;
            if (!(current instanceof Object[] values)) return ((Map<?, ?>) current).get(key);
            Integer index = indexOf(key);
            return index == null ? null : values[index];
        }

        @Override
        public Object put(String key, Object value)
        {
            return mutableMap().put(key, value);
        }

        @Override
        public Set<String> keySet()
        {
            return mutableMap().keySet();
        }

        @Override
        public Collection<Object> values()
        {
            return mutableMap().values();
        }

        @Override
        public Set<Entry<String, Object>> entrySet()
        {
            return mutableMap().entrySet();
        }

        private Integer indexOf(Object key)
        {
            return key == null || key instanceof String ? schema.fieldIndex((String) key) : null;
        }

        private synchronized Map<String, Object> mutableMap()
        {
            Object current = storage;
            if (!(current instanceof Object[] values)) return (Map<String, Object>) current;

            Map<String, Object> map = LinkedHashMap.newLinkedHashMap(values.length);
            for (int i = 0; i < values.length; i++)
                map.put(schema.fieldName(i), values[i]);
            storage = map;
            return map;
        }
    }
}
