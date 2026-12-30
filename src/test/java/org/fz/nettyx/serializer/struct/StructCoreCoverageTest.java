package org.fz.nettyx.serializer.struct;

import com.google.common.reflect.TypeToken;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import org.fz.nettyx.beanmodel.support.BigEndianLeaf;
import org.fz.nettyx.beanmodel.valid.AccessorBean;
import org.fz.nettyx.codec.model.GenericBox;
import org.fz.nettyx.codec.model.GenericPair;
import org.fz.nettyx.coveragebasic.MissingConstructorBasic;
import org.fz.nettyx.coveragemodel.AbstractCoverageStruct;
import org.fz.nettyx.coveragemodel.InvalidNestedStructs;
import org.fz.nettyx.exception.SerializeException;
import org.fz.nettyx.exception.TooLessBytesException;
import org.fz.nettyx.exception.TypeJudgmentException;
import org.fz.nettyx.serializer.struct.StructContext.StructDefinition;
import org.fz.nettyx.serializer.struct.StructContext.StructDefinition.StructField;
import org.fz.nettyx.serializer.struct.annotation.Ignore;
import org.fz.nettyx.serializer.struct.annotation.Struct;
import org.fz.nettyx.serializer.struct.annotation.ToArray;
import org.fz.nettyx.serializer.struct.annotation.ToCharSequence;
import org.fz.nettyx.serializer.struct.basic.Basic;
import org.fz.nettyx.serializer.struct.basic.c.signed.CInt;
import org.junit.BeforeClass;
import org.junit.Test;

import java.lang.annotation.Annotation;
import java.lang.reflect.Field;
import java.lang.reflect.GenericArrayType;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Proxy;
import java.lang.reflect.Type;
import java.lang.reflect.TypeVariable;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.List;
import java.util.Set;
import java.util.function.BiFunction;
import java.util.function.UnaryOperator;

import static org.fz.nettyx.serializer.struct.StructAccessor.FieldAccessor.readField;
import static org.fz.nettyx.serializer.struct.StructAccessor.FieldAccessor.writeField;
import static org.fz.nettyx.serializer.struct.StructContext.getStructDefinition;
import static org.junit.Assert.*;

/**
 * Tests struct scanner internals, field classification, handler resolution, and generated accessor validation.
 *
 * @author fengbinbin
 * @version 1.0
 * @since 2026-07-29
 */
public class StructCoreCoverageTest {

    @BeforeClass
    public static void scanModels() {
        new StructContext("org.fz.nettyx.beanmodel.support",
                           "org.fz.nettyx.beanmodel.valid",
                           "org.fz.nettyx.codec.model");
    }

    @Test
    public void publicEntryPointsSupportClassAndParameterizedRoots() {
        Type type = new TypeToken<GenericBox<CInt>>() {}.getType();
        StructSerializer parameterized = new StructSerializer(type);
        assertEquals(type, parameterized.getType());
        assertEquals(AccessorBean.class, new StructSerializer(AccessorBean.class).getType());

        ByteBuf classOutput = Unpooled.buffer();
        ByteBuf genericOutput = Unpooled.buffer();
        byte[] nativeSeven = ByteBuffer.allocate(Integer.BYTES).order(ByteOrder.nativeOrder()).putInt(7).array();
        ByteBuf genericInput = Unpooled.wrappedBuffer(nativeSeven);
        try {
            AccessorBean bean = new AccessorBean();
            bean.setValue(new CInt(42));
            StructSerializer.toByteBuf(bean, classOutput);
            assertArrayEquals(new byte[]{0, 0, 0, 42}, bytes(classOutput));

            GenericBox<CInt> box = new GenericBox<>();
            box.setValue(new CInt(7));
            StructSerializer.toByteBuf(type, box, genericOutput);
            assertArrayEquals(nativeSeven, bytes(genericOutput));
            assertEquals(Integer.valueOf(7), StructSerializer.<GenericBox<CInt>>toStruct(type, genericInput).getValue().value());

            assertThrows(SerializeException.class,
                         () -> StructSerializer.toByteBuf(AccessorBean.class, null, classOutput));
            Type unsupportedType = unknownType();
            assertThrows(TypeJudgmentException.class,
                         () -> StructSerializer.toByteBuf(unsupportedType, bean, classOutput));
        }
        finally {
            classOutput.release();
            genericOutput.release();
            genericInput.release();
        }
    }

    @Test
    public void serializerDispatchesBasicStructAndArrayBranches() {
        StructSerializer serializer = new StructSerializer(AccessorBean.class);
        ByteBuf input = Unpooled.wrappedBuffer(new byte[]{0, 0, 0, 1, 0, 0, 0, 2});
        ByteBuf structInput = Unpooled.wrappedBuffer(new byte[]{0, 0, 0, 3});
        ByteBuf output = Unpooled.buffer();
        try {
            CInt[] basics = serializer.readArray(CInt.class, ByteOrder.BIG_ENDIAN, input, 2, false);
            assertEquals(Integer.valueOf(1), basics[0].value());
            assertEquals(Integer.valueOf(2), basics[1].value());

            BigEndianLeaf[] structs = serializer.readArray(BigEndianLeaf.class, ByteOrder.LITTLE_ENDIAN,
                                                           structInput, 1, false);
            assertEquals(Integer.valueOf(3), structs[0].getValue().value());
            assertThrows(TypeJudgmentException.class,
                         () -> serializer.readArray(String.class, ByteOrder.BIG_ENDIAN, Unpooled.EMPTY_BUFFER, 0, false));

            serializer.writeArray(new CInt[]{new CInt(4)}, CInt.class, 1, output, false, ByteOrder.BIG_ENDIAN);
            BigEndianLeaf leaf = leaf(5);
            serializer.writeArray(new BigEndianLeaf[]{leaf}, BigEndianLeaf.class, 1, output, false, ByteOrder.BIG_ENDIAN);
            assertThrows(TypeJudgmentException.class,
                         () -> serializer.writeArray(new String[0], String.class, 0, output, false, ByteOrder.BIG_ENDIAN));
            assertArrayEquals(new byte[]{0, 0, 0, 4, 0, 0, 0, 5}, bytes(output));
        }
        finally {
            input.release();
            structInput.release();
            output.release();
        }
    }

    @Test
    public void arrayWritersPadNullAndShortValuesAndHonorFlexibleLength() {
        StructSerializer serializer = new StructSerializer(AccessorBean.class);
        ByteBuf output = Unpooled.buffer();
        try {
            serializer.writeBasic(new CInt((Integer) null), ByteOrder.BIG_ENDIAN, output);
            serializer.writeBasicArray(null, 4, 2, output, false, ByteOrder.BIG_ENDIAN);
            serializer.writeBasicArray(null, 4, 99, output, true, ByteOrder.BIG_ENDIAN);
            serializer.writeBasicArray(new CInt[]{null, new CInt((Integer) null), new CInt(3)},
                                       4, 4, output, false, ByteOrder.BIG_ENDIAN);
            serializer.writeBasicArray(new CInt[]{new CInt(4)}, 4, 99, output, true, ByteOrder.BIG_ENDIAN);

            serializer.writeStructArray(null, BigEndianLeaf.class, 1, output, false);
            serializer.writeStructArray(null, BigEndianLeaf.class, 99, output, true);
            serializer.writeStructArray(new BigEndianLeaf[]{null, leaf(6)}, BigEndianLeaf.class, 3, output, false);
            serializer.writeStructArray(new BigEndianLeaf[]{leaf(7)}, BigEndianLeaf.class, 99, output, true);

            assertEquals(52, output.readableBytes());
            byte[] actual = bytes(output);
            assertEquals(3, actual[23]);
            assertEquals(6, actual[43]);
            assertEquals(7, actual[51]);
        }
        finally {
            output.release();
        }
    }

    @Test
    public void emptyStructArraysDoNotRequireALookup()
    {
        StructSerializer serializer = new StructSerializer(AccessorBean.class);
        assertArrayEquals(new String[0], serializer.readStructArray(String.class, Unpooled.EMPTY_BUFFER, 0, false));
        assertArrayEquals(new String[0], serializer.readStructArray(String.class, Unpooled.EMPTY_BUFFER, 0, true));
        serializer.writeStructArray(new String[0], String.class, 1, Unpooled.EMPTY_BUFFER, true);
    }

    @Test
    public void fixedLengthStructArrayPadsAnEmptyInput()
    {
        StructSerializer serializer = new StructSerializer(AccessorBean.class);
        ByteBuf output = Unpooled.buffer();
        try {
            serializer.writeStructArray(new BigEndianLeaf[0], BigEndianLeaf.class, 2, output, false);
            assertArrayEquals(new byte[2 * Integer.BYTES], bytes(output));
        }
        finally {
            output.release();
        }
    }

    @Test
    public void structConstructionFailurePreservesCause() throws Exception
    {
        IllegalStateException failure = new IllegalStateException("constructor failure");
        StructAccessor accessor = (StructAccessor) Proxy.newProxyInstance(
                StructAccessor.class.getClassLoader(), new Class<?>[]{StructAccessor.class},
                (proxy, method, args) -> { throw failure; });
        Method constructor = StructSerializer.class.getDeclaredMethod("newStruct", Type.class, StructAccessor.class);
        constructor.setAccessible(true);

        InvocationTargetException invocation = assertThrows(InvocationTargetException.class,
                () -> constructor.invoke(null, BigEndianLeaf.class, accessor));
        assertTrue(invocation.getCause() instanceof SerializeException);
        SerializeException error = (SerializeException) invocation.getCause();
        assertTrue(error.getMessage().contains(BigEndianLeaf.class.getName()));
        assertSame(failure, error.getCause());
    }

    @Test
    public void typeJudgmentResolvesClassesParameterizedTypesAndVariables() throws Exception {
        Type basicRoot = new TypeToken<GenericBox<CInt>>() {}.getType();
        Type structRoot = new TypeToken<GenericBox<BigEndianLeaf>>() {}.getType();
        TypeVariable<?> variable = GenericBox.class.getTypeParameters()[0];

        StructSerializer basicSerializer = new StructSerializer(basicRoot);
        assertTrue(basicSerializer.isBasic(CInt.class));
        assertFalse(basicSerializer.isBasic(Basic.class));
        assertFalse(basicSerializer.isBasic(String.class));
        assertTrue(basicSerializer.isBasic(variable));
        assertFalse(basicSerializer.isStruct(variable));
        assertFalse(basicSerializer.isBasic(unknownType()));

        StructSerializer structSerializer = new StructSerializer(structRoot);
        assertTrue(structSerializer.isStruct(BigEndianLeaf.class));
        assertTrue(structSerializer.isStruct(structRoot));
        assertTrue(structSerializer.isStruct(variable));
        assertFalse(structSerializer.isBasic(variable));
        assertFalse(structSerializer.isStruct(String.class));
        assertFalse(structSerializer.isStruct(unknownType()));

        GenericArrayType genericArray = (GenericArrayType) GenericArrayHolder.class.getDeclaredField("values").getGenericType();
        assertThrows(TypeJudgmentException.class, () -> getStructDefinition(genericArray));
        Type wildcard = ((ParameterizedType) WildcardHolder.class.getDeclaredField("values").getGenericType())
                .getActualTypeArguments()[0];
        assertEquals(getStructDefinition(BigEndianLeaf.class), getStructDefinition(wildcard));
        Type unsupportedType = unknownType();
        assertThrows(TypeJudgmentException.class, () -> getStructDefinition(unsupportedType));
    }

    @Test
    public void serializerCoversLookupConstructionFieldAndArraySemantics() throws Exception {
        ParameterizedType parameterizedCint = parameterized(CInt.class);
        assertEquals(4, StructContext.getBasicSize(CInt.class));
        assertEquals(4, StructContext.getBasicSize(parameterizedCint));
        assertThrows(SerializeException.class, () -> StructContext.getBasicSize(String.class));
        assertEquals(ByteOrder.nativeOrder(), Struct.Endian.getByteOrder(Unannotated.class));
        assertEquals(ByteOrder.BIG_ENDIAN, Struct.Endian.getByteOrder(BigEndianLeaf.class));

        assertEquals(CInt[].class, ToArray.ToArrayHandler.newArray(CInt.class, 2).getClass());
        assertEquals(GenericBox[].class, ToArray.ToArrayHandler.newArray(parameterized(GenericBox.class), 1).getClass());
        assertEquals(Object[].class, ToArray.ToArrayHandler.newArray(unknownType(), 0).getClass());
        assertThrows(SerializeException.class, () -> StructSerializer.newStruct(String.class));

        assertTrue(StructField.legalStructField(FieldKinds.class.getDeclaredField("normal")));
        assertFalse(StructField.legalStructField(FieldKinds.class.getDeclaredField("staticValue")));
        assertFalse(StructField.legalStructField(FieldKinds.class.getDeclaredField("ignored")));
        assertFalse(StructField.legalStructField(FieldKinds.class.getDeclaredField("transientValue")));
        assertFalse(StructField.isIgnore(FieldKinds.class.getDeclaredField("normal")));
        assertTrue(StructField.isIgnore(FieldKinds.class.getDeclaredField("ignored")));
        assertNull(StructContext.getHandlerAnnotation(FieldKinds.class.getDeclaredField("ignored")));
        assertTrue(StructField.isIgnore(FieldKinds.class.getDeclaredField("transientValue")));

        BiFunction<ByteBuf, ByteOrder, ?> original = StructContext.BASIC_CONSTRUCTOR_CACHE.get(CInt.class);
        try {
            StructContext.BASIC_CONSTRUCTOR_CACHE.put(CInt.class,
                                                      (buf, order) -> { throw new RuntimeException(new TooLessBytesException(4, buf.readableBytes())); });
            assertThrows(TooLessBytesException.class,
                         () -> StructSerializer.newBasic(CInt.class, ByteOrder.BIG_ENDIAN, Unpooled.EMPTY_BUFFER));

            StructContext.BASIC_CONSTRUCTOR_CACHE.put(CInt.class,
                                                      (buf, order) -> { throw new IllegalStateException("constructor failure"); });
            assertThrows(SerializeException.class,
                         () -> StructSerializer.newBasic(CInt.class, ByteOrder.BIG_ENDIAN, Unpooled.EMPTY_BUFFER));
        }
        finally {
            StructContext.BASIC_CONSTRUCTOR_CACHE.put(CInt.class, original);
        }
    }

    @Test
    public void unannotatedGenericFieldReadsAndWritesByResolvedType() {
        StructField field = field(GenericBox.class, "value");
        assertNull(field.handler());
        Type basic = new TypeToken<GenericBox<CInt>>() {}.getType();
        Type struct = new TypeToken<GenericBox<BigEndianLeaf>>() {}.getType();
        Type invalid = new TypeToken<GenericBox<String>>() {}.getType();
        StructSerializer basicSerializer = new StructSerializer(basic);
        StructSerializer structSerializer = new StructSerializer(struct);
        StructSerializer invalidSerializer = new StructSerializer(invalid);

        byte[] nativeEight = ByteBuffer.allocate(Integer.BYTES).order(ByteOrder.nativeOrder()).putInt(8).array();
        ByteBuf basicInput = Unpooled.wrappedBuffer(nativeEight);
        ByteBuf structInput = Unpooled.wrappedBuffer(new byte[]{0, 0, 0, 9});
        ByteBuf output = Unpooled.buffer();
        try {
            CInt number = (CInt) readField(basicSerializer, basic, null, basic, field, basicInput);
            BigEndianLeaf leaf = (BigEndianLeaf) readField(structSerializer, struct, null, struct, field, structInput);
            assertEquals(Integer.valueOf(8), number.value());
            assertEquals(Integer.valueOf(9), leaf.getValue().value());
            assertThrows(TypeJudgmentException.class,
                         () -> readField(invalidSerializer, invalid, null, invalid, field, Unpooled.EMPTY_BUFFER));

            writeField(basicSerializer, basic, null, basic, field, new CInt(10), output);
            writeField(basicSerializer, basic, null, basic, field, null, output);
            writeField(structSerializer, struct, null, struct, field, leaf(11), output);
            writeField(structSerializer, struct, null, struct, field, null, output);
            assertThrows(TypeJudgmentException.class,
                         () -> writeField(invalidSerializer, invalid, null, invalid, field, "bad", output));
            byte[] expected = ByteBuffer.allocate(4 * Integer.BYTES)
                    .order(ByteOrder.nativeOrder()).putInt(10).putInt(0)
                    .order(ByteOrder.BIG_ENDIAN).putInt(11).putInt(0).array();
            assertArrayEquals(expected, bytes(output));
        }
        finally {
            basicInput.release();
            structInput.release();
            output.release();
        }
    }

    @Test
    public void handlerAnnotationResolutionIgnoresUnrelatedInterfacesAndSupportsInheritance() {
        assertEquals(TestHandlerAnnotation.class,
                     StructScannerTestSupport.invoke("getTargetAnnotationType", Class.class, MultiInterfaceHandler.class));
        assertEquals(TestHandlerAnnotation.class,
                     StructScannerTestSupport.invoke("getTargetAnnotationType", Class.class, InheritedHandler.class));
        assertNull(StructScannerTestSupport.invoke("getTargetAnnotationType", Class.class, GenericHandler.class));
        assertNull(StructScannerTestSupport.invoke("getTargetAnnotationType", Class.class, AnnotatedStructFieldHandler.class));
    }

    @Test
    public void contextValidationCoversInvalidStructAndBasicDefinitions() {
        new StructContext("java.lang");
        assertTrue(StructScannerTestSupport.invoke("isScannableClass", Class.class, AccessorBean.class));
        assertFalse(StructScannerTestSupport.invoke("isScannableClass", Class.class, String.class));
        assertFalse(StructScannerTestSupport.invoke("isScannableClass", Class.class, Integer.class));
        assertFalse(StructScannerTestSupport.invoke("isScannableClass", Class.class, AnnotatedStructFieldHandler.class));
        assertFalse(StructScannerTestSupport.invoke("isScannableClass", Class.class, AbstractCoverageStruct.class));
        assertFalse(StructScannerTestSupport.invoke("isScannableClass", Class.class, null));
        StructScannerTestSupport.invoke("scanBasic", Set.class, Set.of(String.class, Basic.class));
        Set<Class<?>> missingConstructor = Set.of(MissingConstructorBasic.class);
        assertThrows(SerializeException.class,
                     () -> StructScannerTestSupport.invoke("scanBasic", Set.class, missingConstructor));
        Set<Class<?>> abstractStruct = Set.of(AbstractCoverageStruct.class);
        assertThrows(SerializeException.class,
                     () -> StructScannerTestSupport.invoke("scanStruct", Set.class, abstractStruct));
        Set<Class<?>> privateStruct = Set.of(InvalidNestedStructs.privateStructType());
        assertThrows(SerializeException.class,
                     () -> StructScannerTestSupport.invoke("scanStruct", Set.class, privateStruct));
    }

    @Test
    public void structFieldMetadataRejectsInvalidPropertiesAndUnresolvedTypes() throws Exception {
        StructField basicField = field(AccessorBean.class, "value");
        assertEquals(basicField.wrapped().toString(), basicField.toString());

        StructField basicBase = new StructField(ByteOrder.BIG_ENDIAN,
                BasicBaseBean.class.getDeclaredField("value"));
        StructField plain = new StructField(ByteOrder.BIG_ENDIAN,
                PlainBean.class.getDeclaredField("value"));
        StructField handled = new StructField(ByteOrder.BIG_ENDIAN,
                HandledBean.class.getDeclaredField("value"));
        assertEquals(StructDefinition.Category.HANDLER, basicBase.category());
        assertEquals(StructDefinition.Category.HANDLER, plain.category());
        assertEquals(StructDefinition.Category.HANDLER, handled.category());

        Field typeResolver = StructField.class.getDeclaredField("type");
        typeResolver.setAccessible(true);
        Object original = typeResolver.get(basicField);
        try {
            typeResolver.set(basicField, (UnaryOperator<Type>) ignored -> null);
            assertThrows(TypeJudgmentException.class, () -> basicField.type(AccessorBean.class));
            typeResolver.set(basicField,
                             (UnaryOperator<Type>) ignored -> GenericBox.class.getTypeParameters()[0]);
            assertThrows(TypeJudgmentException.class, () -> basicField.type(AccessorBean.class));
        }
        finally {
            typeResolver.set(basicField, original);
        }

        assertInvalidProperty(StaticGetterBean.class);
        assertInvalidProperty(WrongGetterBean.class);
        assertInvalidProperty(PrivateGetterBean.class);
        assertInvalidProperty(PrivateSetterBean.class);
        assertInvalidProperty(StaticSetterBean.class);
        assertInvalidProperty(NonVoidSetterBean.class);
        assertInvalidProperty(MultiParameterSetterBean.class);
        assertInvalidProperty(SubtypeSetterBean.class);

        StructField generic = field(GenericBox.class, "value");
        assertThrows(TypeJudgmentException.class, () -> generic.type(GenericBox.class));
        assertThrows(TypeJudgmentException.class, () -> generic.type(String.class));
        Type unrelatedParameterized = new TypeToken<List<String>>() {}.getType();
        assertThrows(TypeJudgmentException.class, () -> generic.type(unrelatedParameterized));
        Type unrelatedClassHierarchy = new TypeToken<GenericPair<CInt, CInt>>() {}.getType();
        assertThrows(TypeJudgmentException.class, () -> generic.type(unrelatedClassHierarchy));
        Type unsupportedType = unknownType();
        assertThrows(TypeJudgmentException.class, () -> generic.type(unsupportedType));

        GenericArrayType directArray = () -> BigEndianLeaf.class;
        assertEquals(getStructDefinition(BigEndianLeaf.class), getStructDefinition(directArray));
    }

    private static StructField field(Class<?> type, String name) {
        StructDefinition definition = getStructDefinition(type);
        for (StructField field : definition.fields()) {
            if (field.wrapped().getName().equals(name)) return field;
        }
        throw new AssertionError("field not found: " + name);
    }

    private static BigEndianLeaf leaf(int value) {
        BigEndianLeaf leaf = new BigEndianLeaf();
        leaf.setValue(new CInt(value));
        return leaf;
    }

    private static byte[] bytes(ByteBuf buffer) {
        byte[] bytes = new byte[buffer.readableBytes()];
        buffer.getBytes(buffer.readerIndex(), bytes);
        return bytes;
    }

    private static Type unknownType() {
        return new Type() {
            @Override
            public String getTypeName() {
                return "unknown";
            }
        };
    }

    private static ParameterizedType parameterized(Class<?> rawType) {
        return new ParameterizedType() {
            @Override public Type[] getActualTypeArguments() { return new Type[0]; }
            @Override public Type getRawType() { return rawType; }
            @Override public Type getOwnerType() { return null; }
        };
    }

    private static void assertInvalidProperty(Class<?> beanType) throws Exception {
        Field field = beanType.getDeclaredField("value");
        assertThrows(SerializeException.class, () -> new StructField(ByteOrder.BIG_ENDIAN, field));
    }

    /**
     * Provides an array with a type variable as its component type.
     *
     * @author fengbinbin
     * @version 1.0
     * @since 2026-07-29
     */
    private static class GenericArrayHolder<T> {
        T[] values;
    }

    /**
     * Provides a field whose collection element has an upper-bounded wildcard type.
     *
     * @author fengbinbin
     * @version 1.0
     * @since 2026-07-29
     */
    private static class WildcardHolder {
        List<? extends BigEndianLeaf> values;
    }

    /**
     * Provides a class without a struct annotation for classification tests.
     *
     * @author fengbinbin
     * @version 1.0
     * @since 2026-07-29
     */
    private static class Unannotated {
    }

    /**
     * Provides ordinary, static, ignored, and transient fields for field selection tests.
     *
     * @author fengbinbin
     * @version 1.0
     * @since 2026-07-29
     */
    private static class FieldKinds {
        static int staticValue;
        int normal;
        @Ignore int ignored;
        transient int transientValue;
    }

    /**
     * Supplies a field annotation type for testing handler type resolution.
     *
     * @author fengbinbin
     * @version 1.0
     * @since 2026-08-02
     */
    private @interface TestHandlerAnnotation {
    }

    /**
     * Implements a comparable contract alongside a struct field handler to test interface selection.
     *
     * @author fengbinbin
     * @version 1.0
     * @since 2026-07-29
     */
    private static class MultiInterfaceHandler extends GenericHandler<TestHandlerAnnotation>
            implements Comparable<MultiInterfaceHandler>, AnnotatedStructFieldHandler<TestHandlerAnnotation> {
        @Override
        public int compareTo(MultiInterfaceHandler other) {
            return 0;
        }
    }

    /**
     * Leaves the handler annotation type open so a subclass can supply it.
     *
     * @author fengbinbin
     * @version 1.0
     * @since 2026-07-29
     */
    private static class GenericHandler<A extends Annotation> implements AnnotatedStructFieldHandler<A> {
        @Override
        public boolean isSingleton() {
            return false;
        }

        @Override
        public void doValid(A annotation, Field field) {
            // Scanner tests only inspect the handler's annotation type.
        }

        @Override
        public Object doRead(StructSerializer serializer, Type root, Object struct, StructField field,
                             Type fieldType, ByteBuf reading, A annotation) {
            throw new UnsupportedOperationException();
        }

        @Override
        public void doWrite(StructSerializer serializer, Type root, Object struct, StructField field,
                            Type fieldType, Object value, ByteBuf writing, A annotation) {
            throw new UnsupportedOperationException();
        }
    }

    /**
     * Binds the handler annotation type through a generic superclass.
     *
     * @author fengbinbin
     * @version 1.0
     * @since 2026-07-29
     */
    private static class InheritedHandler extends GenericHandler<TestHandlerAnnotation> {
    }

    /**
     * Declares a bean property typed as the abstract basic value base class.
     *
     * @author fengbinbin
     * @version 1.0
     * @since 2026-07-29
     */
    public static class BasicBaseBean {
        private Basic value;
        public Basic getValue() { return value; }
        public void setValue(Basic value) { this.value = value; }
    }

    /**
     * Provides a String property without a field handler annotation.
     *
     * @author fengbinbin
     * @version 1.0
     * @since 2026-07-29
     */
    public static class PlainBean {
        private String value;
        public String getValue() { return value; }
        public void setValue(String value) { this.value = value; }
    }

    /**
     * Provides a String property annotated for one-byte text serialization.
     *
     * @author fengbinbin
     * @version 1.0
     * @since 2026-07-29
     */
    public static class HandledBean {
        @ToCharSequence(bufferLength = 1)
        private String value;
        public String getValue() { return value; }
        public void setValue(String value) { this.value = value; }
    }

    /**
     * Declares a static getter for an instance struct field.
     *
     * @author fengbinbin
     * @version 1.0
     * @since 2026-07-29
     */
    public static class StaticGetterBean {
        // The test looks up this field to check that a static getter is rejected.
        @SuppressWarnings("java:S1068")
        private CInt value;
        public static CInt getValue() { return null; }
        public void setValue(CInt value) { this.value = value; }
    }

    /**
     * Declares a getter whose return type differs from the field type.
     *
     * @author fengbinbin
     * @version 1.0
     * @since 2026-07-29
     */
    public static class WrongGetterBean {
        // The test compares this field's type with the getter's return type.
        @SuppressWarnings("java:S1068")
        private CInt value;
        public String getValue() { return ""; }
        public void setValue(CInt value) { this.value = value; }
    }

    /**
     * Declares a static setter for an instance struct field.
     *
     * @author fengbinbin
     * @version 1.0
     * @since 2026-07-29
     */
    public static class StaticSetterBean {
        private CInt value;
        public CInt getValue() { return value; }
        public static void setValue(CInt value) {
            // Property validation rejects the static setter before it can run.
        }
    }

    /**
     * Declares a nonpublic getter for a struct field.
     *
     * @author fengbinbin
     * @version 1.0
     * @since 2026-07-29
     */
    public static class PrivateGetterBean {
        private CInt value;
        @SuppressWarnings("java:S1144")
        private CInt getValue() { return value; }
        public void setValue(CInt value) { this.value = value; }
    }

    /**
     * Declares a nonpublic setter for a struct field.
     *
     * @author fengbinbin
     * @version 1.0
     * @since 2026-07-29
     */
    public static class PrivateSetterBean {
        private CInt value;
        public CInt getValue() { return value; }
        @SuppressWarnings("java:S1144")
        private void setValue(CInt value) { this.value = value; }
    }

    /**
     * Declares a struct field setter that returns the assigned value.
     *
     * @author fengbinbin
     * @version 1.0
     * @since 2026-07-29
     */
    public static class NonVoidSetterBean {
        private CInt value;
        public CInt getValue() { return value; }
        public CInt setValue(CInt value) { return this.value = value; }
    }

    /**
     * Declares a struct field setter with an extra parameter.
     *
     * @author fengbinbin
     * @version 1.0
     * @since 2026-07-29
     */
    public static class MultiParameterSetterBean {
        private CInt value;
        public CInt getValue() { return value; }
        @SuppressWarnings("java:S1172")
        public void setValue(CInt value, int ignored) { this.value = value; }
    }

    /**
     * Declares a setter that accepts a narrower type than the struct field.
     *
     * @author fengbinbin
     * @version 1.0
     * @since 2026-07-29
     */
    public static class SubtypeSetterBean {
        private Basic value;
        public Basic getValue() { return value; }
        public void setValue(CInt value) { this.value = value; }
    }
}
