/**
 * Binary serialization and field access driven by external schemas.
 *
 * <p>{@link SchemaDefinition} describes the layout. Each {@link SchemaDefinition.SchemaField} defines a field, and
 * {@link SchemaDefinition.SchemaField.Kind} and {@link SchemaDefinition.SchemaField.ElementKind} classify fields and array elements.
 * The internal {@code ArrayOptions} record stores the element kind and whether the array has a variable length.
 *
 * <p>{@link SchemaContext} loads schemas, resolves references, and caches fixed sizes and serializers.
 * {@link SchemaSerializer} converts between a Netty byte buffer and a map of field values.
 * {@link SchemaView} reads fields from a fixed-length buffer without copying it. Its internal
 * {@code MissingField} enum distinguishes an absent field when reporting a lookup error.
 *
 * <p>The {@code schema.type} subpackage defines fixed-width scalar types and their read and write behavior.
 * Implement {@link org.fz.nettyx.serializer.schema.type.SchemaScalarType} and register it by name with
 * {@link SchemaContext.SchemaTypeRegister} to use a custom scalar in a schema.
 */
package org.fz.nettyx.serializer.schema;
