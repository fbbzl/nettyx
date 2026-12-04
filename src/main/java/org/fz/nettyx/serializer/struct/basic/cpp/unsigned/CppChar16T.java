package org.fz.nettyx.serializer.struct.basic.cpp.unsigned;

import io.netty.buffer.ByteBuf;
import org.fz.nettyx.serializer.struct.basic.cpp.CppBasic;

import java.nio.ByteOrder;
import java.util.Objects;

/**
 * this type in Cpp language is char16_t
 *
 * @author fengbinbin
 * @version 1.0
 * @since 2023/12/27 13:31
 */
public class CppChar16T extends CppBasic<Character> {

    public CppChar16T(Character value) {
        super(value);
    }

    public CppChar16T(ByteBuf buf, ByteOrder byteOrder) {
        super(buf, byteOrder);
    }

    @Override
    public int size() { return 2; }

    @Override
    public boolean hasSigned() {
        return false;
    }

    public void write(ByteBuf writingBuf, ByteOrder byteOrder) {
        if (byteOrder == ByteOrder.LITTLE_ENDIAN)
            writingBuf.writeShortLE((short) value.charValue());
        else
            writingBuf.writeChar(value);
    }

    @Override
    protected Character read(ByteBuf readingBuf, ByteOrder byteOrder) {
        if (byteOrder == ByteOrder.LITTLE_ENDIAN)
            return (char) readingBuf.readShortLE();
        else
            return readingBuf.readChar();
    }

    @Override
    public String toString() {
        return Objects.toString(value, "");
    }

}
