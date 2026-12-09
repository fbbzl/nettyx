package org.fz.nettyx.serializer.struct;

import io.netty.buffer.ByteBuf;
import org.fz.nettyx.exception.TypeJudgmentException;
import org.fz.nettyx.serializer.struct.StructContext.StructDefinition.StructField;
import org.fz.nettyx.serializer.struct.basic.Basic;

import java.lang.annotation.Annotation;
import java.lang.reflect.Field;
import java.lang.reflect.Type;

/**
 * The top-level parent class of all custom serialization processors default is not singleton
 *
 * @author fengbinbin
 * @version 1.0
 * @since 2022 -01-16 16:39
 */
@SuppressWarnings("all")
public interface StructFieldHandler<A extends Annotation> {

    StructFieldHandler<? extends Annotation> DEFAULT_STRUCT_FIELD_HANDLER = new StructFieldHandler() {
        @Override
        public boolean isSingleton() {
            return true;
        }
    };

    /**
     * config the handler instance if is singleton
     *
     * @return if is singleton handler
     */
    default boolean isSingleton() {
        return false;
    }

    default void doValid(A annotation, Field field) {}

    default Object doRead(
            StructSerializer serializer,
            Type             root,
            Object           earlyStruct,
            StructField      field,
            Type             fieldType,
            ByteBuf          reading,
            A                annotation)
    {
        if (serializer.isBasic(fieldType))  return serializer.readBasic((Class<? extends Basic<?>>) fieldType, field.byteOrder(), reading);
        if (serializer.isStruct(fieldType)) return serializer.readStruct(fieldType, reading);

        throw new TypeJudgmentException(field.wrapped());
    }

    default void doWrite(
            StructSerializer serializer,
            Type             root,
            Object           struct,
            StructField      field,
            Type             fieldType,
            Object           fieldVal,
            ByteBuf          writing,
            A                annotation)
    {
        if (serializer.isBasic(fieldType)) {
            if (fieldVal != null) serializer.writeBasic((Basic<?>) fieldVal, field.byteOrder(), writing);
            else                  writing.writeZero(StructContext.getBasicSize(fieldType));
            return;
        }
        if (serializer.isStruct(fieldType)) {
            if (fieldVal != null) serializer.writeStruct(fieldType, fieldVal, writing);
            else                  serializer.writeStruct(fieldType, StructSerializer.newStruct(fieldType), writing);
            return;
        }
        throw new TypeJudgmentException(field.wrapped());
    }

}
