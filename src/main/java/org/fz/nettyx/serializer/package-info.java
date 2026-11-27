/**
 * Common contract for converting Java values to and from Netty byte buffers.
 *
 * <p>{@link Serializer} defines the read and write operations used by both
 * {@link org.fz.nettyx.serializer.struct.StructSerializer StructSerializer}, which uses annotated class layouts,
 * and {@link org.fz.nettyx.serializer.schema.SchemaSerializer SchemaSerializer}, which uses external schemas.
 */
package org.fz.nettyx.serializer;