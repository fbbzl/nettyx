package org.fz.nettyx.handler;

import io.netty.channel.*;
import io.netty.util.ReferenceCountUtil;
import io.netty.util.internal.logging.InternalLogger;
import io.netty.util.internal.logging.InternalLoggerFactory;
import lombok.*;
import lombok.experimental.Accessors;
import lombok.experimental.FieldDefaults;
import lombok.experimental.UtilityClass;
import org.fz.nettyx.action.*;

import java.net.SocketAddress;

import static lombok.AccessLevel.PRIVATE;
import static org.fz.nettyx.action.Actions.invokeAction;

/**
 * channel advice
 * @author fengbinbin
 * @version 1.0
 * @since 2024/2/27 10:58
 */

@UtilityClass
public class ChannelAdvice {

    /**
     * The type Inbound advice.
     *
     * @author fengbinbin
     * @version 1.0
     * @since 2021-12-24
     */
    @Setter
    @RequiredArgsConstructor
    @FieldDefaults(level = PRIVATE)
    @Accessors(chain = true, fluent = true)
    public static class InboundAdvice extends ChannelInboundHandlerAdapter {

        private static final InternalLogger log = InternalLoggerFactory.getInstance(InboundAdvice.class);

        final Channel channel;
        ChannelHandlerContextAction whenChannelRegister;
        ChannelHandlerContextAction whenChannelUnRegister;
        ChannelHandlerContextAction whenChannelActive;
        ChannelHandlerContextAction whenChannelInactive;
        ChannelHandlerContextAction whenWritabilityChanged;
        ChannelHandlerContextAction whenChannelReadComplete;
        ChannelReadAction           whenChannelRead;
        ChannelExceptionAction      whenExceptionCaught;

        /** Observes inbound messages before automatic forwarding; the callback must not forward or release the message. */
        public final InboundAdvice whenChannelRead(ChannelReadAction action)
        {
            this.whenChannelRead = action;
            return this;
        }

        /**
         * When read idle inbound advice.
         *
         * @param idleSeconds the idle seconds
         * @param readIdleAct the read idle action
         * @return the inbound advice
         */
        public final InboundAdvice whenReadIdle(
                int                         idleSeconds,
                ChannelHandlerContextAction readIdleAct)
        {
            ActionIdleStateHandler readIdleStateHandler = ActionIdleStateHandler.newReadIdleHandler(idleSeconds, readIdleAct);
            this.channel.pipeline().addFirst(readIdleStateHandler);
            return this;
        }

        public final InboundAdvice whenReadTimeout(
                int                    timeoutSeconds,
                ChannelExceptionAction timeoutAction)
        {
            return whenReadTimeout(timeoutSeconds, true, timeoutAction);
        }

        /**
         * When read timeout inbound advice.
         *
         * @param timeoutSeconds the timeout seconds
         * @param timeoutAction  the timeout action
         * @return the inbound advice
         */
        public final InboundAdvice whenReadTimeout(
                int                    timeoutSeconds,
                boolean                fireTimeout,
                ChannelExceptionAction timeoutAction)
        {
            ActionReadTimeoutHandler readTimeoutHandler = new ActionReadTimeoutHandler(timeoutSeconds, timeoutAction, fireTimeout);
            this.channel.pipeline().addFirst(readTimeoutHandler);
            return this;
        }

        @Override
        public final void channelRegistered(ChannelHandlerContext ctx) throws Exception
        {
            log.debug("channel registered, remote-address is [{}], local-address is [{}]",
                      ctx.channel().remoteAddress(),
                      ctx.channel().localAddress());
            invokeAction(whenChannelRegister, ctx);
            super.channelRegistered(ctx);
        }

        @Override
        public final void channelUnregistered(ChannelHandlerContext ctx) throws Exception
        {
            log.debug("channel unregistered, remote-address is [{}], local-address is [{}]",
                      ctx.channel().remoteAddress(),
                      ctx.channel().localAddress());
            invokeAction(whenChannelUnRegister, ctx);
            super.channelUnregistered(ctx);
        }

        @Override
        public final void channelActive(ChannelHandlerContext ctx) throws Exception
        {
            log.debug("channel active event triggered, address is [{}]", ctx.channel().remoteAddress());
            invokeAction(whenChannelActive, ctx);
            super.channelActive(ctx);
        }

        @Override
        public final void channelInactive(ChannelHandlerContext ctx) throws Exception
        {
            log.warn("channel in-active event triggered, address is [{}]", ctx.channel().remoteAddress());
            invokeAction(whenChannelInactive, ctx);
            super.channelInactive(ctx);
        }

        @Override
        public final void channelRead(ChannelHandlerContext ctx, Object msg) throws Exception
        {
            log.debug("channel read, remote-address is [{}], local-address is [{}], message is [{}]",
                      ctx.channel().remoteAddress(), ctx.channel().localAddress(), msg);
            boolean advised = false;
            try {
                invokeAction(whenChannelRead, ctx, msg);
                advised = true;
            } finally {
                if (!advised) ReferenceCountUtil.safeRelease(msg);
            }
            super.channelRead(ctx, msg);
        }

        @Override
        public final void channelReadComplete(ChannelHandlerContext ctx) throws Exception
        {
            log.debug("channel read complete, remote-address is [{}], local-address is [{}]",
                      ctx.channel().remoteAddress(),
                      ctx.channel().localAddress());
            invokeAction(whenChannelReadComplete, ctx);
            super.channelReadComplete(ctx);
        }

        @Override
        public final void channelWritabilityChanged(ChannelHandlerContext ctx) throws Exception
        {
            log.debug("channel writability changed, remote-address is [{}], local-address is [{}]",
                      ctx.channel().remoteAddress(), ctx.channel().localAddress());
            invokeAction(whenWritabilityChanged, ctx);
            super.channelWritabilityChanged(ctx);
        }

        @Override
        public void exceptionCaught(ChannelHandlerContext ctx, Throwable cause) throws Exception
        {
            log.error("channel handler exception occurred, remote-address is [{}], local-address is [{}]",
                      ctx.channel().remoteAddress(), ctx.channel().localAddress(), cause);
            invokeAction(whenExceptionCaught, ctx, cause);
            super.exceptionCaught(ctx, cause);
        }
    }

    /**
     * The type Outbound advice.
     *
     * @author fengbinbin
     * @version 1.0
     * @since 2021-12-24
     */
    @Setter
    @RequiredArgsConstructor
    @FieldDefaults(level = PRIVATE)
    @Accessors(chain = true, fluent = true)
    public static class OutboundAdvice extends ChannelOutboundHandlerAdapter {

        private static final InternalLogger log = InternalLoggerFactory.getInstance(OutboundAdvice.class);

        final Channel channel;
        ChannelBindAction           whenBind;
        ChannelConnectAction        whenConnect;
        ChannelPromiseAction        whenDisconnect;
        ChannelPromiseAction        whenClose;
        ChannelPromiseAction        whenDeregister;
        ChannelHandlerContextAction whenRead;
        ChannelHandlerContextAction whenFlush;
        ChannelWriteAction          whenWrite;

        /** Observes outbound messages before automatic forwarding; the callback must not forward or release the message. */
        public final OutboundAdvice whenWrite(ChannelWriteAction action)
        {
            this.whenWrite = action;
            return this;
        }

        /**
         * When write idle outbound advice.
         *
         * @param idleSeconds  the idle seconds
         * @param writeIdleAct the write idle action
         * @return the outbound advice
         */
        public final OutboundAdvice whenWriteIdle(int idleSeconds, ChannelHandlerContextAction writeIdleAct)
        {
            ActionIdleStateHandler writeIdleStateHandler = ActionIdleStateHandler.newWriteIdleHandler(idleSeconds, writeIdleAct);
            this.channel.pipeline().addFirst(writeIdleStateHandler);
            return this;
        }

        public final OutboundAdvice whenWriteTimeout(
                int                    timeoutSeconds,
                boolean                fireTimeout,
                ChannelExceptionAction timeoutAction)
        {
            ActionWriteTimeoutHandler writeTimeoutHandler = new ActionWriteTimeoutHandler(timeoutSeconds, timeoutAction, fireTimeout);
            this.channel.pipeline().addFirst(writeTimeoutHandler);
            return this;
        }

        @Override
        public final void bind(
                ChannelHandlerContext ctx,
                SocketAddress         localAddress,
                ChannelPromise        promise) throws Exception
        {
            log.debug("channel binding, remote-address is [{}], local-address is [{}]", ctx.channel().remoteAddress(),
                      localAddress);
            invokeAction(whenBind, ctx, localAddress, promise);
            super.bind(ctx, localAddress, promise);
        }

        @Override
        public final void connect(
                ChannelHandlerContext ctx,
                SocketAddress         remoteAddress,
                SocketAddress         localAddress,
                ChannelPromise        promise) throws Exception
        {
            log.debug("channel connecting, remote-address is [{}], local-address is [{}]", remoteAddress, localAddress);
            invokeAction(whenConnect, ctx, remoteAddress, localAddress, promise);
            super.connect(ctx, remoteAddress, localAddress, promise);
        }

        @Override
        public final void disconnect(ChannelHandlerContext ctx, ChannelPromise promise) throws Exception
        {
            log.debug("channel disconnect, remote-address is [{}], local-address is [{}]",
                      ctx.channel().remoteAddress(),
                      ctx.channel().localAddress());
            invokeAction(whenDisconnect, ctx, promise);
            super.disconnect(ctx, promise);
        }

        @Override
        public final void close(ChannelHandlerContext ctx, ChannelPromise promise) throws Exception
        {
            log.debug("channel close, remote-address is [{}], local-address is [{}]", ctx.channel().remoteAddress(),
                      ctx.channel().localAddress());
            invokeAction(whenClose, ctx, promise);
            super.close(ctx, promise);
        }

        @Override
        public final void deregister(ChannelHandlerContext ctx, ChannelPromise promise) throws Exception
        {
            log.debug("channel deregister, remote-address is [{}], local-address is [{}]",
                      ctx.channel().remoteAddress(),
                      ctx.channel().localAddress());
            invokeAction(whenDeregister, ctx, promise);
            super.deregister(ctx, promise);
        }

        @Override
        public final void read(ChannelHandlerContext ctx) throws Exception
        {
            log.debug("channel read during writing, remote-address is [{}], local-address is [{}]",
                      ctx.channel().remoteAddress(), ctx.channel().localAddress());
            invokeAction(whenRead, ctx);
            super.read(ctx);
        }

        @Override
        public final void write(
                ChannelHandlerContext ctx,
                Object                msg,
                ChannelPromise        promise) throws Exception
        {
            log.debug("channel write, remote-address is [{}], local-address is [{}]", ctx.channel().remoteAddress(),
                      ctx.channel().localAddress());
            boolean advised = false;
            try {
                invokeAction(whenWrite, ctx, msg, promise);
                advised = true;
            } finally {
                if (!advised) ReferenceCountUtil.safeRelease(msg);
            }
            super.write(ctx, msg, promise);
        }

        @Override
        public final void flush(ChannelHandlerContext ctx) throws Exception
        {
            log.debug("channel flush, remote-address is [{}], local-address is [{}]", ctx.channel().remoteAddress(),
                      ctx.channel().localAddress());
            invokeAction(whenFlush, ctx);
            super.flush(ctx);
        }

        /**
         * Attaches failure listeners to outbound operations so the configured exception callback can run.
         *
         * @author fengbinbin
         * @version 1.0
         * @since 2024-02-27
         */
        @Setter
        @NoArgsConstructor
        @AllArgsConstructor
        @FieldDefaults(level = PRIVATE)
        public static class SimpleOutboundExceptionHandler extends ChannelOutboundHandlerAdapter {

            private static final InternalLogger log = InternalLoggerFactory.getInstance(SimpleOutboundExceptionHandler.class);

            ChannelExceptionAction whenExceptionCaught;

            @Override
            public void bind(
                    ChannelHandlerContext ctx,
                    SocketAddress         localAddress,
                    ChannelPromise        promise) throws Exception
            {
                promise.addListener(failureListener(ctx, this.whenExceptionCaught));
                super.bind(ctx, localAddress, promise);
            }

            @Override
            public void disconnect(ChannelHandlerContext ctx, ChannelPromise promise) throws Exception
            {
                promise.addListener(failureListener(ctx, this.whenExceptionCaught));
                super.disconnect(ctx, promise);
            }

            @Override
            public void close(ChannelHandlerContext ctx, ChannelPromise promise) throws Exception
            {
                promise.addListener(failureListener(ctx, this.whenExceptionCaught));
                super.close(ctx, promise);
            }

            @Override
            public void deregister(ChannelHandlerContext ctx, ChannelPromise promise) throws Exception
            {
                promise.addListener(failureListener(ctx, this.whenExceptionCaught));
                super.deregister(ctx, promise);
            }

            @Override
            public void connect(
                    ChannelHandlerContext ctx,
                    SocketAddress         remoteAddress,
                    SocketAddress         localAddress,
                    ChannelPromise        promise) throws Exception
            {
                promise.addListener(failureListener(ctx, this.whenExceptionCaught));
                super.connect(ctx, remoteAddress, localAddress, promise);
            }

            @Override
            public void write(
                    ChannelHandlerContext ctx,
                    Object                msg,
                    ChannelPromise        promise) throws Exception
            {
                ChannelPromise writePromise = promise.unvoid();
                writePromise.addListener(cf -> {
                    if (cf.cause() != null) {
                        log.error("exception occur while writing, message is [{}]", msg, cf.cause());
                        invokeAction(whenExceptionCaught, ctx, cf.cause());
                    }
                });
                super.write(ctx, msg, writePromise);
            }

            static ChannelFutureListener failureListener(ChannelHandlerContext ctx, ChannelExceptionAction whenExceptionCaught)
            {
                return cf -> {
                    if (cf.cause() != null) {
                        log.error(cf.cause().getMessage());
                        invokeAction(whenExceptionCaught, ctx, cf.cause());
                    }
                };
            }
        }
    }
}
