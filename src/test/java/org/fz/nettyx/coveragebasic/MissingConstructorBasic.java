package org.fz.nettyx.coveragebasic;

import io.netty.buffer.ByteBuf;
import org.fz.nettyx.serializer.struct.basic.Basic;

import java.nio.ByteOrder;

/**
 * Omits the buffer constructor required for reflective basic type registration.
 *
 * @author fengbinbin
 * @version 1.0
 * @since 2026-07-29
 */
public class MissingConstructorBasic extends Basic<Integer> {
    public MissingConstructorBasic(Integer value) { super(value); }
    @Override public boolean hasSigned() { return true; }
    @Override public int size() { return 1; }
    @Override public void write(ByteBuf writingBuf, ByteOrder byteOrder) {
        // Registration rejects this fixture before serialization can use it.
    }
    @Override protected Integer read(ByteBuf readingBuf, ByteOrder byteOrder) { return 0; }
}
