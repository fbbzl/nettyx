package org.fz.nettyx.serializer.struct;

import io.netty.buffer.ByteBuf;
import org.fz.nettyx.serializer.struct.StructContext.StructDefinition.StructField;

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
     * @return whether the same instance can be reused for all accesses to this field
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
