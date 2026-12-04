package org.fz.nettyx.serializer.struct;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.ByteBufUtil;
import io.netty.buffer.Unpooled;
import lombok.Getter;
import lombok.Setter;
import org.fz.nettyx.beanmodel.coverage.BytecodeCoverageStruct;
import org.fz.nettyx.exception.SerializeException;
import org.fz.nettyx.serializer.struct.StructContext.StructDefinition;
import org.fz.nettyx.serializer.struct.StructContext.StructDefinition.StructField;
import org.fz.nettyx.serializer.struct.annotation.Chunk;
import org.junit.BeforeClass;
import org.junit.Test;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

import java.lang.annotation.Annotation;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Type;
import java.nio.ByteOrder;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.fz.nettyx.serializer.struct.StructContext.getStructDefinition;
import static org.junit.Assert.*;

/**
 * Exercises generated struct accessors and the failures produced by invalid definitions.
 *
 * @author fengbinbin
 * @version 1.0
 * @since 2026-07-29
 */
public class GeneratorCoverageTest {

    @BeforeClass
    public static void scanCoverageModel() {
        new StructContext("org.fz.nettyx.beanmodel.coverage");
    }

    @Test
    public void generatorUsesAllIntegerConstantFormsAndUnsupportedArrayFallback() {
        StructDefinition definition = getStructDefinition(BytecodeCoverageStruct.class);
        assertNotNull(definition);
        assertNotNull(StructAccessorFactory.get(definition));

        StructField unsupported = field(definition, "unsupported");
        StructSerializer serializer = new StructSerializer(BytecodeCoverageStruct.class);
        BytecodeCoverageStruct bean = new BytecodeCoverageStruct();
        ByteBuf output = Unpooled.buffer();
        try {
            assertThrows(RuntimeException.class,
                         () -> StructAccessor.FieldAccessor.readField(serializer, BytecodeCoverageStruct.class, bean,
                                                                      BytecodeCoverageStruct.class, unsupported,
                                                                      Unpooled.EMPTY_BUFFER));
            assertThrows(RuntimeException.class,
                         () -> StructAccessor.FieldAccessor.writeField(serializer, BytecodeCoverageStruct.class, bean,
                                                                       BytecodeCoverageStruct.class, unsupported,
                                                                       new String[]{"x"}, output));
        }
        finally {
            output.release();
        }
    }

    @Test
    public void generatedAccessorUsesCustomChunkHandlers() throws Exception {
        Class<CustomChunkFields> type = CustomChunkFields.class;
        StructField code = customChunkField("code", "getCode", "setCode");
        StructField payload = customChunkField("payload", "getPayload", "setPayload");
        StructDefinition definition = new StructDefinition(type, new StructField[]{code, payload});
        StructAccessorFactory.generate(List.of(definition));
        StructAccessor accessor = StructAccessorFactory.get(definition);
        StructSerializer serializer = new StructSerializer(type);

        byte[] wire = {0x12, 0x34};
        ByteBuf buffer = Unpooled.wrappedBuffer(wire.clone());
        try {
            CustomChunkFields decoded = (CustomChunkFields) accessor.read(serializer, type, type, buffer);
            assertEquals(0x12, decoded.getCode());
            assertArrayEquals(new byte[]{0x34}, decoded.getPayload());
            assertEquals(wire.length, buffer.readerIndex());

            buffer.clear();
            accessor.write(serializer, type, type, decoded, buffer);
            assertArrayEquals(wire, ByteBufUtil.getBytes(buffer));
        }
        finally {
            buffer.release();
        }
    }

    @Test
    public void generatedAccessorKeepsBoundChunkHandlerWithoutRegistryEntry() throws Exception {
        Class<BoundChunkField> type = BoundChunkField.class;
        Field payload = type.getDeclaredField("payload");
        StructDefinition definition;
        synchronized (StructContext.class) {
            var handlers = StructContext.ANNOTATION_HANDLER_MAPPING_CACHE;
            var original = handlers.get(Chunk.class);
            assertSame(Chunk.ChunkHandler.class, original);

            StructField field = new StructField(ByteOrder.BIG_ENDIAN, payload);
            definition = new StructDefinition(type, new StructField[]{field});
            handlers.remove(Chunk.class);
            try {
                StructAccessorFactory.generate(List.of(definition));
            }
            finally {
                handlers.put(Chunk.class, original);
            }
        }

        StructAccessor accessor = StructAccessorFactory.get(definition);
        StructSerializer serializer = new StructSerializer(type);
        assertSame(StructField.class, accessor.getClass().getDeclaredFields()[0].getType());

        BoundChunkField value = new BoundChunkField();
        value.setPayload(new byte[]{0x56});
        ByteBuf buffer = Unpooled.buffer(2);
        try {
            accessor.write(serializer, type, type, value, buffer);
            assertArrayEquals(new byte[]{0x56, 0}, ByteBufUtil.getBytes(buffer));

            BoundChunkField decoded = (BoundChunkField) accessor.read(serializer, type, type, buffer);
            assertArrayEquals(new byte[]{0x56, 0}, decoded.getPayload());
            assertEquals(0, buffer.readableBytes());
        }
        finally {
            buffer.release();
        }
    }

    private static StructField customChunkField(String name, String getter, String setter) throws NoSuchFieldException {
        Field field = CustomChunkFields.class.getDeclaredField(name);
        return new StructField(ByteOrder.BIG_ENDIAN, field, StructField.typeSupplier(field), getter, setter,
                               field.getAnnotation(Chunk.class), SingleByteChunkHandler<Chunk>::new,
                               StructDefinition.Category.HANDLER);
    }

    @Test
    public void asmAccessorFactoryIsRemoved() {
        assertThrows(ClassNotFoundException.class,
                     () -> Class.forName("org.fz.nettyx.serializer.struct.accessor.AsmStructAccessorFactory"));
    }

    @Test
    public void asmFactoryOwnsAccessorLifecycle() {
        assertTrue(Arrays.stream(StructAccessorFactory.class.getDeclaredMethods())
                         .anyMatch(method -> method.getName().equals("get")));
        assertTrue(Arrays.stream(StructAccessorFactory.class.getDeclaredMethods())
                         .anyMatch(method -> method.getName().equals("generate")));
    }

    @Test
    public void asmFactoryRejectsMissingAndUnbindableDefinitions() {
        StructDefinition missing = new StructDefinition(Unregistered.class, new StructField[0]);
        assertThrows(IllegalStateException.class, () -> StructAccessorFactory.get(missing));
        StructDefinition unbindable = new StructDefinition(String.class, new StructField[0]);
        List<StructDefinition> batch = List.of(missing, unbindable);
        assertThrows(SerializeException.class, () -> StructAccessorFactory.generate(batch));
        assertThrows(IllegalStateException.class, () -> StructAccessorFactory.get(missing));

        StructAccessorFactory.generate(null);
        StructAccessorFactory.generate(Collections.emptyList());
        StructAccessorFactory.generate(List.of(getStructDefinition(BytecodeCoverageStruct.class)));
    }

    @Test
    public void primitiveMappingRejectsVoid() throws Exception {
        Class<?> primitive = Class.forName(StructAccessorFactory.class.getName() + "$Primitive");
        Method of = primitive.getDeclaredMethod("of", Class.class);
        of.setAccessible(true);
        InvocationTargetException error = assertThrows(InvocationTargetException.class,
                                                       () -> of.invoke(null, void.class));
        assertTrue(error.getCause() instanceof IllegalArgumentException);
    }

    @Test
    public void integerEmitterSupportsValuesBelowMinusOne() throws Exception {
        Method pushInt = StructAccessorFactory.class.getDeclaredMethod("pushInt", MethodVisitor.class, int.class);
        pushInt.setAccessible(true);
        int[] instruction = new int[2];
        MethodVisitor visitor = new MethodVisitor(Opcodes.ASM9) {
            @Override
            public void visitIntInsn(int opcode, int operand) {
                instruction[0] = opcode;
                instruction[1] = operand;
            }
        };

        pushInt.invoke(null, visitor, -2);
        assertEquals(Opcodes.BIPUSH, instruction[0]);
        assertEquals(-2, instruction[1]);
    }

    @Getter
    @Setter
    public static class CustomChunkFields {
        @Chunk(length = 2)
        private byte code;

        @Chunk(length = 2)
        private byte[] payload;
    }

    @Getter
    @Setter
    public static class BoundChunkField {
        @Chunk(length = 2)
        private byte[] payload;
    }

    // Keeping the annotation type generic prevents the scanner from registering this test handler.
    private static final class SingleByteChunkHandler<A extends Annotation> implements StructFieldHandler<A> {
        @Override
        public Object doRead(StructSerializer serializer, Type root, Object struct, StructField field,
                             Type fieldType, ByteBuf reading, A annotation) {
            byte value = reading.readByte();
            if (fieldType == byte.class) return value;
            return new byte[]{value};
        }

        @Override
        public void doWrite(StructSerializer serializer, Type root, Object struct, StructField field,
                            Type fieldType, Object value, ByteBuf writing, A annotation) {
            if (value instanceof Byte code) writing.writeByte(code);
            else                            writing.writeBytes((byte[]) value);
        }
    }

    private static StructField field(StructDefinition definition, String name) {
        for (StructField field : definition.fields()) {
            if (field.wrapped().getName().equals(name)) return field;
        }
        throw new AssertionError("field not found: " + name);
    }

    /**
     * Provides an unregistered class for the missing definition check in accessor generation.
     *
     * @author fengbinbin
     * @version 1.0
     * @since 2026-07-29
     */
    private static class Unregistered {
    }
}
