/**
 * Annotations that describe a Java object's binary struct layout.
 *
 * <p>{@link Struct} marks a class for serialization. Its {@link Struct.Endian} specifies byte order.
 * {@link Ignore} excludes a field from the layout.
 *
 * <p>{@link Chunk} reserves a fixed byte span, and {@link Chunk.ChunkHandler} reads and writes it.
 * {@link ToArray} configures fixed or flexible array length, and {@link ToArray.ToArrayHandler} handles the
 * elements. {@link ToCharSequence} specifies the text encoding and buffer length, and
 * {@link ToCharSequence.ToStringHandler} uses those settings to read and write text.
 */
package org.fz.nettyx.serializer.struct.annotation;