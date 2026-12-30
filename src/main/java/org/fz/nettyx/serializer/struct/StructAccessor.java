package org.fz.nettyx.serializer.struct;

import io.netty.buffer.ByteBuf;
import org.fz.nettyx.exception.TypeJudgmentException;
import org.fz.nettyx.serializer.struct.StructContext.StructDefinition.StructField;
import org.fz.nettyx.serializer.struct.annotation.ToArray;
import org.fz.nettyx.serializer.struct.basic.Basic;

import java.lang.reflect.Type;

import static org.fz.nettyx.serializer.struct.annotation.ToArray.ToArrayHandler.getComponentType;

/**
 * Generated constructor, reader and writer for a struct type.
 * @author fengbinbin
 * @version 1.0
 * @since 2022 -01-16 16:39
 */
public interface StructAccessor
{

    Object newInstance();

    Object read(StructSerializer serializer, Type root, Type structType, ByteBuf buf);

    void write(StructSerializer serializer, Type root, Type structType, Object struct, ByteBuf buf);

    /**
     * Runtime field access for generated accessors, including those in other packages.
     */
    @SuppressWarnings("java:S9398")
    final class FieldAccessor
    {

        private FieldAccessor() {
        }

        public static Object readField(
                StructSerializer serializer,
                Type root,
                Object struct,
                Type actualStructType,
                StructField field,
                ByteBuf buf)
        {
            Type fieldType = field.type(actualStructType);
            if (field.annotation() instanceof ToArray toArray)
                return readArray(serializer, root, field, fieldType, buf, toArray);

            StructFieldHandler handler = field.handler();
            if (handler != null) return handler.doRead(serializer, root, struct, field, fieldType, buf);
            if (serializer.isBasic(fieldType)) return serializer.readBasic((Class<?>) fieldType, field.byteOrder(), buf);
            if (serializer.isStruct(fieldType)) return serializer.readStruct(fieldType, buf);
            throw new TypeJudgmentException(field.wrapped());
        }

        public static void writeField(
                StructSerializer serializer,
                Type root,
                Object struct,
                Type actualStructType,
                StructField field,
                Object value,
                ByteBuf buf)
        {
            Type fieldType = field.type(actualStructType);
            if (field.annotation() instanceof ToArray toArray) {
                writeArray(serializer, root, field, fieldType, value, buf, toArray);
                return;
            }

            StructFieldHandler handler = field.handler();
            if (handler != null) {
                handler.doWrite(serializer, root, struct, field, fieldType, value, buf);
                return;
            }
            if (serializer.isBasic(fieldType)) {
                if (value == null) buf.writeZero(StructContext.getBasicSize(fieldType));
                else               serializer.writeBasic((Basic<?>) value, field.byteOrder(), buf);
                return;
            }
            if (serializer.isStruct(fieldType)) {
                serializer.writeStruct(fieldType, value != null ? value : StructSerializer.newStruct(fieldType), buf);
                return;
            }
            throw new TypeJudgmentException(field.wrapped());
        }

        private static Object readArray(
                StructSerializer serializer,
                Type root,
                StructField field,
                Type fieldType,
                ByteBuf buf,
                ToArray toArray)
        {
            int length = toArray.length();
            boolean flexible = toArray.flexible();
            Type componentType = componentType(root, field, fieldType);
            if (serializer.isBasic(componentType))
                return serializer.readBasicArray((Class<?>) componentType, field.byteOrder(), buf, length, flexible);
            else
                return serializer.readStructArray(componentType, buf, length, flexible);
        }

        private static void writeArray(
                StructSerializer serializer,
                Type root,
                StructField field,
                Type fieldType,
                Object value,
                ByteBuf buf,
                ToArray toArray) {
            int length = toArray.length();
            boolean flexible = toArray.flexible();
            Type componentType = componentType(root, field, fieldType);
            if (serializer.isBasic(componentType)) {
                serializer.writeBasicArray((Basic<?>[]) value, StructContext.getBasicSize(componentType),
                                           length, buf, flexible, field.byteOrder());
            }
            else serializer.writeStructArray(value, componentType, length, buf, flexible);
        }

        private static Type componentType(Type root, StructField field, Type fieldType) {
            Class<?> componentClass = concreteComponentClass(field);
            return componentClass != null ? componentClass : getComponentType(root, fieldType);
        }

        private static Class<?> concreteComponentClass(StructField field) {
            return field.wrapped().getGenericType() instanceof Class<?> fieldClass
                   ? fieldClass.getComponentType() : null;
        }
    }
}
