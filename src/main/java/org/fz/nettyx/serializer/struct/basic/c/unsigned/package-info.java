/**
 * Binary encodings for C unsigned character and integer types.
 *
 * <p>{@link CuChar}, {@link CuShort}, and {@link CuInt} encode unsigned 8-, 16-, and 32-bit values.
 * {@link CuLong4} and {@link CuLong8} encode four- and eight-byte variants of {@code unsigned long}.
 * {@link CuLongLong} uses the eight-byte representation. The 64-bit implementations use {@link java.math.BigInteger}
 * to retain the full unsigned range.
 */
package org.fz.nettyx.serializer.struct.basic.c.unsigned;