package org.fz.nettyx.template.tcp.client;


import io.netty.channel.*;
import io.netty.channel.socket.nio.NioSocketChannel;
import io.netty.util.AttributeKey;
import io.netty.util.concurrent.BlockingOperationException;
import io.netty.util.concurrent.EventExecutor;
import io.netty.util.internal.logging.InternalLogger;
import io.netty.util.internal.logging.InternalLoggerFactory;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.Setter;
import lombok.experimental.FieldDefaults;

import java.net.ConnectException;
import java.net.InetSocketAddress;
import java.util.function.Supplier;

/**
 * It is used to detect whether it is the target server
 *
 * @author fengbinbin
 * @version 1.0
 * @since 2/17/2023
 */

@Getter
@Setter
@SuppressWarnings("all")
@FieldDefaults(level = AccessLevel.PRIVATE)
public abstract class RemoteDetector<M> extends SingleChannelClientTemplate {

    private static final int            DEFAULT_DETECT_RETRY_TIMES   = 3;
    private static final int            DEFAULT_WAIT_RESPONSE_MILLIS = 1000;
    private static final InternalLogger log                          = InternalLoggerFactory.getInstance(RemoteDetector.class);

    private static final AttributeKey<Boolean> detectState =
            AttributeKey.valueOf(RemoteDetector.class, "detectState");

    int detectRetryTimes   = DEFAULT_DETECT_RETRY_TIMES;
    int waitResponseMillis = DEFAULT_WAIT_RESPONSE_MILLIS;

    protected RemoteDetector(InetSocketAddress address)
    {
        super(address);
    }

    @Override
    protected ChannelInitializer<NioSocketChannel> channelInitializer()
    {
        return new ChannelInitializer<NioSocketChannel>() {
            @Override
            protected void initChannel(NioSocketChannel channel) {
                initDetectChannel(channel);

                channel.pipeline()
                       .addLast(new SimpleChannelInboundHandler<M>() {
                           @Override
                           protected void channelRead0(ChannelHandlerContext ctx, M msg) {
                               if (!hasResponse(ctx.channel()) && checkResponse(msg)) {
                                   ctx.channel().attr(detectState).set(true);
                               }
                           }
                       });
            }
        };
    }

    /**
     * Detects the remote service on a new channel and waits for that channel to close.
     * Call this method outside the detector's event loops.
     *
     * @return if is the correct server
     * @throws InterruptedException
     */
    public boolean doDetect() throws InterruptedException, ConnectException
    {
        ChannelFuture future = null;
        try {
            for (EventExecutor executor : getEventLoopGroup()) {
                if (executor.inEventLoop()) throw new BlockingOperationException("doDetect on the detector event loop");
            }
            future = this.connect(false);

            this.storeChannel(future.sync());

            this.trySend(this::getDetectMessage, this.detectRetryTimes, this.waitResponseMillis);

            return hasResponse(future.channel());
        }
        catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw interrupted;
        }
        catch (Exception connectException) {
            ConnectException error = new ConnectException(
                    "can not connect to address [" + this.getRemoteAddress() + "]: " + connectException.getMessage());
            error.initCause(connectException);
            throw error;
        }
        finally {
            if (future != null) closeDetectChannel(future.channel());
        }
    }

    private static void closeDetectChannel(Channel channel)
    {
        if (channel.isOpen()) {
            ChannelFuture close = channel.close().awaitUninterruptibly();
            if (!channel.closeFuture().isDone()) {
                // The pipeline can finish the close request without closing the transport.
                channel.eventLoop().execute(() -> channel.unsafe().close(channel.voidPromise()));
                channel.closeFuture().awaitUninterruptibly();
            }
            if (!close.isSuccess()) log.warn("probe channel close handler failed", close.cause());
        } else if (channel.isRegistered()) {
            channel.closeFuture().awaitUninterruptibly();
        }
    }

    /**
     * Sends a newly supplied detect message for each attempt.
     * The supplier must return a message whose ownership can be transferred to the channel on
     * every call. In particular, it must return a new reference-counted message for each attempt.
     */
    protected void trySend(
            Supplier<? extends M> detectMsgSupplier,
            int                   retryTimes,
            int                   waitResponseMillis) throws InterruptedException
    {
        if (waitResponseMillis < 0) throw new IllegalArgumentException("waitResponseMillis must not be negative");

        Channel channel;
        do {
            M detectMsg = detectMsgSupplier.get();
            if (detectMsg == null) throw new IllegalArgumentException("detectMsgSupplier returned null");
            try {
                ChannelPromise promise = this.writeAndFlush(detectMsg).await();
                channel = promise.channel();

                if (promise.isSuccess()) log.info("success send detect message [{}]", detectMsg);
                else                     log.info("something wrong when sending detect message [{}]", detectMsg);
            } finally {
                retryTimes--;
                log.info("re-send-times left: [{}]", retryTimes);
            }
            if (!hasResponse(channel)) Thread.sleep(waitResponseMillis);
        } while (retryTimes > 0 && !hasResponse(channel));
    }

    private static boolean hasResponse(Channel channel)
    {
        return Boolean.TRUE.equals(channel.attr(detectState).get());
    }

    /**
     * check if the response is valid
     */
    public abstract boolean checkResponse(M response);

    /**
     * protocol channel handlers
     */
    public abstract void initDetectChannel(NioSocketChannel channel);

    /**
     * the message use to detect the server, please choose the message that server response immediately
     */
    public abstract M getDetectMessage();
}
