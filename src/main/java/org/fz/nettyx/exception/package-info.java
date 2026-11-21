/**
 * Exceptions shared by serialization, serial port configuration, and listener retries.
 *
 * <p>{@link SerializeException} reports a serialization or deserialization failure. {@link StructDefinitionException}
 * reports an invalid struct definition, and {@link StructFieldHandlerException} reports invalid field handler usage.
 * {@link TypeJudgmentException} reports a type that cannot be resolved or used, and {@link TooLessBytesException}
 * reports a buffer with fewer readable bytes than the value requires.
 *
 * <p>{@link UnknownConfigException} reports an unsupported configuration value.
 * {@link StopRedoException} signals to the retry helpers that the retry limit has been reached.
 */
package org.fz.nettyx.exception;