package org.fz.nettyx.beanmodel.primitive;

import io.netty.buffer.ByteBuf;
import org.fz.nettyx.serializer.struct.AnnotatedStructFieldHandler;
import org.fz.nettyx.serializer.struct.StructSerializer;
import org.fz.nettyx.serializer.struct.StructContext.StructDefinition.StructField;

import java.lang.reflect.Field;
import java.lang.reflect.Type;

/**
 * Reads and writes annotated Java primitives with the corresponding {@code ByteBuf} operations.
 *
 * @author fengbinbin
 * @version 1.0
 * @since 2026-07-29
 */
public class PrimitiveFieldHandler implements AnnotatedStructFieldHandler<PrimitiveField> {

    @Override
    public boolean isSingleton() {
        return false;
    }

    @Override
    public void doValid(PrimitiveField annotation, Field field) {}

    @Override
    public Object doRead(
            StructSerializer serializer,
            Type root,
            Object earlyStruct,
            StructField field,
            Type fieldType,
            ByteBuf reading,
            PrimitiveField annotation) {
        if (fieldType == boolean.class) return reading.readBoolean();
        if (fieldType == byte.class) return reading.readByte();
        if (fieldType == char.class) return reading.readChar();
        if (fieldType == short.class) return reading.readShort();
        if (fieldType == int.class) return reading.readInt();
        if (fieldType == long.class) return reading.readLong();
        if (fieldType == float.class) return reading.readFloat();
        if (fieldType == double.class) return reading.readDouble();
        throw new IllegalArgumentException("unsupported primitive type: " + fieldType);
    }

    @Override
    public void doWrite(
            StructSerializer serializer,
            Type root,
            Object struct,
            StructField field,
            Type fieldType,
            Object fieldVal,
            ByteBuf writing,
            PrimitiveField annotation) {
        if (fieldType == boolean.class) writing.writeBoolean((Boolean) fieldVal);
        else if (fieldType == byte.class) writing.writeByte((Byte) fieldVal);
        else if (fieldType == char.class) writing.writeChar((Character) fieldVal);
        else if (fieldType == short.class) writing.writeShort((Short) fieldVal);
        else if (fieldType == int.class) writing.writeInt((Integer) fieldVal);
        else if (fieldType == long.class) writing.writeLong((Long) fieldVal);
        else if (fieldType == float.class) writing.writeFloat((Float) fieldVal);
        else if (fieldType == double.class) writing.writeDouble((Double) fieldVal);
        else throw new IllegalArgumentException("unsupported primitive type: " + fieldType);
    }
}
