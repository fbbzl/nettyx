package org.fz.nettyx.codec;


import io.netty.buffer.ByteBuf;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.CombinedChannelDuplexHandler;
import io.netty.handler.codec.DelimiterBasedFrameDecoder;
import io.netty.handler.codec.MessageToByteEncoder;
import io.netty.util.ReferenceCountUtil;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import org.fz.nettyx.codec.StartEndFlagFrameCodec.StartEndFlagFrameDecoder;
import org.fz.nettyx.codec.StartEndFlagFrameCodec.StartEndFlagFrameEncoder;
import org.fz.nettyx.util.HexKit;

import static io.netty.buffer.Unpooled.wrappedBuffer;
import static lombok.AccessLevel.PRIVATE;

/**
 * Protocols based on start and end characters can be used
 *
 * @author fengbinbin
 * @version 1.0
 * @since 2021 /1/20 15:13
 */
public class StartEndFlagFrameCodec extends CombinedChannelDuplexHandler<StartEndFlagFrameDecoder,
        StartEndFlagFrameEncoder>
{

    public StartEndFlagFrameCodec(int maxFrameLength, boolean strip, byte[] startFlag, byte[] endFlag)
    {
        super(new StartEndFlagFrameDecoder(maxFrameLength, strip, startFlag, endFlag),
              new StartEndFlagFrameEncoder(startFlag, endFlag));
    }

    public StartEndFlagFrameCodec(int maxFrameLength, boolean strip, String startHex, String endHex)
    {
        this(maxFrameLength, strip, HexKit.decode(startHex), HexKit.decode(endHex));
    }

    public StartEndFlagFrameCodec(int maxFrameLength, boolean strip, byte[] startEndSameFlag)
    {
        this(maxFrameLength, strip, startEndSameFlag, startEndSameFlag);
    }

    public StartEndFlagFrameCodec(int maxFrameLength, boolean strip, String startEndSameHex)
    {
        this(maxFrameLength, strip, startEndSameHex, startEndSameHex);
    }

    /**
     * Decodes frames with nonempty payloads.
     *
     * @author fengbinbin
     * @version 1.0
     * @since 2021-12-22
     */
    @FieldDefaults(level = PRIVATE, makeFinal = true)
    public static class StartEndFlagFrameDecoder extends DelimiterBasedFrameDecoder
    {
        byte[]  startFlag;
        byte[]  endFlag;
        boolean stripStartEndDelimiter;

        public StartEndFlagFrameDecoder(int maxFrameLength, boolean stripDelimiter, byte[] startEndSameFlag)
        {
            super(maxFrameLength, true, wrappedBuffer(startEndSameFlag));

            this.stripStartEndDelimiter = stripDelimiter;

            this.startFlag = this.endFlag = startEndSameFlag;
        }

        public StartEndFlagFrameDecoder(int maxFrameLength, boolean stripDelimiter, byte[] startFlag, byte[] endFlag)
        {
            super(maxFrameLength, true, wrappedBuffer(startFlag), wrappedBuffer(endFlag));

            this.stripStartEndDelimiter = stripDelimiter;
            this.startFlag              = startFlag;
            this.endFlag                = endFlag;
        }

        @Override
        public Object decode(ChannelHandlerContext ctx, ByteBuf buf) throws Exception
        {
            ByteBuf decodedByteBuf = (ByteBuf) super.decode(ctx, buf);
            if (decodedByteBuf != null) {
                if (decodedByteBuf.readableBytes() > 0) {
                    if (stripStartEndDelimiter) return decodedByteBuf;
                    return wrappedBuffer(wrappedBuffer(startFlag), decodedByteBuf, wrappedBuffer(endFlag));
                } else {
                    ReferenceCountUtil.release(decodedByteBuf);
                }
            }

            return null;
        }
    }

    /**
     * The type Start end flag frame encoder.
     *
     * @author fengbinbin
     * @version 1.0
     * @since 2021-12-22
     */
    @RequiredArgsConstructor
    @FieldDefaults(level = PRIVATE, makeFinal = true)
    public static class StartEndFlagFrameEncoder extends MessageToByteEncoder<ByteBuf>
    {
        byte[] startFlag;
        byte[] endFlag;

        /**
         * Instantiates a new Start end flag frame encoder.
         *
         * @param startEndSameFlag the start end same flag
         */
        public StartEndFlagFrameEncoder(byte[] startEndSameFlag)
        {
            this.startFlag = this.endFlag = startEndSameFlag;
        }

        @Override
        public void encode(ChannelHandlerContext ctx, ByteBuf applicationDataBytes, ByteBuf byteBuf)
        {
            if (applicationDataBytes.isReadable()) {
                byteBuf.writeBytes(startFlag);
                byteBuf.writeBytes(applicationDataBytes);
                byteBuf.writeBytes(endFlag);
            }
        }
    }

}
