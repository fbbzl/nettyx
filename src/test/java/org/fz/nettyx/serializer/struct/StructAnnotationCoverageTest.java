package org.fz.nettyx.serializer.struct;

import com.google.common.reflect.TypeToken;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import org.fz.nettyx.beanmodel.valid.BasicArrayBean;
import org.fz.nettyx.beanmodel.valid.FlexibleGenericBasicArrayBean;
import org.fz.nettyx.exception.StructFieldHandlerException;
import org.fz.nettyx.exception.TooLessBytesException;
import org.fz.nettyx.exception.TypeJudgmentException;
import org.fz.nettyx.serializer.struct.StructContext.StructDefinition.StructField;
import org.fz.nettyx.serializer.struct.annotation.Chunk;
import org.fz.nettyx.serializer.struct.annotation.ToArray;
import org.fz.nettyx.serializer.struct.annotation.ToCharSequence;
import org.fz.nettyx.serializer.struct.basic.c.signed.CInt;
import org.junit.BeforeClass;
import org.junit.Test;

import java.lang.reflect.Field;
import java.lang.reflect.GenericArrayType;
import java.lang.reflect.Type;
import java.lang.annotation.Retention;
import java.lang.annotation.Target;
import java.nio.charset.UnsupportedCharsetException;
import java.util.Set;
import java.util.function.Supplier;

import static java.lang.annotation.ElementType.FIELD;
import static java.lang.annotation.RetentionPolicy.RUNTIME;
import static org.fz.nettyx.serializer.struct.StructContext.getStructDefinition;
import static org.junit.Assert.*;

/**
 * Tests validation and binary behavior for array, text, and byte chunk field annotations.
 *
 * @author fengbinbin
 * @version 1.0
 * @since 2026-07-29
 */
public class StructAnnotationCoverageTest {

    @BeforeClass
    public static void scanModels() {
        new StructContext("org.fz.nettyx.beanmodel.valid");
    }

    @Test
    public void singletonHandlerSupplierIsSharedAcrossFields() throws Exception {
        Field first = StringFields.class.getDeclaredField("valid");
        Field second = StringFields.class.getDeclaredField("second");
        Supplier<? extends StructFieldHandler> firstSupplier =
                StructContext.getHandlerSupplier(first.getAnnotation(ToCharSequence.class), first);
        Supplier<? extends StructFieldHandler> secondSupplier =
                StructContext.getHandlerSupplier(second.getAnnotation(ToCharSequence.class), second);

        assertSame(firstSupplier, secondSupplier);
        assertSame(firstSupplier.get(), secondSupplier.get());
    }

    @Test
    public void singletonSupplierIsCreatedDuringScanAndValidatesEachField() throws Exception {
        synchronized (StructContext.class) {
            var previousHandlerType = StructContext.ANNOTATION_HANDLER_MAPPING_CACHE.remove(SingletonField.class);
            var previousSupplier = StructContext.HANDLER_SUPPLIER_CACHE.remove(CountingSingletonHandler.class);
            try {
                CountingSingletonHandler.constructions = 0;
                CountingSingletonHandler.validations = 0;
                StructScannerTestSupport.invoke("scanHandler", Set.class, Set.of(CountingSingletonHandler.class));
                assertEquals(1, CountingSingletonHandler.constructions);

                StructScannerTestSupport.invoke("scanHandler", Set.class, Set.of(CountingSingletonHandler.class));
                assertEquals(1, CountingSingletonHandler.constructions);

                Field first = SingletonFields.class.getDeclaredField("first");
                Field second = SingletonFields.class.getDeclaredField("second");
                Supplier<? extends StructFieldHandler> firstSupplier =
                        StructContext.getHandlerSupplier(first.getAnnotation(SingletonField.class), first);
                Supplier<? extends StructFieldHandler> secondSupplier =
                        StructContext.getHandlerSupplier(second.getAnnotation(SingletonField.class), second);

                assertSame(firstSupplier, secondSupplier);
                assertSame(firstSupplier.get(), secondSupplier.get());
                assertEquals(1, CountingSingletonHandler.constructions);
                assertEquals(2, CountingSingletonHandler.validations);
            }
            finally {
                if (previousHandlerType == null) StructContext.ANNOTATION_HANDLER_MAPPING_CACHE.remove(SingletonField.class);
                else StructContext.ANNOTATION_HANDLER_MAPPING_CACHE.put(SingletonField.class, previousHandlerType);
                if (previousSupplier == null) StructContext.HANDLER_SUPPLIER_CACHE.remove(CountingSingletonHandler.class);
                else StructContext.HANDLER_SUPPLIER_CACHE.put(CountingSingletonHandler.class, previousSupplier);
            }
        }
    }

    @Test
    public void toArrayHandlerReadsWritesAndResolvesArrayTypes() throws Exception {
        StructField field = field(BasicArrayBean.class, "values");
        ToArray annotation = field.annotation();
        ToArray.ToArrayHandler handler = new ToArray.ToArrayHandler();
        StructSerializer serializer = new StructSerializer(BasicArrayBean.class);
        assertTrue(handler.isSingleton());

        ByteBuf input = Unpooled.wrappedBuffer(new byte[]{0, 0, 0, 1, 0, 0, 0, 2});
        ByteBuf output = Unpooled.buffer();
        try {
            CInt[] values = (CInt[]) handler.doRead(serializer, BasicArrayBean.class, null, field,
                                                    CInt[].class, input, annotation);
            assertEquals(2, values.length);
            handler.doWrite(serializer, BasicArrayBean.class, null, field, CInt[].class,
                            values, output, annotation);
            assertArrayEquals(new byte[]{0, 0, 0, 1, 0, 0, 0, 2}, bytes(output));

            assertThrows(TypeJudgmentException.class,
                         () -> handler.doRead(serializer, BasicArrayBean.class, null, field,
                                              Object[].class, Unpooled.EMPTY_BUFFER, annotation));
            assertThrows(TypeJudgmentException.class,
                         () -> handler.doWrite(serializer, BasicArrayBean.class, null, field,
                                               Object[].class, new Object[0], output, annotation));
        }
        finally {
            input.release();
            output.release();
        }

        assertEquals(CInt.class, ToArray.ToArrayHandler.getComponentType(BasicArrayBean.class, CInt[].class));
        assertNull(ToArray.ToArrayHandler.getComponentType(BasicArrayBean.class, String.class));
        Field genericField = FlexibleGenericBasicArrayBean.class.getDeclaredField("values");
        GenericArrayType genericArray = (GenericArrayType) genericField.getGenericType();
        Type root = new TypeToken<FlexibleGenericBasicArrayBean<CInt>>() {}.getType();
        assertEquals(CInt.class, ToArray.ToArrayHandler.getComponentType(root, genericArray));
        Type unknown = unknownType();
        assertSame(unknown, ToArray.ToArrayHandler.getComponentType(root, unknown));
    }

    @Test
    public void toArrayValidationRejectsMissingLengthAndNonTrailingFlexibleField() throws Exception {
        ToArray.ToArrayHandler handler = new ToArray.ToArrayHandler();
        Field missingLength = InvalidArrayFields.class.getDeclaredField("missingLength");
        Field nonTrailing = InvalidArrayFields.class.getDeclaredField("nonTrailing");
        Field trailing = InvalidArrayFields.class.getDeclaredField("trailing");
        Field fixed = ValidArrayFields.class.getDeclaredField("fixed");

        ToArray missingLengthAnnotation = missingLength.getAnnotation(ToArray.class);
        ToArray nonTrailingAnnotation = nonTrailing.getAnnotation(ToArray.class);
        assertThrows(StructFieldHandlerException.class,
                     () -> handler.doValid(missingLengthAnnotation, missingLength));
        assertThrows(StructFieldHandlerException.class,
                     () -> handler.doValid(nonTrailingAnnotation, nonTrailing));
        handler.doValid(trailing.getAnnotation(ToArray.class), trailing);
        handler.doValid(fixed.getAnnotation(ToArray.class), fixed);
    }

    @Test
    public void stringHandlerCoversCharsetsLengthsPaddingAndValidation() throws Exception {
        ToCharSequence.ToStringHandler handler = new ToCharSequence.ToStringHandler();
        Field valid = StringFields.class.getDeclaredField("valid");
        ToCharSequence annotation = valid.getAnnotation(ToCharSequence.class);
        assertTrue(handler.isSingleton());

        ByteBuf shortInput = Unpooled.wrappedBuffer(new byte[]{1});
        ByteBuf validInput = Unpooled.wrappedBuffer(new byte[]{'A', 0, 0, 0});
        ByteBuf output = Unpooled.buffer();
        try {
            assertThrows(TooLessBytesException.class,
                         () -> handler.doRead(null, null, null, null, String.class, shortInput, annotation));
            assertEquals("A", handler.doRead(null, null, null, null, String.class, validInput, annotation));
            handler.doWrite(null, null, null, null, String.class, "A", output, annotation);
            handler.doWrite(null, null, null, null, String.class, "ABCDE", output, annotation);
            handler.doWrite(null, null, null, null, String.class, null, output, annotation);
            assertArrayEquals(new byte[]{'A', 0, 0, 0, 'A', 'B', 'C', 'D', 0, 0, 0, 0}, bytes(output));
        }
        finally {
            shortInput.release();
            validInput.release();
            output.release();
        }

        Field badCharset = StringFields.class.getDeclaredField("badCharset");
        ToCharSequence badCharsetAnnotation = badCharset.getAnnotation(ToCharSequence.class);
        assertThrows(UnsupportedCharsetException.class,
                     () -> handler.doRead(null, null, null, null, String.class,
                                          Unpooled.EMPTY_BUFFER, badCharsetAnnotation));
        assertThrows(UnsupportedCharsetException.class,
                     () -> handler.doValid(badCharsetAnnotation, badCharset));

        Field wrongType = StringFields.class.getDeclaredField("wrongType");
        ToCharSequence wrongTypeAnnotation = wrongType.getAnnotation(ToCharSequence.class);
        assertThrows(TypeJudgmentException.class,
                     () -> handler.doValid(wrongTypeAnnotation, wrongType));
        Field negative = StringFields.class.getDeclaredField("negative");
        ToCharSequence negativeAnnotation = negative.getAnnotation(ToCharSequence.class);
        assertThrows(IllegalArgumentException.class,
                     () -> handler.doValid(negativeAnnotation, negative));
        handler.doValid(annotation, valid);
    }

    @Test
    public void chunkHandlerCoversReadWritePaddingOverflowAndValidation() throws Exception {
        Chunk.ChunkHandler handler = new Chunk.ChunkHandler();
        Field valid = ChunkFields.class.getDeclaredField("valid");
        Chunk annotation = valid.getAnnotation(Chunk.class);
        assertTrue(handler.isSingleton());

        ByteBuf shortInput = Unpooled.wrappedBuffer(new byte[]{1});
        ByteBuf validInput = Unpooled.wrappedBuffer(new byte[]{1, 2, 3, 4});
        ByteBuf output = Unpooled.buffer();
        try {
            assertThrows(TooLessBytesException.class,
                         () -> handler.doRead(null, null, null, null, byte[].class, shortInput, annotation));
            assertArrayEquals(new byte[]{1, 2, 3, 4},
                              (byte[]) handler.doRead(null, null, null, null, byte[].class, validInput, annotation));
            handler.doWrite(null, null, null, null, byte[].class, new byte[]{1, 2}, output, annotation);
            handler.doWrite(null, null, null, null, byte[].class, new byte[]{3, 4, 5, 6}, output, annotation);
            handler.doWrite(null, null, null, null, byte[].class, null, output, annotation);
            assertArrayEquals(new byte[]{1, 2, 0, 0, 3, 4, 5, 6, 0, 0, 0, 0}, bytes(output));
            assertThrows(IllegalArgumentException.class,
                         () -> handler.doWrite(null, null, null, null, byte[].class,
                                               new byte[5], output, annotation));
        }
        finally {
            shortInput.release();
            validInput.release();
            output.release();
        }

        Field wrongType = ChunkFields.class.getDeclaredField("wrongType");
        Chunk wrongTypeAnnotation = wrongType.getAnnotation(Chunk.class);
        assertThrows(TypeJudgmentException.class,
                     () -> handler.doValid(wrongTypeAnnotation, wrongType));
        Field negative = ChunkFields.class.getDeclaredField("negative");
        Chunk negativeAnnotation = negative.getAnnotation(Chunk.class);
        assertThrows(IllegalArgumentException.class,
                     () -> handler.doValid(negativeAnnotation, negative));
        handler.doValid(annotation, valid);
    }

    private static StructField field(Class<?> type, String name) {
        for (StructField field : getStructDefinition(type).fields()) {
            if (field.wrapped().getName().equals(name)) return field;
        }
        throw new AssertionError("field not found: " + name);
    }

    private static byte[] bytes(ByteBuf buffer) {
        byte[] bytes = new byte[buffer.readableBytes()];
        buffer.getBytes(buffer.readerIndex(), bytes);
        return bytes;
    }

    private static Type unknownType() {
        return new Type() {};
    }

    /**
     * Provides arrays with missing lengths and misplaced flexible fields for validation.
     *
     * @author fengbinbin
     * @version 1.0
     * @since 2026-07-29
     */
    private static class InvalidArrayFields {
        @ToArray
        Object[] missingLength;
        @ToArray(flexible = true)
        Object[] nonTrailing;
        int tail;
        @ToArray(flexible = true)
        Object[] trailing;
    }

    /**
     * Provides an array field declared with a fixed length of zero.
     *
     * @author fengbinbin
     * @version 1.0
     * @since 2026-07-29
     */
    private static class ValidArrayFields {
        @ToArray(length = 0)
        Object[] fixed;
    }

    /**
     * Provides text fields with a valid charset and buffer length alongside invalid annotation targets and settings.
     *
     * @author fengbinbin
     * @version 1.0
     * @since 2026-07-29
     */
    private static class StringFields {
        @ToCharSequence(bufferLength = 4, charset = "US-ASCII")
        String valid;
        @ToCharSequence(bufferLength = 8)
        String second;
        @ToCharSequence(bufferLength = 1, charset = "definitely-not-a-charset")
        String badCharset;
        @ToCharSequence(bufferLength = 1)
        int wrongType;
        @ToCharSequence(bufferLength = -1)
        String negative;
    }

    @Retention(RUNTIME)
    @Target(FIELD)
    public @interface SingletonField {
    }

    public static class CountingSingletonHandler implements AnnotatedStructFieldHandler<SingletonField> {
        static int constructions;
        static int validations;

        public CountingSingletonHandler() {
            constructions++;
        }

        @Override
        public boolean isSingleton() {
            return true;
        }

        @Override
        public void doValid(SingletonField annotation, Field field) {
            validations++;
        }

        @Override
        public Object doRead(StructSerializer serializer, Type root, Object earlyStruct, StructField field,
                             Type fieldType, ByteBuf reading, SingletonField annotation) {
            return null;
        }

        @Override
        public void doWrite(StructSerializer serializer, Type root, Object struct, StructField field,
                            Type fieldType, Object fieldVal, ByteBuf writing, SingletonField annotation) {
        }
    }

    private static class SingletonFields {
        @SingletonField int first;
        @SingletonField int second;
    }

    /**
     * Provides byte chunk fields for checking valid lengths, invalid lengths, and incompatible field types.
     *
     * @author fengbinbin
     * @version 1.0
     * @since 2026-07-29
     */
    private static class ChunkFields {
        @Chunk(length = 4)
        byte[] valid;
        @Chunk(length = 1)
        String wrongType;
        @Chunk(length = -1)
        byte[] negative;
    }
}
