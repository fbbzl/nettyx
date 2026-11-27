package org.fz.nettyx.codec;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.ByteBufUtil;
import io.netty.buffer.Unpooled;
import org.junit.Test;

import java.util.Map;

import static org.junit.Assert.assertArrayEquals;

public class AIEscapeTest
{
    @Test
    public void escapesSingleAndMultiByteSequencesWhilePreservingOtherBytes()
    {
        AIEscape escape = new AIEscape(Map.of(
                new byte[]{0x7E}, new byte[]{0x7E, 0x7E},
                new byte[]{0x7D, 0x5E}, new byte[]{0x7E, 0x7D, 0x5E}));
        ByteBuf input = Unpooled.wrappedBuffer(new byte[]{0x01, 0x02, 0x7E, 0x04, 0x7D, 0x5E, 0x06, 0x07});
        byte[] expected = {0x01, 0x02, 0x7E, 0x7E, 0x04, 0x7E, 0x7D, 0x5E, 0x06, 0x07};

        try {
            ByteBuf output = escape.escape(input);
            try {
                assertArrayEquals(expected, ByteBufUtil.getBytes(output));
            } finally {
                output.release();
            }
        } finally {
            input.release();
        }
    }
}
