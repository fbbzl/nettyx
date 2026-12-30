package org.fz.nettyx.serializer.struct;

import io.netty.buffer.ByteBuf;
import org.fz.nettyx.serializer.struct.StructContext.StructDefinition.StructField;

import java.lang.annotation.Annotation;
import java.lang.reflect.Type;

/**
 * Reads and writes a field using its resolved type.
 *
 * @author fengbinbin
 * @version 1.0
 * @since 2022 -01-16 16:39
 */
public interface StructFieldHandler {

    /**
     * Determines the lifetime of handlers created for this handler class.
     * The scanner calls this once on a fresh instance before validating any fields. If this method returns
     * {@code true}, that instance is shared by every field using the handler class and may be called concurrently.
     * Such handlers must not retain field-specific state, including state from {@link AnnotatedStructFieldHandler#doValid(Annotation, java.lang.reflect.Field)}.
     * If this method returns {@code false}, the probe instance is discarded and the cached supplier creates a new
     * instance for each access.
     *
     * @return whether one instance is shared across all fields using this handler class
     */
    boolean isSingleton();

    Object doRead(
            StructSerializer serializer,
            Type             root,
            Object           earlyStruct,
            StructField      field,
            Type             fieldType,
            ByteBuf          reading);

    void doWrite(
            StructSerializer serializer,
            Type             root,
            Object           struct,
            StructField      field,
            Type             fieldType,
            Object           fieldVal,
            ByteBuf          writing);
}
