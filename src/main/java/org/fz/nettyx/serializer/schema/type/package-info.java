/**
 * Scalar type resolution and byte-buffer operations for schema fields.
 *
 * <p>{@link BasicTypeResolver} maps schema type names to their scalar classes and selects readers and writers.
 * Its {@link BasicTypeResolver.ValueWireType} groups aliases by their shared binary representation.
 * {@link BasicTypeResolver.BasicReader} constructs scalar wrappers, {@link BasicTypeResolver.BasicValueReader}
 * returns the underlying Java values, and {@link BasicTypeResolver.BasicValueWriter} writes those values.
 */
package org.fz.nettyx.serializer.schema.type;