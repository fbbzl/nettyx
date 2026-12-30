package org.fz.nettyx.serializer.struct;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import org.fz.nettyx.exception.SerializeException;
import org.fz.nettyx.serializer.struct.basic.c.signed.CInt;
import org.fz.nettyx.serializer.struct.StructContext.StructDefinition.StructField;
import org.fz.nettyx.serializer.struct.annotation.Ignore;
import org.fz.nettyx.serializer.struct.annotation.Struct;
import org.junit.Test;

import java.lang.annotation.Inherited;
import java.lang.annotation.Retention;
import java.lang.annotation.Target;
import java.nio.ByteOrder;
import java.util.Arrays;
import java.util.List;

import static java.lang.annotation.ElementType.TYPE;
import static java.lang.annotation.RetentionPolicy.RUNTIME;
import static org.junit.Assert.*;

public class StructMetadataMigrationTest
{
    @Test
    public void composedEndianAndInheritedFieldsRemainPartOfWireLayout()
    {
        new StructContext(getClass().getPackageName());
        ByteBuf wire = Unpooled.buffer(8);
        try {
            ComposedStruct value = new ComposedStruct();
            value.setItem(new CInt(2));
            value.setParent(new CInt(3));
            StructSerializer.toByteBuf(value, wire);

            assertEquals(2, wire.getIntLE(0));
            assertEquals(3, wire.getIntLE(4));
            ComposedStruct decoded = StructSerializer.toStruct(ComposedStruct.class, wire);
            assertEquals(Integer.valueOf(2), decoded.GETITEM().value());
            assertEquals(Integer.valueOf(3), decoded.getParent().value());
            assertEquals(ByteOrder.LITTLE_ENDIAN, Struct.Endian.getByteOrder(InheritedEndian.class));
            assertEquals(ByteOrder.nativeOrder(), Struct.Endian.getByteOrder(null));
        }
        finally {
            wire.release();
        }
    }

    @Test
    public void resolvesBeanNamesUsingDeclaredAndInterfaceMethods() throws NoSuchFieldException
    {
        StructField item = new StructField(ByteOrder.BIG_ENDIAN, ComposedStruct.class.getDeclaredField("item"));
        assertEquals("GETITEM", item.getterName());
        assertEquals("setItem", item.setterName());

        StructField flag = new StructField(ByteOrder.BIG_ENDIAN, Flags.class.getDeclaredField("isReady"));
        assertEquals("isReady", flag.getterName());
        assertEquals("setReady", flag.setterName());

        StructField defaultGetter = new StructField(ByteOrder.BIG_ENDIAN, DefaultBean.class.getDeclaredField("measurement"));
        assertEquals("getMeasurement", defaultGetter.getterName());
        assertEquals("SETMEASUREMENT", defaultGetter.setterName());
    }

    @Test
    public void rejectsRecordComponentsWithoutSetters() throws NoSuchFieldException
    {
        var component = UnwritableRecord.class.getDeclaredField("value");
        assertThrows(SerializeException.class, () -> new StructField(ByteOrder.BIG_ENDIAN, component));
        var outer = NonStaticBean.class.getDeclaredField("this$0");
        assertThrows(SerializeException.class, () -> new StructField(ByteOrder.BIG_ENDIAN, outer));
    }

    @Test
    public void annotationCyclesDoNotBlockMetadataDiscovery()
    {
        assertEquals(ByteOrder.nativeOrder(), Struct.Endian.getByteOrder(CyclicAnnotations.class));
    }

    @Test
    public void fieldDiscoveryReturnsNoFieldsForNullType()
    {
        assertEquals(0, StructField.fieldsOf(null).length);
    }

    @Test
    public void inheritedFieldsKeepSeparateEntriesForShadowedNames()
    {
        assertEquals(List.of("item", "parent"), Arrays.stream(StructField.fieldsOf(ComposedStruct.class))
                .map(java.lang.reflect.Field::getName).toList());
        assertEquals(List.of("parent", "parent"), Arrays.stream(StructField.fieldsOf(ShadowingBean.class))
                .map(java.lang.reflect.Field::getName).toList());
    }

    @Test
    public void filtersUnsupportedModelTypesAndRecognizesPublicBeanFields() throws Exception
    {
        assertFalse(StructScannerTestSupport.invoke("isScannableClass", Class.class, Thread.State.class));
        assertFalse(StructScannerTestSupport.invoke("isScannableClass", Class.class, CInt[].class));
        assertFalse(StructScannerTestSupport.invoke("isScannableClass", Class.class, int.class));
        assertFalse(StructScannerTestSupport.invoke("isScannableClass", Class.class, ((Runnable) () -> { }).getClass()));
        assertFalse(StructScannerTestSupport.invoke("isScannableClass", Class.class, javax.swing.JButton.class));
        assertFalse(StructScannerTestSupport.invoke("isScannableClass", Class.class, Class.forName("jdk.internal.misc.Unsafe")));

        var staticFieldFailure = assertThrows(SerializeException.class,
                                               () -> StructScannerTestSupport.invoke("createStructDefinition", Class.class, StaticFields.class));
        assertTrue(staticFieldFailure.getMessage().contains("struct class must be a JavaBean"));

        var publicFieldFailure = assertThrows(SerializeException.class,
                                               () -> StructScannerTestSupport.invoke("createStructDefinition", Class.class, PublicField.class));
        assertTrue(publicFieldFailure.getMessage().contains("struct field must be a readable and writable bean property"));
    }

    @Test
    public void resolvesCommonBooleanBeanGetters()
    {
        try {
            StructField plain = new StructField(ByteOrder.BIG_ENDIAN, Flags.class.getDeclaredField("enabled"));
            assertEquals("getEnabled", plain.getterName());
            assertEquals("setEnabled", plain.setterName());
        } catch (NoSuchFieldException error) {
            throw new AssertionError(error);
        }
    }

    public static class StaticFields
    {
        public static CInt unused;
        // The scanner checks for a JavaBean only when it finds an instance field.
        @SuppressWarnings("java:S1068")
        private CInt value;
    }

    public static class PublicField
    {
        public CInt value;
    }

    @Inherited
    @Retention(RUNTIME)
    @Target(TYPE)
    @Struct(endian = Struct.Endian.LE)
    public @interface LittleEndian { }

    @LittleEndian
    @Struct(endian = Struct.Endian.BE)
    public static class ComposedStruct extends Parent
    {
        private CInt item;
        @Ignore private CInt ignored;

        public CInt GETITEM() { return item; }
        public void setItem(CInt item) { this.item = item; }
    }

    public static class Parent
    {
        private CInt parent;

        public CInt getParent() { return parent; }
        public void setParent(CInt parent) { this.parent = parent; }
    }

    public static class InheritedEndian extends ComposedStruct { }

    public static class ShadowingBean extends Parent
    {
        // Field discovery must keep this declaration and Parent.parent.
        @SuppressWarnings("java:S1068")
        private CInt parent;
    }

    public static class Flags
    {
        private Boolean isReady;
        private boolean enabled;

        public Boolean isReady() { return isReady; }
        public void setReady(Boolean ready) { this.isReady = ready; }
        public boolean getEnabled() { return enabled; }
        public void setEnabled(boolean enabled) { this.enabled = enabled; }
    }

    public interface Measurement
    {
        default CInt getMeasurement() { return new CInt(0); }
    }

    public static class DefaultBean implements Measurement
    {
        // Property lookup starts from this field when resolving the interface getter.
        @SuppressWarnings("java:S1068")
        private CInt measurement;

        public void SETMEASUREMENT(CInt measurement) { this.measurement = measurement; }
    }

    public record UnwritableRecord(CInt value) { }

    public class NonStaticBean
    {
        public StructMetadataMigrationTest outer() { return StructMetadataMigrationTest.this; }
    }

    @Retention(RUNTIME)
    @Second
    public @interface First { }

    @Retention(RUNTIME)
    @First
    public @interface Second { }

    @First
    public static class CyclicAnnotations { }
}
