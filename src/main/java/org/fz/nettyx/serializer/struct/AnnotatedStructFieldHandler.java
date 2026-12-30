package org.fz.nettyx.serializer.struct;

import io.netty.buffer.ByteBuf;
import org.fz.nettyx.serializer.struct.StructContext.StructDefinition.StructField;

import java.lang.annotation.Annotation;
import java.lang.reflect.Field;
import java.lang.reflect.Type;

/**
 * A field handler discovered by the annotation type it declares.
 *
 * @param <A> field annotation bound to this handler during scanning
 */
public interface AnnotatedStructFieldHandler<A extends Annotation> extends StructFieldHandler {

    /**
     * Validates one annotated field during scanning. A singleton handler may receive calls for multiple fields,
     * so implementations must not keep field-specific state here.
     */
    void doValid(A annotation, Field field);

    Object doRead(
            StructSerializer serializer,
            Type             root,
            Object           earlyStruct,
            StructField      field,
            Type             fieldType,
            ByteBuf          reading,
            A                annotation);

    void doWrite(
            StructSerializer serializer,
            Type             root,
            Object           struct,
            StructField      field,
            Type             fieldType,
            Object           fieldVal,
            ByteBuf          writing,
            A                annotation);

    @Override
    default Object doRead(StructSerializer serializer, Type root, Object earlyStruct, StructField field,
                          Type fieldType, ByteBuf reading) {
        return doRead(serializer, root, earlyStruct, field, fieldType, reading, field.annotation());
    }

    @Override
    default void doWrite(StructSerializer serializer, Type root, Object struct, StructField field,
                         Type fieldType, Object fieldVal, ByteBuf writing) {
        doWrite(serializer, root, struct, field, fieldType, fieldVal, writing, field.annotation());
    }
}
