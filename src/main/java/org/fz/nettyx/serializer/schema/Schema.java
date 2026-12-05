package org.fz.nettyx.serializer.schema;

import com.google.common.base.MoreObjects;
import io.netty.buffer.ByteBuf;
import lombok.Getter;
import lombok.experimental.Accessors;
import lombok.AccessLevel;
import lombok.experimental.FieldDefaults;
import lombok.experimental.NonFinal;
import org.fz.nettyx.exception.StructDefinitionException;
import org.fz.nettyx.serializer.schema.type.SchemaScalarType;

import java.nio.ByteOrder;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import static org.fz.nettyx.serializer.schema.Schema.SchemaField.ElementKind.SCALAR;
import static org.fz.nettyx.serializer.schema.Schema.SchemaField.ElementKind.SCHEMA;
import static org.fz.nettyx.serializer.schema.Schema.SchemaField.Kind.ARRAY;

/**
 * Defines the binary layout identified by {@code namespace.name}.
 *
 * @author fengbinbin
 * @version 1.0
 * @since 2026-08-16
 */
@Getter
@Accessors(fluent = true)
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class Schema
{

    String               namespace;
    String               name;
    ByteOrder            byteOrder;
    List<SchemaField>    fields;
    String[]             fieldNames;
    @Getter(AccessLevel.NONE)
    Map<String, Integer> fieldIndexes;

    public Schema(String namespace, String name, ByteOrder byteOrder, List<SchemaField> fields)
    {
        this.namespace = namespace;
        this.name      = name;
        this.byteOrder = byteOrder;
        this.fields    = List.copyOf(fields);
        this.fieldIndexes = HashMap.newHashMap(this.fields.size());
        this.fieldNames = new String[this.fields.size()];
        for (int i = 0; i < this.fields.size(); i++) {
            SchemaField field = this.fields.get(i);
            if (fieldIndexes.put(field.name(), i) != null)
                throw new StructDefinitionException("duplicated field name [" + field.name() + "] in struct [" + fqName() + "]");
            if (field.flexible() && i != this.fields.size() - 1)
                throw new StructDefinitionException("flexible array [" + field.name()
                                                    + "] must be the last field in struct [" + fqName() + "]");
            this.fieldNames[i] = field.name();
        }
    }

    public String[] fieldNames()
    {
        return Arrays.copyOf(fieldNames, fieldNames.length);
    }

    Integer fieldIndex(Object key)
    {
        return fieldIndexes.get(key);
    }

    String fieldName(int index)
    {
        return fieldNames[index];
    }

    /**
     * fully qualified name like mybatis mapper statement: {@code namespace.name}
     */
    public String fqName()
    {
        return namespace + "." + name;
    }

    /**
     * Defines a field within a schema.
     *
     * @author fengbinbin
     * @version 1.0
     * @since 2026-08-16
     */
    @Getter
    @Accessors(fluent = true)
    @FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
    public static class SchemaField
    {

        /**
         * field kind
         *
         * @author fengbinbin
         * @version 1.0
         * @since 2026-09-14
         */
        public enum Kind
        {SCALAR, CHAR, BYTES, SCHEMA, ARRAY}

        /**
         * array element kind
         *
         * @author fengbinbin
         * @version 1.0
         * @since 2026-09-14
         */
        public enum ElementKind
        {SCALAR, SCHEMA}

        private record ArrayOptions(ElementKind elementKind, boolean flexible) {}

        Kind             kind;
        String           name;
        SchemaScalarType scalarType;
        Integer          length;
        boolean          flexible;
        String           schemaRef;
        ElementKind      elementKind;
        Charset          charset;

        @NonFinal
        String           resolvedSchemaRef;

        @Getter(AccessLevel.NONE)
        @NonFinal
        Schema           resolvedSchema;

        private SchemaField(
                Kind kind,
                String name,
                SchemaScalarType scalarType,
                Integer length,
                String schemaRef,
                Charset charset,
                ArrayOptions arrayOptions)
        {
            this.kind        = kind;
            this.name        = name;
            this.scalarType  = scalarType;
            this.length      = length;
            this.flexible    = arrayOptions != null && arrayOptions.flexible();
            this.schemaRef   = schemaRef;
            this.elementKind = arrayOptions == null ? null : arrayOptions.elementKind();
            this.charset     = charset;
        }

        public static SchemaField scalarField(String name, SchemaScalarType scalarType)
        {
            return new SchemaField(SchemaField.Kind.SCALAR, name, Objects.requireNonNull(scalarType, "scalarType"), null, null, null, null);
        }

        public static SchemaField charField(String name, int length, Charset charset)
        {
            return new SchemaField(SchemaField.Kind.CHAR, name, null, length, null, MoreObjects.firstNonNull(charset, StandardCharsets.UTF_8), null);
        }

        public static SchemaField bytesField(String name, int length)
        {
            return new SchemaField(SchemaField.Kind.BYTES, name, null, length, null, null, null);
        }

        public static SchemaField schemaField(String name, String schemaRef)
        {
            return new SchemaField(SchemaField.Kind.SCHEMA, name, null, null, schemaRef, null, null);
        }

        public static SchemaField scalarArray(String name, SchemaScalarType scalarType, Integer length, boolean flexible)
        {
            return new SchemaField(ARRAY, name, Objects.requireNonNull(scalarType, "scalarType"), length, null, null, new ArrayOptions(SCALAR, flexible));
        }

        public static SchemaField schemaArray(String name, String schemaRef, Integer length, boolean flexible)
        {
            return new SchemaField(ARRAY, name, null, length, schemaRef, null, new ArrayOptions(SCHEMA, flexible));
        }

        public Object readScalar(ByteBuf byteBuf, ByteOrder byteOrder)
        {
            return scalarType.read(byteBuf, byteOrder);
        }

        public void writeScalar(ByteBuf byteBuf, ByteOrder byteOrder, Object value)
        {
            scalarType.write(byteBuf, byteOrder, value);
        }

        void setResolvedSchemaRef(String resolvedSchemaRef)
        {
            this.resolvedSchemaRef = resolvedSchemaRef;
            this.resolvedSchema = null;
        }

        void resolveSchema(String resolvedSchemaRef, Schema schema)
        {
            this.resolvedSchemaRef = resolvedSchemaRef;
            this.resolvedSchema = schema;
        }

        Schema resolvedSchema()
        {
            return resolvedSchema;
        }
    }
}
