package org.fz.nettyx.serializer.schema.type;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import org.fz.nettyx.exception.SerializeException;
import org.fz.nettyx.serializer.basic.Basic;
import org.fz.nettyx.serializer.basic.c.signed.CDouble;
import org.fz.nettyx.serializer.basic.c.signed.CInt;
import org.fz.nettyx.serializer.basic.c.signed.CLong8;
import org.fz.nettyx.serializer.basic.c.unsigned.CuChar;
import org.fz.nettyx.serializer.basic.cpp.CppBool;
import org.fz.nettyx.serializer.basic.cpp.unsigned.CppChar16T;
import org.junit.Test;

import java.nio.ByteOrder;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

public class BasicTypeResolverCoercionTest
{
    @Test
    public void numericCoercionsPreserveTheWireValue()
    {
        Locale previous = Locale.getDefault(Locale.Category.FORMAT);
        try {
            Locale.setDefault(Locale.Category.FORMAT, Locale.US);
            assertEquals(1234, writeAndRead(CInt.class, " 1,234.5 "));
            assertEquals(67305985, writeAndRead(CInt.class, new byte[] {1, 2, 3, 4}));
            assertEquals(100L, writeAndRead(CLong8.class, Optional.of("1e2")));
            assertEquals(Double.POSITIVE_INFINITY, writeAndRead(CDouble.class, "Infinity d"));
            assertEquals((short) 0, writeAndRead(CuChar.class, " "));
            assertEquals((short) 255, writeAndRead(CuChar.class, "255.9"));
        }
        finally {
            Locale.setDefault(Locale.Category.FORMAT, previous);
        }
    }

    @Test
    public void booleanAndCharacterCoercionsPreserveTheirDifferentRules()
    {
        assertEquals(true, writeAndRead(CppBool.class, " YES "));
        assertEquals(false, writeAndRead(CppBool.class, "2"));
        assertEquals(true, writeAndRead(CppBool.class, 2));
        assertEquals(' ', writeAndRead(CppChar16T.class, " a"));
        assertEquals((char) 1, writeAndRead(CppChar16T.class, true));
    }

    @Test
    public void numericWriterAndConstructorKeepTheirFailureContracts()
    {
        assertThrows(NullPointerException.class, () -> writeAndRead(CInt.class, "1e2"));
        SerializeException error = assertThrows(SerializeException.class,
                () -> BasicTypeResolver.valueBasic(CInt.class, "1e2"));
        assertTrue(error.getCause() instanceof NumberFormatException);
        SerializeException truncated = assertThrows(SerializeException.class,
                () -> BasicTypeResolver.valueBasic(CInt.class, new byte[] {1, 2, 3}));
        assertTrue(truncated.getCause() instanceof ArrayIndexOutOfBoundsException);
    }

    @Test
    public void mapToCustomBasicConvertsBeanPropertiesIndependently()
    {
        for (String invalid : new String[] {"invalid", " ", null}) {
            Map<String, Object> source = new LinkedHashMap<>();
            source.put("enabled", "yes");
            source.put("count", invalid);
            source.put("sequence", invalid);
            source.put("octet", invalid);
            source.put("readOnly", 99);
            source.put("flags", List.of("yes", "off"));
            source.put("item_label", "kept");
            source.put("unknown", 1);
            source.put("virtual", "ignored");

            CustomValue value = BasicTypeResolver.valueBasic(CustomBasic.class, source).value();
            assertTrue(value.enabled);
            assertNull(value.count);
            assertEquals(0, value.sequence);
            assertEquals(0, value.octet);
            assertEquals(3, value.getReadOnly());
            assertEquals(List.of(true, false), value.flags);
            assertEquals("kept", value.itemLabel);
        }

        CustomValue missing = BasicTypeResolver.valueBasic(CustomBasic.class, Map.of("enabled", "yes")).value();
        assertEquals(Integer.valueOf(17), missing.count);
        assertEquals(19, missing.sequence);
    }

    @Test
    public void mapToCustomBasicCoercesTypedMapEntries()
    {
        CustomValue value = BasicTypeResolver.valueBasic(CustomBasic.class, Map.of(
                "flagsByName", Map.of("primary", "yes", "secondary", "on", "disabled", "off"),
                "count", "invalid",
                "itemLabel", "kept")).value();

        assertEquals(Map.of("primary", true, "secondary", true, "disabled", false), value.flagsByName);
        assertNull(value.count);
        assertEquals("kept", value.itemLabel);
    }

    private static Object writeAndRead(Class<? extends Basic<?>> type, Object value)
    {
        ByteBuf buffer = Unpooled.buffer();
        try {
            BasicTypeResolver.valueWriterFor(type).write(buffer, ByteOrder.LITTLE_ENDIAN, value);
            return BasicTypeResolver.valueReaderFor(type).read(buffer, ByteOrder.LITTLE_ENDIAN);
        }
        finally {
            buffer.release();
        }
    }

    public static final class CustomValue implements Comparable<CustomValue>
    {
        private boolean enabled;
        private Integer count = 17;
        private int sequence = 19;
        private byte octet = 7;
        private int readOnly = 3;
        private List<Boolean> flags = List.of(false);
        private Map<String, Boolean> flagsByName = Map.of();
        private String itemLabel = "";

        public void setEnabled(boolean enabled)
        {
            this.enabled = enabled;
        }

        public void setCount(Integer count)
        {
            this.count = count;
        }

        public void setSequence(int sequence)
        {
            this.sequence = sequence;
        }

        public void setOctet(byte octet)
        {
            this.octet = octet;
        }

        public int getReadOnly()
        {
            return readOnly;
        }

        public void setFlags(List<Boolean> flags)
        {
            this.flags = flags;
        }

        public void setFlagsByName(Map<String, Boolean> flagsByName)
        {
            this.flagsByName = flagsByName;
        }

        public void setItemLabel(String itemLabel)
        {
            this.itemLabel = itemLabel;
        }

        public void setVirtual(String itemLabel)
        {
            this.itemLabel = itemLabel;
        }

        @Override
        public int compareTo(CustomValue other)
        {
            return itemLabel.compareTo(other.itemLabel);
        }
    }

    public static final class CustomBasic extends Basic<CustomValue>
    {
        public CustomBasic(CustomValue value)
        {
            super(value);
        }

        @Override
        public int size()
        {
            throw new UnsupportedOperationException();
        }

        @Override
        public boolean hasSigned()
        {
            throw new UnsupportedOperationException();
        }

        @Override
        public void write(ByteBuf writingBuf, ByteOrder byteOrder)
        {
            throw new UnsupportedOperationException();
        }

        @Override
        protected CustomValue read(ByteBuf readingBuf, ByteOrder byteOrder)
        {
            throw new UnsupportedOperationException();
        }
    }
}
