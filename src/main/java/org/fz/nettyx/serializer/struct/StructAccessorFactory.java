package org.fz.nettyx.serializer.struct;

import com.google.common.primitives.Primitives;
import io.netty.buffer.ByteBuf;
import org.fz.nettyx.exception.SerializeException;
import org.fz.nettyx.serializer.struct.StructContext.StructDefinition;
import org.fz.nettyx.serializer.struct.StructContext.StructDefinition.Category;
import org.fz.nettyx.serializer.struct.StructContext.StructDefinition.StructField;
import org.fz.nettyx.serializer.struct.annotation.Chunk;
import org.fz.nettyx.serializer.struct.annotation.Struct;
import org.fz.nettyx.serializer.struct.annotation.ToArray;
import org.fz.nettyx.serializer.struct.basic.Basic;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Label;
import org.objectweb.asm.Type;
import org.objectweb.asm.commons.GeneratorAdapter;
import org.objectweb.asm.commons.Method;

import java.lang.invoke.MethodHandles;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import static java.lang.constant.ConstantDescs.INIT_NAME;
import static org.objectweb.asm.Opcodes.*;
import static org.objectweb.asm.Type.BOOLEAN_TYPE;
import static org.objectweb.asm.Type.INT_TYPE;
import static org.objectweb.asm.Type.VOID_TYPE;
import static org.objectweb.asm.commons.GeneratorAdapter.EQ;
import static org.objectweb.asm.commons.GeneratorAdapter.GE;
import static org.objectweb.asm.commons.GeneratorAdapter.NE;

/**
 * Generates and caches direct constructor/getter/setter StructAccessor implementations with ASM.
 *
 * @author fengbinbin
 * @version 1.0
 * @since 2022 -01-16 16:39
 */
public final class StructAccessorFactory {

    private static final AtomicReference<Map<Class<?>, StructAccessor>> STRUCT_ACCESSOR_CACHE =
            new AtomicReference<>(Map.of());

    private static final Type OBJECT         = Type.getType(Object.class);
    private static final Type OBJECT_ARRAY   = Type.getType(Object[].class);
    private static final Type ARRAY_LIST     = Type.getType(ArrayList.class);
    private static final Type REFLECT_TYPE   = Type.getType(java.lang.reflect.Type.class);
    private static final Type SERIALIZER     = Type.getType(StructSerializer.class);
    private static final Type CONTEXT        = Type.getType(StructContext.class);
    private static final Type FIELD          = Type.getType(StructField.class);
    private static final Type FIELD_ACCESSOR = Type.getType(StructAccessor.FieldAccessor.class);
    private static final Type CHUNK_HANDLER  = Type.getType(Chunk.ChunkHandler.class);
    private static final Type BASIC          = Type.getType(Basic.class);
    private static final Type BASIC_ARRAY    = Type.getType(Basic[].class);
    private static final Type BYTE_ARRAY     = Type.getType(byte[].class);
    private static final Type BYTE_BUF       = Type.getType(ByteBuf.class);
    private static final Type BYTE_ORDER     = Type.getType(ByteOrder.class);

    private static final Method NO_ARGS      = method(INIT_NAME, VOID_TYPE);
    private static final Method NEW_BASIC    = method(INIT_NAME, VOID_TYPE, BYTE_BUF, BYTE_ORDER);
    private static final Method RESOLVE_TYPE = method("resolveType", REFLECT_TYPE, REFLECT_TYPE, REFLECT_TYPE);
    private static final Method SIZE         = method("size", INT_TYPE);
    private static final Method READER_INDEX = method("readerIndex", INT_TYPE);
    private static final Method READ_FIELD   = method("readField", OBJECT, SERIALIZER, REFLECT_TYPE, OBJECT,
                                                      REFLECT_TYPE, FIELD, BYTE_BUF);
    private static final Method WRITE_FIELD  = method("writeField", VOID_TYPE, SERIALIZER, REFLECT_TYPE, OBJECT,
                                                      REFLECT_TYPE, FIELD, OBJECT, BYTE_BUF);
    private static final Method READ_STRUCT_ARRAY  = method("readStructArray", OBJECT_ARRAY, REFLECT_TYPE, BYTE_BUF,
                                                            INT_TYPE, BOOLEAN_TYPE);
    private static final Method WRITE_STRUCT_ARRAY = method("writeStructArray", VOID_TYPE, OBJECT, REFLECT_TYPE,
                                                            INT_TYPE, BYTE_BUF, BOOLEAN_TYPE);
    private static final Method WRITE_BASIC_ARRAY  = method("writeBasicArray", VOID_TYPE, BASIC_ARRAY, INT_TYPE,
                                                            INT_TYPE, BYTE_BUF, BOOLEAN_TYPE, BYTE_ORDER);

    private static final int SERIALIZER_ARG = 0;
    private static final int READ_BUF_ARG   = 3;
    private static final int WRITE_BEAN_ARG = 3;
    private static final int WRITE_BUF_ARG  = 4;

    private final ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_FRAMES) {
        @Override
        protected String getCommonSuperClass(String type1, String type2) {
            return OBJECT.getInternalName();
        }
    };

    private final Type struct;
    private final Type accessor;

    private final GeneratorAdapter constructor;
    private final GeneratorAdapter read;
    private final GeneratorAdapter write;

    private final int readBean;
    private final int writeBean;
    private final int readType;
    private final int writeType;
    private final int value;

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
            Class<?> type = definition.type();
            StructField[] fields = definition.fields();
            byte[] bytecode = new StructAccessorFactory(type).generateClass(fields);
            MethodHandles.Lookup lookup = MethodHandles.privateLookupIn(type, MethodHandles.lookup());
            return lookup.defineClass(bytecode).asSubclass(StructAccessor.class)
                         .getConstructor(StructField[].class).newInstance((Object) fields);
        }
        catch (ReflectiveOperationException error) {
            throw new SerializeException("failed to create ASM struct accessor for [" + definition.type() + "]", error);
        }
    }

    private StructAccessorFactory(Class<?> type) {
        struct   = Type.getType(type);
        accessor = Type.getObjectType(struct.getInternalName() + "$NettyxStructAccessor");
        writer.visit(V21, ACC_PUBLIC | ACC_FINAL | ACC_SUPER, accessor.getInternalName(), null,
                     OBJECT.getInternalName(), new String[]{Type.getInternalName(StructAccessor.class)});

        constructor = begin(method(INIT_NAME, VOID_TYPE, Type.getType(StructField[].class)));
        constructor.loadThis();
        constructor.invokeConstructor(OBJECT, NO_ARGS);

        GeneratorAdapter newInstance = begin(method("newInstance", OBJECT));
        construct(newInstance, struct);
        end(newInstance);

        read = begin(method("read", OBJECT, SERIALIZER, REFLECT_TYPE, REFLECT_TYPE, BYTE_BUF));
        readBean = read.newLocal(struct);
        construct(read, struct);
        read.storeLocal(readBean);
        readType = resolveType(read);

        write = begin(method("write", VOID_TYPE, SERIALIZER, REFLECT_TYPE, REFLECT_TYPE, OBJECT, BYTE_BUF));
        writeBean = write.newLocal(struct);
        write.loadArg(WRITE_BEAN_ARG);
        write.checkCast(struct);
        write.storeLocal(writeBean);
        writeType = resolveType(write);
        value = write.newLocal(OBJECT);
    }

    private byte[] generateClass(StructField[] fields) {
        for (int i = 0; i < fields.length; i++) {
            addField(fields[i], i);
        }
        end(constructor);
        read.loadLocal(readBean);
        end(read);
        end(write);
        writer.visitEnd();
        return writer.toByteArray();
    }

    private void addField(StructField field, int index) {
        Type type = Type.getType(field.wrapped().getType());
        read.loadLocal(readBean);
        write.loadLocal(writeBean);
        write.invokeVirtual(struct, method(field.getterName(), type));
        write.valueOf(type);
        write.storeLocal(value);

        if (field.category() == Category.BASIC) {
            addBasic(field, type);
        }
        else if (field.category() == Category.STRUCT) {
            addStruct(type);
        }
        else if (field.annotation() instanceof ToArray array) {
            addArray(field, index, array);
        }
        else if (field.annotation() instanceof Chunk chunk && isDirectChunk(field)) {
            addChunk(chunk.length());
        }
        else {
            addHandler(field, index);
        }

        read.invokeVirtual(struct, method(field.setterName(), VOID_TYPE, type));
    }

    private void addBasic(StructField field, Type type) {
        newBasic(type, field.byteOrder());

        Label notNull  = write.newLabel();
        Label hasValue = write.newLabel();
        Label zero     = write.newLabel();
        Label end      = write.newLabel();

        write.loadLocal(value);
        write.ifNonNull(notNull);
        write.loadArg(WRITE_BUF_ARG);
        write.push(StructContext.getBasicSize(field.wrapped().getType()));
        write.goTo(zero);

        write.mark(notNull);
        write.loadLocal(value);
        write.invokeVirtual(BASIC, method("value", Type.getType(Comparable.class)));
        write.ifNonNull(hasValue);
        write.loadArg(WRITE_BUF_ARG);
        write.loadLocal(value);
        write.invokeVirtual(BASIC, SIZE);

        write.mark(zero);
        write.invokeVirtual(BYTE_BUF, method("writeZero", BYTE_BUF, INT_TYPE));
        write.pop();
        write.goTo(end);

        write.mark(hasValue);
        write.loadLocal(value);
        write.loadArg(WRITE_BUF_ARG);
        loadByteOrder(write, field.byteOrder());
        write.invokeVirtual(BASIC, method("write", VOID_TYPE, BYTE_BUF, BYTE_ORDER));
        write.mark(end);
    }

    private void addStruct(Type type) {
        read.loadArg(SERIALIZER_ARG);
        read.push(type);
        read.loadArg(READ_BUF_ARG);
        read.invokeVirtual(SERIALIZER, method("readStruct", OBJECT, REFLECT_TYPE, BYTE_BUF));
        read.checkCast(type);

        Label notNull = write.newLabel();
        write.loadLocal(value);
        write.ifNonNull(notNull);
        write.push(type);
        write.invokeStatic(SERIALIZER, method("newStruct", OBJECT, REFLECT_TYPE));
        write.storeLocal(value);
        write.mark(notNull);
        write.loadArg(SERIALIZER_ARG);
        write.push(type);
        write.loadLocal(value);
        write.loadArg(WRITE_BUF_ARG);
        write.invokeVirtual(SERIALIZER, method("writeStruct", VOID_TYPE, REFLECT_TYPE, OBJECT, BYTE_BUF));
    }

    private void addArray(StructField field, int index, ToArray array) {
        Class<?> component = field.wrapped().getGenericType() instanceof Class<?> type ? type.getComponentType() : null;
        if (component == null) {
            addHandler(field, index);
        }
        else if (Basic.class.isAssignableFrom(component)) {
            addBasicArray(field.byteOrder(), component, array);
            read.checkCast(Type.getType(field.wrapped().getType()));
        }
        else if (Struct.Endian.findStruct(component) != null) {
            addStructArray(Type.getType(component), array);
            read.checkCast(Type.getType(field.wrapped().getType()));
        }
        else {
            addHandler(field, index);
        }
    }

    private void addBasicArray(ByteOrder order, Class<?> component, ToArray array) {
        Type type = Type.getType(component);
        if (array.flexible()) readFlexibleBasicArray(type, order);
        else readFixedBasicArray(type, order, array.length());

        write.loadArg(SERIALIZER_ARG);
        write.loadLocal(value);
        write.checkCast(BASIC_ARRAY);
        write.push(StructContext.getBasicSize(component));
        write.push(array.length());
        write.loadArg(WRITE_BUF_ARG);
        write.push(array.flexible());
        loadByteOrder(write, order);
        write.invokeVirtual(SERIALIZER, WRITE_BASIC_ARRAY);
    }

    private void addStructArray(Type component, ToArray array) {
        read.loadArg(SERIALIZER_ARG);
        read.push(component);
        read.loadArg(READ_BUF_ARG);
        read.push(array.length());
        read.push(array.flexible());
        read.invokeVirtual(SERIALIZER, READ_STRUCT_ARRAY);

        write.loadArg(SERIALIZER_ARG);
        write.loadLocal(value);
        write.push(component);
        write.push(array.length());
        write.loadArg(WRITE_BUF_ARG);
        write.push(array.flexible());
        write.invokeVirtual(SERIALIZER, WRITE_STRUCT_ARRAY);
    }

    private void readFixedBasicArray(Type component, ByteOrder order, int length) {
        int array = read.newLocal(BASIC_ARRAY);
        int index = read.newLocal(INT_TYPE);
        read.push(length);
        read.newArray(component);
        read.storeLocal(array);
        read.push(0);
        read.storeLocal(index);

        Label end = read.newLabel();
        Label loop = read.mark();
        read.loadLocal(index);
        read.push(length);
        read.ifICmp(GE, end);
        read.loadLocal(array);
        read.loadLocal(index);
        newBasic(component, order);
        read.arrayStore(component);
        read.iinc(index, 1);
        read.goTo(loop);
        read.mark(end);
        read.loadLocal(array);
    }

    private void readFlexibleBasicArray(Type component, ByteOrder order) {
        int list = read.newLocal(ARRAY_LIST);
        int readerIndex = read.newLocal(INT_TYPE);
        construct(read, ARRAY_LIST);
        read.storeLocal(list);

        Label end = read.newLabel();
        Label loop = read.mark();
        read.loadArg(READ_BUF_ARG);
        read.invokeVirtual(BYTE_BUF, method("isReadable", BOOLEAN_TYPE));
        read.ifZCmp(EQ, end);
        read.loadArg(READ_BUF_ARG);
        read.invokeVirtual(BYTE_BUF, READER_INDEX);
        read.storeLocal(readerIndex);
        read.loadLocal(list);
        newBasic(component, order);
        read.invokeVirtual(ARRAY_LIST, method("add", BOOLEAN_TYPE, OBJECT));
        read.pop();

        read.loadArg(READ_BUF_ARG);
        read.invokeVirtual(BYTE_BUF, READER_INDEX);
        read.loadLocal(readerIndex);
        read.ifICmp(NE, loop);
        read.throwException(Type.getType(SerializeException.class),
                            "flexible array element did not consume any bytes, element type: ["
                            + component.getClassName() + "]");

        read.mark(end);
        read.loadLocal(list);
        read.dup();
        read.invokeVirtual(ARRAY_LIST, SIZE);
        read.newArray(component);
        read.invokeVirtual(ARRAY_LIST, method("toArray", OBJECT_ARRAY, OBJECT_ARRAY));
    }

    private static boolean isDirectChunk(StructField field) {
        return field.wrapped().getType() == byte[].class
               && StructContext.ANNOTATION_HANDLER_MAPPING_CACHE.get(Chunk.class) == Chunk.ChunkHandler.class
               && field.handler().getClass() == Chunk.ChunkHandler.class;
    }

    private void addChunk(int length) {
        read.loadArg(READ_BUF_ARG);
        read.push(length);
        read.invokeStatic(CHUNK_HANDLER, method("readChunk", BYTE_ARRAY, BYTE_BUF, INT_TYPE));

        write.loadLocal(value);
        write.loadArg(WRITE_BUF_ARG);
        write.push(length);
        write.invokeStatic(CHUNK_HANDLER, method("writeChunk", VOID_TYPE, BYTE_ARRAY, BYTE_BUF, INT_TYPE));
    }

    private void addHandler(StructField field, int index) {
        String name = "field" + index;
        writer.visitField(ACC_PRIVATE | ACC_FINAL, name, FIELD.getDescriptor(), null, null).visitEnd();
        constructor.loadThis();
        constructor.loadArg(0);
        constructor.push(index);
        constructor.arrayLoad(FIELD);
        constructor.putField(accessor, name, FIELD);

        loadFieldArgs(read, readBean, readType, name);
        read.loadArg(READ_BUF_ARG);
        read.invokeStatic(FIELD_ACCESSOR, READ_FIELD);
        castOrUnbox(field.wrapped().getType());

        loadFieldArgs(write, writeBean, writeType, name);
        write.loadLocal(value);
        write.loadArg(WRITE_BUF_ARG);
        write.invokeStatic(FIELD_ACCESSOR, WRITE_FIELD);
    }

    private void loadFieldArgs(GeneratorAdapter method, int bean, int actualType, String name) {
        method.loadArgs(0, 2);
        method.loadLocal(bean);
        method.loadLocal(actualType);
        method.loadThis();
        method.getField(accessor, name, FIELD);
    }

    private void castOrUnbox(Class<?> type) {
        // GeneratorAdapter.unbox accepts any Number, but a handler must return the exact wrapper.
        Type target = Type.getType(Primitives.wrap(type));
        read.checkCast(target);
        if (type.isPrimitive()) {
            read.invokeVirtual(target, method(type.getName() + "Value", Type.getType(type)));
        }
    }

    private void newBasic(Type type, ByteOrder order) {
        read.newInstance(type);
        read.dup();
        read.loadArg(READ_BUF_ARG);
        loadByteOrder(read, order);
        read.invokeConstructor(type, NEW_BASIC);
    }

    private static void loadByteOrder(GeneratorAdapter method, ByteOrder order) {
        method.getStatic(BYTE_ORDER, order == ByteOrder.BIG_ENDIAN ? "BIG_ENDIAN" : "LITTLE_ENDIAN", BYTE_ORDER);
    }

    private static void construct(GeneratorAdapter method, Type type) {
        method.newInstance(type);
        method.dup();
        method.invokeConstructor(type, NO_ARGS);
    }

    private static int resolveType(GeneratorAdapter method) {
        int actualType = method.newLocal(REFLECT_TYPE);
        method.loadArgs(1, 2);
        method.invokeStatic(CONTEXT, RESOLVE_TYPE);
        method.storeLocal(actualType);
        return actualType;
    }

    private static Method method(String name, Type result, Type... arguments) {
        return new Method(name, result, arguments);
    }

    private GeneratorAdapter begin(Method signature) {
        GeneratorAdapter method = new GeneratorAdapter(ACC_PUBLIC, signature, null, null, writer);
        method.visitCode();
        return method;
    }

    private static void end(GeneratorAdapter method) {
        method.returnValue();
        method.endMethod();
    }
}
