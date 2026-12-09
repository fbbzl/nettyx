package org.fz.nettyx.serializer.struct;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import org.fz.nettyx.beanmodel.valid.AccessorBean;
import org.fz.nettyx.beanmodel.valid.BasicArrayBean;
import org.fz.nettyx.beanmodel.valid.FlexibleBasicArrayBean;
import org.fz.nettyx.beanmodel.valid.InheritedAccessorBean;
import org.fz.nettyx.exception.SerializeException;
import org.fz.nettyx.serializer.struct.basic.c.signed.CInt;
import org.junit.Test;

import java.nio.ByteOrder;
import java.util.function.BiFunction;

import static org.fz.nettyx.serializer.struct.StructSerializer.toByteBuf;
import static org.fz.nettyx.serializer.struct.StructSerializer.toStruct;
import static org.junit.Assert.*;

/**
 * Checks generated bean accessors, field encoding, and rejection of invalid definitions during scanning.
 *
 * @author fengbinbin
 * @version 1.0
 * @since 2026-07-11
 */
public class StructBeanValidationTest {

    @Test
    public void generatedAccessorCallsBeanGetterAndSetter() {
        new StructContext("org.fz.nettyx.beanmodel.valid");

        AccessorBean decoded = toStruct(AccessorBean.class,
                                        Unpooled.wrappedBuffer(new byte[]{0, 0, 0, 42}));
        assertEquals(1, decoded.setterCalls());
        assertEquals(Integer.valueOf(42), decoded.getValue().value());
        int getterCallsBeforeWrite = decoded.getterCalls();

        ByteBuf output = Unpooled.buffer();
        try {
            toByteBuf(decoded, output);
            assertEquals(getterCallsBeforeWrite + 1, decoded.getterCalls());
            byte[] actual = new byte[output.readableBytes()];
            output.readBytes(actual);
            assertArrayEquals(new byte[]{0, 0, 0, 42}, actual);
        }
        finally {
            output.release();
        }
    }

    @Test
    public void inheritedBeanAccessorsAreSupported() {
        new StructContext("org.fz.nettyx.beanmodel.valid");

        InheritedAccessorBean decoded = toStruct(InheritedAccessorBean.class,
                                                  Unpooled.wrappedBuffer(new byte[]{42, 0, 0, 0}));
        assertEquals(Integer.valueOf(42), decoded.getInherited().value());
    }

    @Test
    public void littleEndianStructSerializesLeastSignificantByteFirst() {
        new StructContext("org.fz.nettyx.beanmodel.valid");
        InheritedAccessorBean value = new InheritedAccessorBean();
        value.setInherited(new CInt(42));

        ByteBuf output = Unpooled.buffer();
        try {
            toByteBuf(value, output);
            byte[] actual = new byte[output.readableBytes()];
            output.readBytes(actual);
            assertArrayEquals(new byte[]{42, 0, 0, 0}, actual);
        }
        finally {
            output.release();
        }
    }

    @Test
    public void concreteBasicArrayDoesNotUseConstructorCacheAtRuntime() {
        new StructContext("org.fz.nettyx.beanmodel.valid");
        BiFunction<ByteBuf, ByteOrder, ?> constructor =
                StructContext.BASIC_CONSTRUCTOR_CACHE.remove(CInt.class);
        try {
            BasicArrayBean decoded = toStruct(BasicArrayBean.class,
                                              Unpooled.wrappedBuffer(new byte[]{
                                                      0, 0, 0, 1,
                                                      0, 0, 0, 2
                                              }));
            assertEquals(Integer.valueOf(1), decoded.getValues()[0].value());
            assertEquals(Integer.valueOf(2), decoded.getValues()[1].value());
        }
        finally {
            StructContext.BASIC_CONSTRUCTOR_CACHE.put(CInt.class, constructor);
        }
    }

    @Test
    public void flexibleConcreteBasicArrayDoesNotUseConstructorCacheAtRuntime() {
        new StructContext("org.fz.nettyx.beanmodel.valid");
        BiFunction<ByteBuf, ByteOrder, ?> constructor =
                StructContext.BASIC_CONSTRUCTOR_CACHE.remove(CInt.class);
        try {
            FlexibleBasicArrayBean decoded = toStruct(FlexibleBasicArrayBean.class,
                                                      Unpooled.wrappedBuffer(new byte[]{
                                                              1, 0, 0, 0,
                                                              2, 0, 0, 0
                                                      }));
            assertEquals(2, decoded.getValues().length);
            assertEquals(Integer.valueOf(1), decoded.getValues()[0].value());
            assertEquals(Integer.valueOf(2), decoded.getValues()[1].value());
        }
        finally {
            StructContext.BASIC_CONSTRUCTOR_CACHE.put(CInt.class, constructor);
        }
    }

    @Test
    public void missingGetterIsRejectedDuringScan() {
        assertThrows(SerializeException.class,
                     () -> new StructContext("org.fz.nettyx.beanmodel.missinggetter"));
    }

    @Test
    public void missingSetterIsRejectedDuringScan() {
        assertThrows(SerializeException.class,
                     () -> new StructContext("org.fz.nettyx.beanmodel.missingsetter"));
    }

    @Test
    public void nonVoidSetterIsRejectedDuringScan() {
        assertThrows(SerializeException.class,
                     () -> new StructContext("org.fz.nettyx.beanmodel.wrongsetter"));
    }

    @Test
    public void toArrayOnNonArrayFieldIsRejectedDuringScan() {
        assertThrows(SerializeException.class,
                     () -> new StructContext("org.fz.nettyx.beanmodel.invalidarray"));
    }

    @Test
    public void incompatibleCharSequenceFieldIsRejectedDuringScan() {
        assertThrows(SerializeException.class,
                     () -> new StructContext("org.fz.nettyx.beanmodel.invalidcharsequence"));
    }
}
