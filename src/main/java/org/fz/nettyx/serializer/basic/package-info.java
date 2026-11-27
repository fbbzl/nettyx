/**
 * Base class for scalar values with a defined binary representation.
 *
 * <p>{@link Basic} stores and compares the Java value and defines its encoded size, signedness, and byte-buffer
 * operations. The implementations for C and C++ supply the representation and use the caller's byte order
 * where the representation spans multiple bytes.
 */
package org.fz.nettyx.serializer.basic;