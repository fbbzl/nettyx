/**
 * Netty codecs for framing byte streams and converting frames to application messages.
 *
 * <p>{@link ByteArrayCodec} and {@link StringMessageCodec} convert between buffers and byte arrays or text.
 * {@link StructCodec} handles annotated objects, and {@link SchemaCodec} handles field maps defined by a schema.
 *
 * <p>{@link DelimiterBasedFrameCodec} splits input at a delimiter and appends a delimiter on output through
 * its {@link DelimiterBasedFrameCodec.DelimiterBasedFrameEncoder}.
 * {@link StartEndFlagFrameCodec.StartEndFlagFrameDecoder} splits input at either configured flag and drops
 * empty segments. If stripping is disabled, it wraps each emitted payload with the configured start and end
 * flags. {@link StartEndFlagFrameCodec.StartEndFlagFrameEncoder} adds those flags to outgoing messages.
 *
 * <p>{@link EscapeCodec} uses an {@link EscapeCodec.EscapeMap} to define byte substitutions.
 * {@link EscapeCodec.EscapeEncoder} applies the substitutions, and {@link EscapeCodec.EscapeDecoder} reverses
 * them. The internal {@code EscapeMapValidator} checks escape rules before use.
 */
package org.fz.nettyx.codec;