package org.fz.nettyx.codec;

import io.netty.buffer.ByteBuf;
import io.netty.channel.ChannelHandlerContext;
import io.netty.handler.codec.ByteToMessageCodec;
import io.netty.util.internal.logging.InternalLogger;
import io.netty.util.internal.logging.InternalLoggerFactory;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;

import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * basic string codec
 *
 * @author fengbinbin
 * @version 1.0
 * @since 2021 /4/9 16:35
 */
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class StringMessageCodec extends ByteToMessageCodec<String> {

    private static final InternalLogger log = InternalLoggerFactory.getInstance(StringMessageCodec.class);
    Charset        charset;

    @Override
    protected void decode(ChannelHandlerContext channelHandlerContext, ByteBuf in, List<Object> list)
    {
        list.add(in.readCharSequence(in.readableBytes(), charset).toString());
    }

    @Override
    protected void encode(ChannelHandlerContext channelHandlerContext, String msg, ByteBuf out)
    {
        if (StandardCharsets.UTF_8.equals(charset)) out.writeCharSequence(msg, charset);
        else                                        out.writeBytes(msg.getBytes(charset));
    }

}
