/**
 * Binary serialization and field access driven by external schemas.
 *
 * <p>{@link Schema} describes the layout. Each {@link Schema.SchemaField} defines a field, and
 * {@link Schema.SchemaField.Kind} and {@link Schema.SchemaField.ElementKind} classify fields and array elements.
 * The internal {@code ArrayOptions} record stores the element kind and whether the array has a variable length.
 *
 * <p>{@link SchemaContext} loads schemas, resolves references, and caches fixed sizes and serializers.
 * {@link SchemaSerializer} converts between a Netty byte buffer and a map of field values.
 * {@link SchemaView} reads fields from a fixed-length buffer without copying it. Its internal
 * {@code MissingField} enum distinguishes an absent field when reporting a lookup error.
 */
package org.fz.nettyx.serializer.schema;