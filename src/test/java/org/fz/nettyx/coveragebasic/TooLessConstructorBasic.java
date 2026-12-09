package org.fz.nettyx.coveragebasic;

import io.netty.buffer.ByteBuf;
import org.fz.nettyx.exception.TooLessBytesException;
import org.fz.nettyx.serializer.struct.basic.Basic;

import java.nio.ByteOrder;

/**
 * Throws a short-buffer exception when the reflective constructor reads its input.
 *
 * @author fengbinbin
 * @version 1.0
 * @since 2026-09-14
 */
public class TooLessConstructorBasic extends Basic<Integer> {
    public TooLessConstructorBasic(ByteBuf input, ByteOrder order) {
        super(input, order);
    }

    @Override public int size() { return 1; }
    @Override public boolean hasSigned() { return true; }
    @Override public void write(ByteBuf writingBuf, ByteOrder byteOrder) {
        // Reflection exercises only the constructor's read path, so writes are unused here.
    }
    @Override protected Integer read(ByteBuf readingBuf, ByteOrder byteOrder) {
        throw new TooLessBytesException(1, 0);
    }
}
