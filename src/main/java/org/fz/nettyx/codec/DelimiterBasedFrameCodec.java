package org.fz.nettyx.codec;


import io.netty.buffer.ByteBuf;
import io.netty.buffer.ByteBufUtil;
import io.netty.buffer.Unpooled;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.CombinedChannelDuplexHandler;
import io.netty.handler.codec.DelimiterBasedFrameDecoder;
import io.netty.handler.codec.MessageToByteEncoder;
import io.netty.util.ReferenceCountUtil;
import lombok.AccessLevel;
import lombok.experimental.FieldDefaults;
import org.fz.nettyx.codec.DelimiterBasedFrameCodec.DelimiterBasedFrameEncoder;

/**
 * Extensions to netty's Delimiter Based Frame Decoder
 *
 * @author fengbinbin
 * @version 1.0
 * @since 2021 /9/2 9:17
 */
public class DelimiterBasedFrameCodec extends CombinedChannelDuplexHandler<DelimiterBasedFrameDecoder,
        DelimiterBasedFrameEncoder> {

    public DelimiterBasedFrameCodec(DelimiterBasedFrameDecoder decoder, DelimiterBasedFrameEncoder encoder)
    {
        super(decoder, encoder);
    }

    public DelimiterBasedFrameCodec(int maxFrameLength, ByteBuf delimiter)
    {
        this(maxFrameLength, true, true, delimiter);
    }

    public DelimiterBasedFrameCodec(int maxFrameLength, boolean stripDelimiter, ByteBuf delimiter)
    {
        this(maxFrameLength, stripDelimiter, true, delimiter);
    }

    public DelimiterBasedFrameCodec(int maxFrameLength, boolean stripDelimiter, boolean failFast, ByteBuf delimiter)
    {
        // Netty's decoder only slices the delimiter, but either handler can be removed independently.
        ByteBuf delimiterCopy = Unpooled.unreleasableBuffer(Unpooled.wrappedBuffer(ByteBufUtil.getBytes(delimiter)));
        init(new DelimiterBasedFrameDecoder(maxFrameLength, stripDelimiter, failFast, delimiterCopy),
             new DelimiterBasedFrameEncoder(delimiterCopy));
    }

    /**
     * Appends the configured delimiter to each outbound frame.
     *
     * @author fengbinbin
     * @version 1.0
     * @since 2021-12-22
     */
    @FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
    public static class DelimiterBasedFrameEncoder extends MessageToByteEncoder<ByteBuf> {

        ByteBuf delimiter;

        public DelimiterBasedFrameEncoder(ByteBuf delimiter)
        {
            this.delimiter = delimiter.retainedSlice();
        }

        @Override
        public void handlerRemoved(ChannelHandlerContext ctx) throws Exception {
            ReferenceCountUtil.release(delimiter);
            super.handlerRemoved(ctx);
        }

        @Override
        public void encode(
                ChannelHandlerContext ctx,
                ByteBuf               msg,
                ByteBuf               out)
        {
            out.writeBytes(msg);
            out.writeBytes(delimiter, delimiter.readerIndex(), delimiter.readableBytes());
        }

    }
}
