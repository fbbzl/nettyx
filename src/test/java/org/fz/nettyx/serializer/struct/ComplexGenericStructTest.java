package org.fz.nettyx.serializer.struct;

import com.google.common.reflect.TypeToken;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import org.fz.nettyx.codec.model.*;
import org.fz.nettyx.serializer.struct.basic.c.signed.CChar;
import org.fz.nettyx.serializer.struct.basic.c.signed.CInt;
import org.fz.nettyx.serializer.struct.basic.c.signed.CLong4;
import org.junit.Test;

import java.util.Arrays;

import static org.fz.nettyx.serializer.struct.StructSerializer.toByteBuf;
import static org.fz.nettyx.serializer.struct.StructSerializer.toStruct;
import static org.junit.Assert.assertNotNull;

/**
 * Tests serialization of nested generics, bounded parameters, and repeated generic classes with different arguments.
 *
 * @author fengbinbin
 * @version 1.0
 * @since 2026-06-21
 */
public class ComplexGenericStructTest extends AbstractStructSerializerTest {

    @Test
    public void testNestedGeneric() {
        byte[] bytes = new byte[9];
        Arrays.fill(bytes, (byte) 67);
        assertRoundTrip(new TypeToken<NestedGeneric<CInt, CChar>>() {}, bytes);
    }

    @Test
    public void testNestedArrayGeneric() {
        byte[] bytes = new byte[22];
        Arrays.fill(bytes, (byte) 67);
        assertRoundTrip(new TypeToken<NestedArrayGeneric<CInt, CChar>>() {}, bytes);
    }

    @Test
    public void testDeepNestedParameterized() {
        byte[] bytes = new byte[10];
        Arrays.fill(bytes, (byte) 67);
        assertRoundTrip(new TypeToken<GenericBox<GenericPair<GenericTriple<CInt, CChar, CLong4>, CChar>>>() {}, bytes);
    }

    @Test
    public void testDerivedGeneric() {
        byte[] bytes = new byte[5];
        Arrays.fill(bytes, (byte) 67);
        assertRoundTrip(new TypeToken<DerivedGeneric<CInt, CChar>>() {}, bytes);
    }

    @Test
    public void testStructBoundedGeneric() {
        byte[] bytes = new byte[5];
        Arrays.fill(bytes, (byte) 67);
        assertRoundTrip(new TypeToken<StructBoundedGeneric<Bill>>() {}, bytes);
    }

    @Test
    public void testInterfaceImplGeneric() {
        byte[] bytes = new byte[4];
        Arrays.fill(bytes, (byte) 67);
        assertRoundTrip(new TypeToken<InterfaceImplGeneric<CInt>>() {}, bytes);
    }

    @Test
    public void testReusedGenericWithDifferentTypeArgs() {
        byte[] bytes = new byte[128];
        Arrays.fill(bytes, (byte) 67);

        ReusedGeneric<CInt> intVersion = toStruct(new TypeToken<ReusedGeneric<CInt>>() {}.getType(), Unpooled.wrappedBuffer(bytes));
        assertNotNull(intVersion);
        ByteBuf intBytesBuf = Unpooled.buffer();
        toByteBuf(new TypeToken<ReusedGeneric<CInt>>() {}.getType(), intVersion, intBytesBuf);
        byte[] intBytes = new byte[intBytesBuf.readableBytes()];
        intBytesBuf.readBytes(intBytes);

        ReusedGeneric<CChar> charVersion = toStruct(new TypeToken<ReusedGeneric<CChar>>() {}.getType(), Unpooled.wrappedBuffer(bytes));
        assertNotNull(charVersion);
        ByteBuf charBytesBuf = Unpooled.buffer();
        toByteBuf(new TypeToken<ReusedGeneric<CChar>>() {}.getType(), charVersion, charBytesBuf);
        byte[] charBytes = new byte[charBytesBuf.readableBytes()];
        charBytesBuf.readBytes(charBytes);

        assertNotNull(intBytes);
        assertNotNull(charBytes);
    }

}
