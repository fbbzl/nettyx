package org.fz.nettyx.handler;

import io.netty.channel.*;
import io.netty.util.ReferenceCountUtil;
import io.netty.util.internal.logging.InternalLogger;
import io.netty.util.internal.logging.InternalLoggerFactory;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;

import java.util.function.Predicate;

/**
 * The type Message stealer.Can be used to filter parts of the message you don't need
 *
 * @author fengbinbin
 * @version 1.0
 * @since 4 /14/2022 7:30 PM
 */
@SuppressWarnings("unchecked")
public class MessageFilter extends ChannelHandlerAdapter
{

    private static final InternalLogger log = InternalLoggerFactory.getInstance(MessageFilter.class);

    /**
     * Forwards inbound messages that satisfy the configured predicate and releases rejected messages.
     *
     * @author fengbinbin
     * @version 1.0
     * @since 2024-04-17
     */
    @FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
    @RequiredArgsConstructor
    public static class InboundFilter<M> extends ChannelInboundHandlerAdapter
    {
        final Predicate<M> fireCondition;

        @Override
        public void channelRead(ChannelHandlerContext ctx, Object msg) throws Exception
        {
            boolean shouldFire;
            try {
                shouldFire = fireCondition.test((M) msg);
            }
            catch (Exception e) {
                ReferenceCountUtil.release(msg);
                ctx.fireExceptionCaught(e);
                return;
            }

            if (shouldFire)
                super.channelRead(ctx, msg);
            else {
                log.debug("inbound message [{}] has been filtered", msg);
                ReferenceCountUtil.release(msg);
            }
        }
    }

    /**
     * Writes outbound messages that satisfy the configured predicate and releases rejected messages.
     *
     * @author fengbinbin
     * @version 1.0
     * @since 2024-04-17
     */
    @FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
    @RequiredArgsConstructor
    public static class OutboundFilter<M> extends ChannelOutboundHandlerAdapter
    {

        Predicate<M> fireCondition;

        @Override
        public void write(
                ChannelHandlerContext ctx,
                Object msg,
                ChannelPromise promise) throws Exception
        {
            boolean shouldFire;
            try {
                shouldFire = fireCondition.test((M) msg);
            }
            catch (Exception e) {
                ReferenceCountUtil.release(msg);
                promise.setFailure(e);
                return;
            }

            if (shouldFire)
                super.write(ctx, msg, promise);
            else {
                log.debug("outbound message [{}] has been filtered", msg);
                ReferenceCountUtil.release(msg);
                promise.setSuccess();
            }
        }
    }
}
