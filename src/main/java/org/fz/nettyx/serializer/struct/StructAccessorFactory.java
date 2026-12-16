package org.fz.nettyx.serializer.struct;

import io.netty.buffer.ByteBuf;
import org.fz.nettyx.exception.SerializeException;
import org.fz.nettyx.serializer.struct.StructContext.StructDefinition;
import org.fz.nettyx.serializer.struct.StructContext.StructDefinition.StructField;
import org.fz.nettyx.serializer.struct.annotation.Chunk;
import org.fz.nettyx.serializer.struct.annotation.Struct;
import org.fz.nettyx.serializer.struct.annotation.ToArray;
import org.fz.nettyx.serializer.struct.basic.Basic;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Label;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;

import java.lang.annotation.Annotation;
import java.lang.invoke.MethodHandles;
import java.lang.reflect.Constructor;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import static java.lang.constant.ConstantDescs.INIT_NAME;
import static org.objectweb.asm.Opcodes.*;

/**
 * Generates and caches direct constructor/getter/setter StructAccessor implementations with ASM.
 * @author fengbinbin
 * @version 1.0
 * @since 2022 -01-16 16:39
 * */
public final class StructAccessorFactory {

    private static final AtomicReference<Map<Class<?>, StructAccessor>> STRUCT_ACCESSOR_CACHE =
            new AtomicReference<>(Map.of());

    private static final Type OBJECT_TYPE       = Type.getType(Object.class);
    private static final Type OBJECT_ARRAY_TYPE = Type.getType(Object[].class);
    private static final Type REFLECT_TYPE      = Type.getType(java.lang.reflect.Type.class);
    private static final Type SERIALIZER_TYPE   = Type.getType(StructSerializer.class);
    private static final Type BYTE_BUF_TYPE     = Type.getType(ByteBuf.class);
    private static final Type BYTE_ORDER_TYPE   = Type.getType(ByteOrder.class);
    private static final Type FIELD_TYPE        = Type.getType(StructField.class);
    private static final Type BASIC_ARRAY_TYPE  = Type.getType(Basic[].class);
    private static final Type BYTE_ARRAY_TYPE    = Type.getType(byte[].class);

    private static final String OBJECT_INTERNAL              = OBJECT_TYPE.getInternalName();
    private static final String ARRAY_LIST_INTERNAL          = Type.getInternalName(ArrayList.class);
    private static final String ACCESSOR_INTERNAL            = Type.getInternalName(StructAccessor.class);
    private static final String CONTEXT_INTERNAL             = Type.getInternalName(StructContext.class);
    private static final String SERIALIZER_INTERNAL          = SERIALIZER_TYPE.getInternalName();
    private static final String BYTE_BUF_INTERNAL            = BYTE_BUF_TYPE.getInternalName();
    private static final String FIELD_ACCESSOR_INTERNAL      = Type.getInternalName(StructAccessor.FieldAccessor.class);
    private static final String CHUNK_HANDLER_INTERNAL       = Type.getInternalName(Chunk.ChunkHandler.class);
    private static final String BASIC_INTERNAL               = Type.getInternalName(Basic.class);
    private static final String BYTE_ORDER_INTERNAL          = BYTE_ORDER_TYPE.getInternalName();
    private static final String SERIALIZE_EXCEPTION_INTERNAL = Type.getInternalName(SerializeException.class);
    private static final String BYTE_ORDER_DESCRIPTOR        = BYTE_ORDER_TYPE.getDescriptor();
    private static final String FIELD_DESCRIPTOR             = FIELD_TYPE.getDescriptor();

    private static final String NO_ARG_VOID_DESCRIPTOR    = Type.getMethodDescriptor(Type.VOID_TYPE);
    private static final String NO_ARG_INT_DESCRIPTOR     = Type.getMethodDescriptor(Type.INT_TYPE);
    private static final String NO_ARG_BOOLEAN_DESCRIPTOR = Type.getMethodDescriptor(Type.BOOLEAN_TYPE);

    private static final String ACCESSOR_CONSTRUCTOR_DESCRIPTOR =
            Type.getMethodDescriptor(Type.VOID_TYPE, Type.getType(StructField[].class));
    private static final String ACCESSOR_NEW_INSTANCE_DESCRIPTOR =
            Type.getMethodDescriptor(OBJECT_TYPE);
    private static final String ACCESSOR_READ_DESCRIPTOR =
            Type.getMethodDescriptor(OBJECT_TYPE, SERIALIZER_TYPE, REFLECT_TYPE, REFLECT_TYPE, BYTE_BUF_TYPE);
    private static final String ACCESSOR_WRITE_DESCRIPTOR =
            Type.getMethodDescriptor(Type.VOID_TYPE, SERIALIZER_TYPE, REFLECT_TYPE, REFLECT_TYPE,
                                     OBJECT_TYPE, BYTE_BUF_TYPE);

    private static final String RESOLVE_DESCRIPTOR =
            Type.getMethodDescriptor(REFLECT_TYPE, REFLECT_TYPE, REFLECT_TYPE);
    private static final String READ_FIELD_DESCRIPTOR =
            Type.getMethodDescriptor(OBJECT_TYPE, SERIALIZER_TYPE, REFLECT_TYPE, OBJECT_TYPE,
                                     REFLECT_TYPE, FIELD_TYPE, BYTE_BUF_TYPE);
    private static final String WRITE_FIELD_DESCRIPTOR =
            Type.getMethodDescriptor(Type.VOID_TYPE, SERIALIZER_TYPE, REFLECT_TYPE, OBJECT_TYPE,
                                     REFLECT_TYPE, FIELD_TYPE, OBJECT_TYPE, BYTE_BUF_TYPE);

    private static final String READ_CHUNK_DESCRIPTOR =
            Type.getMethodDescriptor(BYTE_ARRAY_TYPE, BYTE_BUF_TYPE, Type.INT_TYPE);
    private static final String WRITE_CHUNK_DESCRIPTOR =
            Type.getMethodDescriptor(Type.VOID_TYPE, BYTE_ARRAY_TYPE, BYTE_BUF_TYPE, Type.INT_TYPE);

    private static final String NEW_STRUCT_DESCRIPTOR =
            Type.getMethodDescriptor(OBJECT_TYPE, REFLECT_TYPE);
    private static final String READ_STRUCT_DESCRIPTOR =
            Type.getMethodDescriptor(OBJECT_TYPE, REFLECT_TYPE, BYTE_BUF_TYPE);
    private static final String WRITE_STRUCT_DESCRIPTOR =
            Type.getMethodDescriptor(Type.VOID_TYPE, REFLECT_TYPE, OBJECT_TYPE, BYTE_BUF_TYPE);
    private static final String READ_STRUCT_ARRAY_DESCRIPTOR =
            Type.getMethodDescriptor(OBJECT_ARRAY_TYPE, REFLECT_TYPE, BYTE_BUF_TYPE, Type.INT_TYPE, Type.BOOLEAN_TYPE);
    private static final String WRITE_STRUCT_ARRAY_DESCRIPTOR =
            Type.getMethodDescriptor(Type.VOID_TYPE, OBJECT_TYPE, REFLECT_TYPE, Type.INT_TYPE,
                                     BYTE_BUF_TYPE, Type.BOOLEAN_TYPE);
    private static final String WRITE_BASIC_ARRAY_DESCRIPTOR =
            Type.getMethodDescriptor(Type.VOID_TYPE, BASIC_ARRAY_TYPE, Type.INT_TYPE, Type.INT_TYPE,
                                     BYTE_BUF_TYPE, Type.BOOLEAN_TYPE, BYTE_ORDER_TYPE);

    private static final String BASIC_IO_DESCRIPTOR =
            Type.getMethodDescriptor(Type.VOID_TYPE, BYTE_BUF_TYPE, BYTE_ORDER_TYPE);
    private static final String BASIC_VALUE_DESCRIPTOR =
            Type.getMethodDescriptor(Type.getType(Comparable.class));
    private static final String WRITE_ZERO_DESCRIPTOR =
            Type.getMethodDescriptor(BYTE_BUF_TYPE, Type.INT_TYPE);
    private static final String LIST_ADD_DESCRIPTOR =
            Type.getMethodDescriptor(Type.BOOLEAN_TYPE, OBJECT_TYPE);
    private static final String LIST_TO_ARRAY_DESCRIPTOR =
            Type.getMethodDescriptor(OBJECT_ARRAY_TYPE, OBJECT_ARRAY_TYPE);
    private static final String EXCEPTION_CONSTRUCTOR_DESCRIPTOR =
            Type.getMethodDescriptor(Type.VOID_TYPE, Type.getType(String.class));

    private StructAccessorFactory() {
    }

    public static StructAccessor get(StructDefinition definition) {
        StructAccessor accessor = STRUCT_ACCESSOR_CACHE.get().get(definition.type());
        if (accessor == null) {
            throw new IllegalStateException("struct accessor not generated for type: " + definition.type());
        }
        return accessor;
    }

    static synchronized void generate(Collection<StructDefinition> definitions) {
        if (definitions == null || definitions.isEmpty()) return;

        Map<Class<?>, StructAccessor> accessors = new HashMap<>(STRUCT_ACCESSOR_CACHE.get());
        int cachedSize = accessors.size();
        for (StructDefinition definition : definitions) {
            if (!accessors.containsKey(definition.type())) {
                accessors.put(definition.type(), create(definition));
            }
        }
        if (accessors.size() != cachedSize) {
            STRUCT_ACCESSOR_CACHE.set(Map.copyOf(accessors));
        }
    }

    private static StructAccessor create(StructDefinition definition) {
        try {
            Class<? extends StructAccessor> accessorClass = defineAccessor(definition);
            return instantiate(accessorClass, definition.fields());
        }
        catch (ReflectiveOperationException error) {
            throw new SerializeException("failed to create ASM struct accessor for [" + definition.type() + "]", error);
        }
    }

    @SuppressWarnings("unchecked")
    private static Class<? extends StructAccessor> defineAccessor(StructDefinition definition) throws IllegalAccessException {
        Class<?> structType = definition.type();
        String structInternal = Type.getInternalName(structType);
        String internalName = structInternal + "$NettyxStructAccessor";

        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_FRAMES | ClassWriter.COMPUTE_MAXS) {
            @Override
            protected String getCommonSuperClass(String type1, String type2) {
                return OBJECT_INTERNAL;
            }
        };
        writer.visit(Opcodes.V21, ACC_PUBLIC | ACC_FINAL | ACC_SUPER, internalName, null,
                     OBJECT_INTERNAL, new String[]{ACCESSOR_INTERNAL});

        StructField[] fields = definition.fields();
        for (int i = 0; i < fields.length; i++) {
            if (needsFieldAccessorState(fields[i])) {
                writer.visitField(ACC_PRIVATE | ACC_FINAL, fieldStateName(i),
                                  FIELD_DESCRIPTOR, null, null).visitEnd();
            }
        }

        addConstructor(writer, internalName, fields);
        addNewInstance(writer, structInternal);
        addRead(writer, internalName, structInternal, fields);
        addWrite(writer, internalName, structInternal, fields);
        writer.visitEnd();

        MethodHandles.Lookup lookup = MethodHandles.privateLookupIn(structType, MethodHandles.lookup());
        return (Class<? extends StructAccessor>) lookup.defineClass(writer.toByteArray());
    }

    private static void addConstructor(ClassWriter writer, String internalName, StructField[] fields) {
        MethodVisitor method = writer.visitMethod(ACC_PUBLIC, INIT_NAME, ACCESSOR_CONSTRUCTOR_DESCRIPTOR,
                                                  null, null);
        method.visitCode();
        method.visitVarInsn(ALOAD, 0);
        method.visitMethodInsn(INVOKESPECIAL, OBJECT_INTERNAL, INIT_NAME, NO_ARG_VOID_DESCRIPTOR, false);

        for (int i = 0; i < fields.length; i++) {
            if (needsFieldAccessorState(fields[i])) {
                method.visitVarInsn(ALOAD, 0);
                method.visitVarInsn(ALOAD, 1);
                pushInt(method, i);
                method.visitInsn(AALOAD);
                method.visitFieldInsn(PUTFIELD, internalName, fieldStateName(i), FIELD_DESCRIPTOR);
            }
        }

        method.visitInsn(RETURN);
        method.visitMaxs(0, 0);
        method.visitEnd();
    }

    private static void addNewInstance(ClassWriter writer, String structInternal) {
        MethodVisitor method = writer.visitMethod(ACC_PUBLIC, "newInstance", ACCESSOR_NEW_INSTANCE_DESCRIPTOR,
                                                  null, null);
        method.visitCode();
        method.visitTypeInsn(NEW, structInternal);
        method.visitInsn(DUP);
        method.visitMethodInsn(INVOKESPECIAL, structInternal, INIT_NAME, NO_ARG_VOID_DESCRIPTOR, false);
        method.visitInsn(ARETURN);
        method.visitMaxs(0, 0);
        method.visitEnd();
    }

    private static void addRead(
            ClassWriter writer,
            String internalName,
            String structInternal,
            StructField[] fields) {
        MethodVisitor method = writer.visitMethod(ACC_PUBLIC, "read", ACCESSOR_READ_DESCRIPTOR, null, null);
        method.visitCode();
        method.visitTypeInsn(NEW, structInternal);
        method.visitInsn(DUP);
        method.visitMethodInsn(INVOKESPECIAL, structInternal, INIT_NAME, NO_ARG_VOID_DESCRIPTOR, false);
        method.visitVarInsn(ASTORE, 5);
        method.visitVarInsn(ALOAD, 2);
        method.visitVarInsn(ALOAD, 3);
        method.visitMethodInsn(INVOKESTATIC, CONTEXT_INTERNAL, "resolveType", RESOLVE_DESCRIPTOR, false);
        method.visitVarInsn(ASTORE, 6);

        for (int i = 0; i < fields.length; i++) {
            addFieldRead(method, internalName, structInternal, fields[i], i);
        }

        method.visitVarInsn(ALOAD, 5);
        method.visitInsn(ARETURN);
        method.visitMaxs(0, 0);
        method.visitEnd();
    }

    private static void addFieldRead(
            MethodVisitor method,
            String internalName,
            String structInternal,
            StructField field,
            int index) {
        Class<?> fieldType = field.wrapped().getType();

        if (isDirectBasic(field)) {
            method.visitVarInsn(ALOAD, 5);
            newBasic(method, rawFieldClass(field), field.byteOrder());
            callSetter(method, structInternal, field, fieldType);
            return;
        }

        if (isDirectStruct(field)) {
            method.visitVarInsn(ALOAD, 5);
            method.visitVarInsn(ALOAD, 1);
            loadClass(method, rawFieldClass(field));
            method.visitVarInsn(ALOAD, 4);
            method.visitMethodInsn(INVOKEVIRTUAL, SERIALIZER_INTERNAL, "readStruct", READ_STRUCT_DESCRIPTOR, false);
            castOrUnbox(method, fieldType);
            callSetter(method, structInternal, field, fieldType);
            return;
        }

        Annotation annotation = field.annotation();
        if (annotation instanceof ToArray toArray) {
            Class<?> componentClass = concreteComponentClass(field);
            StructDefinition.Category category = classifyArrayElement(componentClass);
            if (category == StructDefinition.Category.BASIC) {
                addConcreteBasicArrayRead(method, structInternal, field, fieldType, componentClass, toArray);
                return;
            }
            if (category == StructDefinition.Category.STRUCT) {
                addConcreteStructArrayRead(method, structInternal, field, fieldType, componentClass, toArray);
                return;
            }
        }

        if (annotation instanceof Chunk chunk && isDirectChunk(field)) {
            method.visitVarInsn(ALOAD, 5);
            method.visitVarInsn(ALOAD, 4);
            pushInt(method, chunk.length());
            method.visitMethodInsn(INVOKESTATIC, CHUNK_HANDLER_INTERNAL, "readChunk", READ_CHUNK_DESCRIPTOR, false);
            callSetter(method, structInternal, field, fieldType);
            return;
        }

        method.visitVarInsn(ALOAD, 5);
        callFieldRead(method, internalName, index);
        castOrUnbox(method, fieldType);
        callSetter(method, structInternal, field, fieldType);
    }

    private static void addWrite(
            ClassWriter writer,
            String internalName,
            String structInternal,
            StructField[] fields) {
        MethodVisitor method = writer.visitMethod(ACC_PUBLIC, "write", ACCESSOR_WRITE_DESCRIPTOR, null, null);
        method.visitCode();
        method.visitVarInsn(ALOAD, 4);
        method.visitTypeInsn(CHECKCAST, structInternal);
        method.visitVarInsn(ASTORE, 6);
        method.visitVarInsn(ALOAD, 2);
        method.visitVarInsn(ALOAD, 3);
        method.visitMethodInsn(INVOKESTATIC, CONTEXT_INTERNAL, "resolveType", RESOLVE_DESCRIPTOR, false);
        method.visitVarInsn(ASTORE, 7);

        for (int i = 0; i < fields.length; i++) {
            addFieldWrite(method, internalName, structInternal, fields[i], i);
        }
        method.visitInsn(RETURN);
        method.visitMaxs(0, 0);
        method.visitEnd();
    }

    private static void addFieldWrite(
            MethodVisitor method,
            String internalName,
            String structInternal,
            StructField field,
            int index) {
        Class<?> fieldType = field.wrapped().getType();

        if (isDirectBasic(field)) {
            addBasicFieldWrite(method, structInternal, field, fieldType);
            return;
        }

        if (isDirectStruct(field)) {
            addStructFieldWrite(method, structInternal, field, fieldType, rawFieldClass(field));
            return;
        }

        Annotation annotation = field.annotation();
        if (annotation instanceof ToArray toArray) {
            Class<?> componentClass = concreteComponentClass(field);
            StructDefinition.Category category = classifyArrayElement(componentClass);
            if (category == StructDefinition.Category.BASIC) {
                addConcreteBasicArrayWrite(method, structInternal, field, fieldType, componentClass, toArray);
                return;
            }
            if (category == StructDefinition.Category.STRUCT) {
                addConcreteStructArrayWrite(method, structInternal, field, fieldType, componentClass, toArray);
                return;
            }
        }

        if (annotation instanceof Chunk chunk && isDirectChunk(field)) {
            method.visitVarInsn(ALOAD, 6);
            callGetter(method, structInternal, field, fieldType);
            method.visitVarInsn(ALOAD, 5);
            pushInt(method, chunk.length());
            method.visitMethodInsn(INVOKESTATIC, CHUNK_HANDLER_INTERNAL, "writeChunk", WRITE_CHUNK_DESCRIPTOR, false);
            return;
        }

        method.visitVarInsn(ALOAD, 6);
        callGetter(method, structInternal, field, fieldType);
        box(method, fieldType);
        method.visitVarInsn(ASTORE, 8);
        callFieldWrite(method, internalName, index, 8);
    }

    private static void addConcreteBasicArrayRead(
            MethodVisitor method,
            String structInternal,
            StructField field,
            Class<?> fieldType,
            Class<?> componentClass,
            ToArray toArray) {
        method.visitVarInsn(ALOAD, 5);
        if (toArray.flexible()) {
            readFlexibleBasicArray(method, componentClass, field.byteOrder());
        }
        else {
            readFixedBasicArray(method, componentClass, field.byteOrder(), toArray.length());
        }
        castOrUnbox(method, fieldType);
        callSetter(method, structInternal, field, fieldType);
    }

    private static void readFixedBasicArray(
            MethodVisitor method,
            Class<?> componentClass,
            ByteOrder byteOrder,
            int length) {
        String componentInternal = Type.getInternalName(componentClass);
        pushInt(method, length);
        method.visitTypeInsn(ANEWARRAY, componentInternal);
        method.visitVarInsn(ASTORE, 8);
        pushInt(method, 0);
        method.visitVarInsn(ISTORE, 9);

        Label loopStart = new Label();
        Label loopEnd = new Label();
        method.visitLabel(loopStart);
        method.visitVarInsn(ILOAD, 9);
        pushInt(method, length);
        method.visitJumpInsn(IF_ICMPGE, loopEnd);
        method.visitVarInsn(ALOAD, 8);
        method.visitVarInsn(ILOAD, 9);
        newBasic(method, componentClass, byteOrder);
        method.visitInsn(AASTORE);
        method.visitIincInsn(9, 1);
        method.visitJumpInsn(GOTO, loopStart);
        method.visitLabel(loopEnd);
        method.visitVarInsn(ALOAD, 8);
    }

    private static void readFlexibleBasicArray(
            MethodVisitor method,
            Class<?> componentClass,
            ByteOrder byteOrder) {
        String componentInternal = Type.getInternalName(componentClass);
        method.visitTypeInsn(NEW, ARRAY_LIST_INTERNAL);
        method.visitInsn(DUP);
        method.visitMethodInsn(INVOKESPECIAL, ARRAY_LIST_INTERNAL, INIT_NAME, NO_ARG_VOID_DESCRIPTOR, false);
        method.visitVarInsn(ASTORE, 8);

        Label loopStart = new Label();
        Label loopEnd = new Label();
        method.visitLabel(loopStart);
        method.visitVarInsn(ALOAD, 4);
        method.visitMethodInsn(INVOKEVIRTUAL, BYTE_BUF_INTERNAL, "isReadable", NO_ARG_BOOLEAN_DESCRIPTOR, false);
        method.visitJumpInsn(IFEQ, loopEnd);
        method.visitVarInsn(ALOAD, 4);
        method.visitMethodInsn(INVOKEVIRTUAL, BYTE_BUF_INTERNAL, "readerIndex", NO_ARG_INT_DESCRIPTOR, false);
        method.visitVarInsn(ISTORE, 9);
        method.visitVarInsn(ALOAD, 8);
        newBasic(method, componentClass, byteOrder);
        method.visitMethodInsn(INVOKEVIRTUAL, ARRAY_LIST_INTERNAL, "add", LIST_ADD_DESCRIPTOR, false);
        method.visitInsn(POP);

        Label readProgressed = new Label();
        method.visitVarInsn(ALOAD, 4);
        method.visitMethodInsn(INVOKEVIRTUAL, BYTE_BUF_INTERNAL, "readerIndex", NO_ARG_INT_DESCRIPTOR, false);
        method.visitVarInsn(ILOAD, 9);
        method.visitJumpInsn(IF_ICMPNE, readProgressed);
        method.visitTypeInsn(NEW, SERIALIZE_EXCEPTION_INTERNAL);
        method.visitInsn(DUP);
        method.visitLdcInsn("flexible array element did not consume any bytes, element type: ["
                            + componentClass.getTypeName() + "]");
        method.visitMethodInsn(INVOKESPECIAL, SERIALIZE_EXCEPTION_INTERNAL, INIT_NAME,
                               EXCEPTION_CONSTRUCTOR_DESCRIPTOR, false);
        method.visitInsn(ATHROW);
        method.visitLabel(readProgressed);
        method.visitJumpInsn(GOTO, loopStart);
        method.visitLabel(loopEnd);

        method.visitVarInsn(ALOAD, 8);
        method.visitVarInsn(ALOAD, 8);
        method.visitMethodInsn(INVOKEVIRTUAL, ARRAY_LIST_INTERNAL, "size", NO_ARG_INT_DESCRIPTOR, false);
        method.visitTypeInsn(ANEWARRAY, componentInternal);
        method.visitMethodInsn(INVOKEVIRTUAL, ARRAY_LIST_INTERNAL, "toArray", LIST_TO_ARRAY_DESCRIPTOR, false);
    }

    private static void addConcreteStructArrayRead(
            MethodVisitor method,
            String structInternal,
            StructField field,
            Class<?> fieldType,
            Class<?> componentClass,
            ToArray toArray) {
        method.visitVarInsn(ALOAD, 5);
        method.visitVarInsn(ALOAD, 1);
        loadClass(method, componentClass);
        method.visitVarInsn(ALOAD, 4);
        pushInt(method, toArray.length());
        pushBoolean(method, toArray.flexible());
        method.visitMethodInsn(INVOKEVIRTUAL, SERIALIZER_INTERNAL, "readStructArray",
                               READ_STRUCT_ARRAY_DESCRIPTOR, false);
        castOrUnbox(method, fieldType);
        callSetter(method, structInternal, field, fieldType);
    }

    private static void addBasicFieldWrite(
            MethodVisitor method,
            String structInternal,
            StructField field,
            Class<?> fieldType) {
        method.visitVarInsn(ALOAD, 6);
        callGetter(method, structInternal, field, fieldType);
        method.visitVarInsn(ASTORE, 8);

        Label notNull = new Label();
        Label end = new Label();
        method.visitVarInsn(ALOAD, 8);
        method.visitJumpInsn(IFNONNULL, notNull);
        method.visitVarInsn(ALOAD, 5);
        pushInt(method, StructContext.getBasicSize(rawFieldClass(field)));
        method.visitMethodInsn(INVOKEVIRTUAL, BYTE_BUF_INTERNAL, "writeZero", WRITE_ZERO_DESCRIPTOR, false);
        method.visitInsn(POP);
        method.visitJumpInsn(GOTO, end);

        method.visitLabel(notNull);
        method.visitVarInsn(ALOAD, 8);
        method.visitTypeInsn(CHECKCAST, BASIC_INTERNAL);
        method.visitVarInsn(ASTORE, 9);

        Label hasValue = new Label();
        method.visitVarInsn(ALOAD, 9);
        method.visitMethodInsn(INVOKEVIRTUAL, BASIC_INTERNAL, "value", BASIC_VALUE_DESCRIPTOR, false);
        method.visitJumpInsn(IFNONNULL, hasValue);
        method.visitVarInsn(ALOAD, 5);
        method.visitVarInsn(ALOAD, 9);
        method.visitMethodInsn(INVOKEVIRTUAL, BASIC_INTERNAL, "size", NO_ARG_INT_DESCRIPTOR, false);
        method.visitMethodInsn(INVOKEVIRTUAL, BYTE_BUF_INTERNAL, "writeZero", WRITE_ZERO_DESCRIPTOR, false);
        method.visitInsn(POP);
        method.visitJumpInsn(GOTO, end);

        method.visitLabel(hasValue);
        method.visitVarInsn(ALOAD, 9);
        method.visitVarInsn(ALOAD, 5);
        loadByteOrder(method, field.byteOrder());
        method.visitMethodInsn(INVOKEVIRTUAL, BASIC_INTERNAL, "write", BASIC_IO_DESCRIPTOR, false);
        method.visitLabel(end);
    }

    private static void addStructFieldWrite(
            MethodVisitor method,
            String structInternal,
            StructField field,
            Class<?> fieldType,
            Class<?> fieldClass) {
        method.visitVarInsn(ALOAD, 6);
        callGetter(method, structInternal, field, fieldType);
        method.visitVarInsn(ASTORE, 8);

        Label notNull = new Label();
        method.visitVarInsn(ALOAD, 8);
        method.visitJumpInsn(IFNONNULL, notNull);
        loadClass(method, fieldClass);
        method.visitMethodInsn(INVOKESTATIC, SERIALIZER_INTERNAL, "newStruct", NEW_STRUCT_DESCRIPTOR, false);
        method.visitVarInsn(ASTORE, 8);
        method.visitLabel(notNull);
        method.visitVarInsn(ALOAD, 1);
        loadClass(method, fieldClass);
        method.visitVarInsn(ALOAD, 8);
        method.visitVarInsn(ALOAD, 5);
        method.visitMethodInsn(INVOKEVIRTUAL, SERIALIZER_INTERNAL, "writeStruct", WRITE_STRUCT_DESCRIPTOR, false);
    }

    private static void addConcreteBasicArrayWrite(
            MethodVisitor method,
            String structInternal,
            StructField field,
            Class<?> fieldType,
            Class<?> componentClass,
            ToArray toArray) {
        method.visitVarInsn(ALOAD, 1);
        method.visitVarInsn(ALOAD, 6);
        callGetter(method, structInternal, field, fieldType);
        method.visitTypeInsn(CHECKCAST, BASIC_ARRAY_TYPE.getInternalName());
        pushInt(method, StructContext.getBasicSize(componentClass));
        pushInt(method, toArray.length());
        method.visitVarInsn(ALOAD, 5);
        pushBoolean(method, toArray.flexible());
        loadByteOrder(method, field.byteOrder());
        method.visitMethodInsn(INVOKEVIRTUAL, SERIALIZER_INTERNAL, "writeBasicArray",
                               WRITE_BASIC_ARRAY_DESCRIPTOR, false);
    }

    private static void addConcreteStructArrayWrite(
            MethodVisitor method,
            String structInternal,
            StructField field,
            Class<?> fieldType,
            Class<?> componentClass,
            ToArray toArray) {
        method.visitVarInsn(ALOAD, 1);
        method.visitVarInsn(ALOAD, 6);
        callGetter(method, structInternal, field, fieldType);
        loadClass(method, componentClass);
        pushInt(method, toArray.length());
        method.visitVarInsn(ALOAD, 5);
        pushBoolean(method, toArray.flexible());
        method.visitMethodInsn(INVOKEVIRTUAL, SERIALIZER_INTERNAL, "writeStructArray",
                               WRITE_STRUCT_ARRAY_DESCRIPTOR, false);
    }

    private static void callFieldRead(MethodVisitor method, String internalName, int index) {
        method.visitVarInsn(ALOAD, 1);
        method.visitVarInsn(ALOAD, 2);
        method.visitVarInsn(ALOAD, 5);
        method.visitVarInsn(ALOAD, 6);
        loadStateField(method, internalName, fieldStateName(index));
        method.visitVarInsn(ALOAD, 4);
        method.visitMethodInsn(INVOKESTATIC, FIELD_ACCESSOR_INTERNAL, "readField", READ_FIELD_DESCRIPTOR, false);
    }

    private static void callFieldWrite(MethodVisitor method, String internalName, int index, int valueLocal) {
        method.visitVarInsn(ALOAD, 1);
        method.visitVarInsn(ALOAD, 2);
        method.visitVarInsn(ALOAD, 6);
        method.visitVarInsn(ALOAD, 7);
        loadStateField(method, internalName, fieldStateName(index));
        method.visitVarInsn(ALOAD, valueLocal);
        method.visitVarInsn(ALOAD, 5);
        method.visitMethodInsn(INVOKESTATIC, FIELD_ACCESSOR_INTERNAL, "writeField", WRITE_FIELD_DESCRIPTOR, false);
    }

    private static void newBasic(MethodVisitor method, Class<?> basicClass, ByteOrder byteOrder) {
        String basicInternal = Type.getInternalName(basicClass);
        method.visitTypeInsn(NEW, basicInternal);
        method.visitInsn(DUP);
        method.visitVarInsn(ALOAD, 4);
        loadByteOrder(method, byteOrder);
        method.visitMethodInsn(INVOKESPECIAL, basicInternal, INIT_NAME, BASIC_IO_DESCRIPTOR, false);
    }

    private static void callGetter(MethodVisitor method, String structInternal, StructField field, Class<?> fieldType) {
        method.visitMethodInsn(INVOKEVIRTUAL, structInternal, field.getterName(),
                               Type.getMethodDescriptor(Type.getType(fieldType)), false);
    }

    private static void callSetter(MethodVisitor method, String structInternal, StructField field, Class<?> fieldType) {
        method.visitMethodInsn(INVOKEVIRTUAL, structInternal, field.setterName(),
                               Type.getMethodDescriptor(Type.VOID_TYPE, Type.getType(fieldType)), false);
    }

    private static void loadStateField(MethodVisitor method, String internalName, String name) {
        method.visitVarInsn(ALOAD, 0);
        method.visitFieldInsn(GETFIELD, internalName, name, FIELD_DESCRIPTOR);
    }

    private static void loadClass(MethodVisitor method, Class<?> clazz) {
        method.visitLdcInsn(Type.getType(clazz));
    }

    private static void loadByteOrder(MethodVisitor method, ByteOrder byteOrder) {
        method.visitFieldInsn(GETSTATIC, BYTE_ORDER_INTERNAL, byteOrderFieldName(byteOrder), BYTE_ORDER_DESCRIPTOR);
    }

    private static void pushBoolean(MethodVisitor method, boolean value) {
        method.visitInsn(value ? ICONST_1 : ICONST_0);
    }

    private static void pushInt(MethodVisitor method, int value) {
        if (value >= -1 && value <= 5) method.visitInsn(ICONST_0 + value);
        else if (value <= Byte.MAX_VALUE) method.visitIntInsn(BIPUSH, value);
        else if (value <= Short.MAX_VALUE) method.visitIntInsn(SIPUSH, value);
        else method.visitLdcInsn(value);
    }

    private static void castOrUnbox(MethodVisitor method, Class<?> type) {
        if (!type.isPrimitive()) {
            method.visitTypeInsn(CHECKCAST, Type.getType(type).getInternalName());
            return;
        }
        Primitive primitive = Primitive.of(type);
        String wrapperInternal = primitive.wrapperType.getInternalName();
        method.visitTypeInsn(CHECKCAST, wrapperInternal);
        method.visitMethodInsn(INVOKEVIRTUAL, wrapperInternal, primitive.unboxMethod,
                               Type.getMethodDescriptor(Type.getType(type)), false);
    }

    private static void box(MethodVisitor method, Class<?> type) {
        if (!type.isPrimitive()) return;
        Type wrapperType = Primitive.of(type).wrapperType;
        method.visitMethodInsn(INVOKESTATIC, wrapperType.getInternalName(), "valueOf",
                               Type.getMethodDescriptor(wrapperType, Type.getType(type)), false);
    }

    private static StructAccessor instantiate(
            Class<? extends StructAccessor> accessorClass,
            StructField[] fields) throws ReflectiveOperationException {
        Constructor<? extends StructAccessor> constructor = accessorClass.getConstructor(StructField[].class);
        return constructor.newInstance((Object) fields);
    }

    private static boolean needsFieldAccessorState(StructField field) {
        if (isDirectBasic(field) || isDirectStruct(field)) return false;
        Annotation annotation = field.annotation();
        if (annotation instanceof ToArray) {
            return classifyArrayElement(concreteComponentClass(field)) == StructDefinition.Category.HANDLER;
        }
        return !(annotation instanceof Chunk && isDirectChunk(field));
    }

    private static boolean isDirectChunk(StructField field) {
        return field.wrapped().getType() == byte[].class
               && StructContext.ANNOTATION_HANDLER_MAPPING_CACHE.get(Chunk.class) == Chunk.ChunkHandler.class
               && field.handler().getClass() == Chunk.ChunkHandler.class;
    }

    private static boolean isDirectBasic(StructField field) {
        return field.category() == StructDefinition.Category.BASIC;
    }

    private static boolean isDirectStruct(StructField field) {
        return field.category() == StructDefinition.Category.STRUCT;
    }

    private static Class<?> rawFieldClass(StructField field) {
        return (Class<?>) field.wrapped().getGenericType();
    }

    private static Class<?> concreteComponentClass(StructField field) {
        java.lang.reflect.Type fieldType = field.wrapped().getGenericType();
        return fieldType instanceof Class<?> fieldClass ? fieldClass.getComponentType() : null;
    }

    private static StructDefinition.Category classifyArrayElement(Class<?> componentClass) {
        if (componentClass == null) return StructDefinition.Category.HANDLER;
        if (Basic.class.isAssignableFrom(componentClass)) return StructDefinition.Category.BASIC;
        return Struct.Endian.findStruct(componentClass) != null
               ? StructDefinition.Category.STRUCT : StructDefinition.Category.HANDLER;
    }

    private static String byteOrderFieldName(ByteOrder byteOrder) {
        return byteOrder == ByteOrder.BIG_ENDIAN ? "BIG_ENDIAN" : "LITTLE_ENDIAN";
    }

    private static String fieldStateName(int index) {
        return "field" + index;
    }

    /**
     * Identifies the wrapper class and unboxing method used to generate primitive field access.
     *
     * @author fengbinbin
     * @version 1.0
     * @since 2026-07-29
     */
    private record Primitive(Type wrapperType, String unboxMethod) {
        private Primitive(Class<?> wrapper, String unboxMethod) {
            this(Type.getType(wrapper), unboxMethod);
        }

        static Primitive of(Class<?> type) {
            if (type == boolean.class) return new Primitive(Boolean.class, "booleanValue");
            if (type == byte.class) return new Primitive(Byte.class, "byteValue");
            if (type == char.class) return new Primitive(Character.class, "charValue");
            if (type == short.class) return new Primitive(Short.class, "shortValue");
            if (type == int.class) return new Primitive(Integer.class, "intValue");
            if (type == long.class) return new Primitive(Long.class, "longValue");
            if (type == float.class) return new Primitive(Float.class, "floatValue");
            if (type == double.class) return new Primitive(Double.class, "doubleValue");
            throw new IllegalArgumentException("unsupported primitive type: " + type);
        }
    }
}
