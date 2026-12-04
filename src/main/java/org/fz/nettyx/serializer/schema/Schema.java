package org.fz.nettyx.serializer.schema;

import com.google.common.base.MoreObjects;
import io.netty.buffer.ByteBuf;
import lombok.Getter;
import lombok.experimental.Accessors;
import lombok.AccessLevel;
import lombok.experimental.FieldDefaults;
import lombok.experimental.NonFinal;
import org.fz.nettyx.exception.StructDefinitionException;
import org.fz.nettyx.serializer.basic.Basic;
import org.fz.nettyx.serializer.schema.type.BasicTypeResolver;
import org.fz.nettyx.serializer.schema.type.BasicTypeResolver.BasicValueReader;
import org.fz.nettyx.serializer.schema.type.BasicTypeResolver.BasicValueWriter;

import java.nio.ByteOrder;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.fz.nettyx.serializer.schema.Schema.SchemaField.ElementKind.BASIC;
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

    String            namespace;
    String            name;
    ByteOrder         byteOrder;
    List<SchemaField> fields;
    String[]          fieldNames;

    public Schema(String namespace, String name, ByteOrder byteOrder, List<SchemaField> fields)
    {
        this.namespace = namespace;
        this.name      = name;
        this.byteOrder = byteOrder;
        this.fields    = List.copyOf(fields);
        Set<String> names = HashSet.newHashSet(this.fields.size());
        this.fieldNames = new String[this.fields.size()];
        for (int i = 0; i < this.fields.size(); i++) {
            SchemaField field = this.fields.get(i);
            if (!names.add(field.name()))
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
        {BASIC, CHAR, BYTES, SCHEMA, ARRAY}

        /**
         * array element kind
         *
         * @author fengbinbin
         * @version 1.0
         * @since 2026-09-14
         */
        public enum ElementKind
        {BASIC, SCHEMA}

        private record ArrayOptions(ElementKind elementKind, boolean flexible) {}

        Kind                      kind;
        String                    name;
        Class<? extends Basic<?>> basicType;
        Integer                   length;
        boolean                   flexible;
        String                    schemaRef;
        ElementKind               elementKind;
        Charset                   charset;

        @Getter(AccessLevel.PACKAGE)
        BasicValueReader basicValueReader;
        @Getter(AccessLevel.PACKAGE)
        BasicValueWriter basicValueWriter;
        @NonFinal
        String           resolvedSchemaRef;

        private SchemaField(
                Kind kind,
                String name,
                Class<? extends Basic<?>> basicType,
                Integer length,
                String schemaRef,
                Charset charset,
                ArrayOptions arrayOptions)
        {
            this.kind             = kind;
            this.name             = name;
            this.basicType        = basicType;
            this.basicValueReader = basicType == null ? null : BasicTypeResolver.valueReaderFor(basicType);
            this.basicValueWriter = basicType == null ? null : BasicTypeResolver.valueWriterFor(basicType);
            this.length           = length;
            this.flexible         = arrayOptions != null && arrayOptions.flexible();
            this.schemaRef        = schemaRef;
            this.elementKind      = arrayOptions == null ? null : arrayOptions.elementKind();
            this.charset          = charset;
        }

        public static SchemaField basicField(String name, Class<? extends Basic<?>> basicType)
        {
            return new SchemaField(SchemaField.Kind.BASIC, name, basicType, null, null, null, null);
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

        public static SchemaField basicArray(String name, Class<? extends Basic<?>> basicType, Integer length, boolean flexible)
        {
            return new SchemaField(ARRAY, name, basicType, length, null, null, new ArrayOptions(BASIC, flexible));
        }

        public static SchemaField schemaArray(String name, String schemaRef, Integer length, boolean flexible)
        {
            return new SchemaField(ARRAY, name, null, length, schemaRef, null, new ArrayOptions(SCHEMA, flexible));
        }

        public Object readBasicValue(ByteBuf byteBuf, ByteOrder byteOrder)
        {
            return basicValueReader.read(byteBuf, byteOrder);
        }

        public void writeBasicValue(ByteBuf byteBuf, ByteOrder byteOrder, Object value)
        {
            basicValueWriter.write(byteBuf, byteOrder, value);
        }

        void setResolvedSchemaRef(String resolvedSchemaRef)
        {
            this.resolvedSchemaRef = resolvedSchemaRef;
        }
    }
}
