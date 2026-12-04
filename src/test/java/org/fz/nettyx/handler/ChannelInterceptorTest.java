package org.fz.nettyx.handler;

import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInboundHandlerAdapter;
import io.netty.channel.ChannelOutboundHandlerAdapter;
import io.netty.channel.ChannelPipeline;
import io.netty.channel.ChannelPromise;
import io.netty.channel.embedded.EmbeddedChannel;
import org.junit.Test;

import java.net.InetSocketAddress;
import java.net.SocketAddress;
import java.util.ArrayList;
import java.util.List;

import static org.junit.Assert.*;

/**
 * Verifies interceptor forwarding, bypass and reset behavior, and lookup in a channel pipeline.
 *
 * @author fengbinbin
 * @version 1.0
 * @since 2026-07-11
 */
public class ChannelInterceptorTest {

    @Test
    public void defaultInboundAndOutboundInterceptorsPassMessagesThrough() {
        ChannelInterceptor.InboundInterceptor<Object> inbound =
                new ChannelInterceptor.InboundInterceptor<>();
        ChannelInterceptor.OutboundInterceptor outbound =
                new ChannelInterceptor.OutboundInterceptor();
        EmbeddedChannel channel = new EmbeddedChannel(inbound, outbound);

        assertTrue(channel.writeInbound("inbound"));
        assertEquals("inbound", channel.readInbound());
        assertTrue(channel.writeOutbound("outbound"));
        assertEquals("outbound", channel.readOutbound());

        channel.pipeline().fireUserEventTriggered("event");
        channel.pipeline().fireChannelReadComplete();
        channel.pipeline().fireChannelWritabilityChanged();
        channel.flushOutbound();
        channel.finishAndReleaseAll();
    }

    @Test
    public void freeBypassesOverriddenInboundInterceptionAndResetRestoresIt() {
        BlockingInbound interceptor = new BlockingInbound();
        EmbeddedChannel channel = new EmbeddedChannel(interceptor);

        assertFalse(channel.writeInbound("blocked"));
        assertEquals(1, interceptor.interceptedReads);

        interceptor.free();
        assertTrue(interceptor.isFreed());
        assertFalse(interceptor.isNotFreed());
        assertTrue(channel.writeInbound("forwarded"));
        assertEquals("forwarded", channel.readInbound());
        assertEquals(1, interceptor.interceptedReads);

        interceptor.reset();
        assertFalse(channel.writeInbound("blocked-again"));
        assertEquals(2, interceptor.interceptedReads);
        channel.finishAndReleaseAll();
    }

    @Test
    public void lookupAndBulkStateOperationsWorkAcrossPipeline() {
        ChannelInterceptor.InboundInterceptor<Object> inbound =
                new ChannelInterceptor.InboundInterceptor<>();
        ChannelInterceptor.OutboundInterceptor outbound =
                new ChannelInterceptor.OutboundInterceptor();
        EmbeddedChannel channel = new EmbeddedChannel(new ChannelInboundHandlerAdapter());
        channel.pipeline().addFirst("outbound-interceptor", outbound);
        channel.pipeline().addFirst("inbound-interceptor", inbound);
        ChannelHandlerContext context = channel.pipeline().context("inbound-interceptor");

        assertSame(inbound, ChannelInterceptor.getInterceptor(channel.pipeline(), "INBOUND-INTERCEPTOR"));
        assertSame(inbound, ChannelInterceptor.getInterceptor(channel.pipeline(),
                                                               ChannelInterceptor.InboundInterceptor.class));
        assertNull(ChannelInterceptor.getInterceptor(channel.pipeline(), "missing"));

        List<ChannelInterceptor> fromChannel = ChannelInterceptor.getInterceptors(channel);
        List<ChannelInterceptor> fromContext = ChannelInterceptor.getInterceptors(context);
        assertEquals(2, fromChannel.size());
        assertEquals(2, fromContext.size());

        ChannelInterceptor.free(channel, "inbound-interceptor");
        ChannelInterceptor.free(context, ChannelInterceptor.OutboundInterceptor.class);
        assertTrue(inbound.isFreed());
        assertTrue(outbound.isFreed());

        ChannelInterceptor.reset(channel, ChannelInterceptor.InboundInterceptor.class);
        ChannelInterceptor.reset(context, "outbound-interceptor");
        assertTrue(inbound.isNotFreed());
        assertTrue(outbound.isNotFreed());

        ChannelInterceptor.freeAll(channel);
        assertTrue(inbound.isFreed());
        assertTrue(outbound.isFreed());
        ChannelInterceptor.resetAll(context);
        assertTrue(inbound.isNotFreed());
        assertTrue(outbound.isNotFreed());
        channel.finishAndReleaseAll();
    }

    @Test
    public void allInboundStateAndForwardingHelpersAreExecutable() {
        ExposedInbound interceptor = new ExposedInbound();
        EmbeddedChannel channel = new EmbeddedChannel(interceptor, new ExceptionSink());
        ChannelHandlerContext ctx = channel.pipeline().context(interceptor);

        interceptor.exercise(ctx);

        assertTrue(interceptor.isNotFreed());
        assertEquals("free-read", channel.readInbound());
        assertEquals("reset-read", channel.readInbound());
        channel.finishAndReleaseAll();
    }

    @Test
    public void allOutboundStateAndForwardingHelpersAreExecutable() {
        CapturingOutbound capture = new CapturingOutbound();
        ExposedOutbound interceptor = new ExposedOutbound();
        EmbeddedChannel channel = EmbeddedChannel.builder().hasDisconnect(true).handlers(capture, interceptor).build();
        try {
            ChannelHandlerContext ctx = channel.pipeline().context(interceptor);
            int initialCalls = capture.operations.size();

            interceptor.exercise(ctx);

            assertTrue(interceptor.isNotFreed());
            assertEquals(List.of("bind", "bind", "connect", "connect", "disconnect", "disconnect",
                                 "close", "close", "deregister", "deregister", "read", "read",
                                 "write", "write", "flush", "flush"),
                         capture.operations.subList(initialCalls, capture.operations.size()));
        } finally {
            channel.finishAndReleaseAll();
        }
    }

    @Test
    public void staticOperationsCoverEveryOverloadAndMissingTargets() {
        ChannelInterceptor.InboundInterceptor<Object> inbound = new ChannelInterceptor.InboundInterceptor<>();
        ChannelInterceptor.OutboundInterceptor outbound = new ChannelInterceptor.OutboundInterceptor();
        EmbeddedChannel channel = new EmbeddedChannel();
        channel.pipeline().addLast("plain", new ChannelInboundHandlerAdapter());
        channel.pipeline().addLast("inbound", inbound);
        channel.pipeline().addLast("outbound", outbound);
        ChannelHandlerContext context = channel.pipeline().context("inbound");

        ChannelPipeline pipeline = channel.pipeline();
        assertNull(ChannelInterceptor.getInterceptor(pipeline, "plain"));
        assertNull(ChannelInterceptor.getInterceptor(pipeline, BlockingInbound.class));
        assertThrows(RuntimeException.class, () -> ChannelInterceptor.getInterceptor(pipeline, String.class));

        ChannelInterceptor.free(channel, ChannelInterceptor.InboundInterceptor.class);
        ChannelInterceptor.free(context, "outbound");
        ChannelInterceptor.free(channel.pipeline(), "missing");
        ChannelInterceptor.free(channel.pipeline(), BlockingInbound.class);
        assertTrue(inbound.isFreed());
        assertTrue(outbound.isFreed());

        ChannelInterceptor.reset(context, ChannelInterceptor.InboundInterceptor.class);
        ChannelInterceptor.reset(channel, "outbound");
        ChannelInterceptor.reset(channel.pipeline(), "missing");
        ChannelInterceptor.reset(channel.pipeline(), BlockingInbound.class);
        assertTrue(inbound.isNotFreed());
        assertTrue(outbound.isNotFreed());

        ChannelInterceptor.freeAll(context);
        assertTrue(inbound.isFreed());
        assertTrue(outbound.isFreed());
        ChannelInterceptor.resetAll(channel);
        assertTrue(inbound.isNotFreed());
        assertTrue(outbound.isNotFreed());
        channel.finishAndReleaseAll();
    }

    /**
     * Counts inbound reads without forwarding the messages.
     *
     * @author fengbinbin
     * @version 1.0
     * @since 2026-07-11
     */
    private static final class BlockingInbound extends ChannelInterceptor.InboundInterceptor<Object> {
        private int interceptedReads;

        @Override
        protected void preChannelRead(ChannelHandlerContext ctx, Object msg) {
            interceptedReads++;
        }
    }

    /**
     * Exposes the protected inbound forwarding helpers for direct invocation in tests.
     *
     * @author fengbinbin
     * @version 1.0
     * @since 2026-07-29
     */
    private static final class ExposedInbound extends ChannelInterceptor.InboundInterceptor<Object> {
        void exercise(ChannelHandlerContext ctx) {
            Throwable error = new IllegalStateException("test");
            freeAndFireRegistered(ctx);
            resetAndFireRegistered(ctx);
            freeAndFireUnregistered(ctx);
            resetAndFireUnregistered(ctx);
            freeAndFireActive(ctx);
            resetAndFireActive(ctx);
            freeAndFireInactive(ctx);
            resetAndFireInactive(ctx);
            freeAndFireRead(ctx, "free-read");
            resetAndFireRead(ctx, "reset-read");
            freeAndFireReadComplete(ctx);
            resetAndFireReadComplete(ctx);
            freeAndFireUserEventTriggered(ctx, "free-event");
            resetAndFireUserEventTriggered(ctx, "reset-event");
            freeAndFireWritabilityChanged(ctx);
            resetAndFireWritabilityChanged(ctx);
            freeAndFireExceptionCaught(ctx, error);
            resetAndFireExceptionCaught(ctx, error);
        }
    }

    /**
     * Consumes exceptions propagated by the channel pipeline during tests.
     *
     * @author fengbinbin
     * @version 1.0
     * @since 2026-07-29
     */
    private static final class ExceptionSink extends ChannelInboundHandlerAdapter {
        @Override
        public void exceptionCaught(ChannelHandlerContext ctx, Throwable cause) {
            // Stop the test exceptions here so EmbeddedChannel does not rethrow them.
        }
    }

    /**
     * Exposes the protected outbound forwarding helpers for direct invocation in tests.
     *
     * @author fengbinbin
     * @version 1.0
     * @since 2026-07-29
     */
    private static final class ExposedOutbound extends ChannelInterceptor.OutboundInterceptor {
        void exercise(ChannelHandlerContext ctx) {
            SocketAddress local = new InetSocketAddress(10001);
            SocketAddress remote = new InetSocketAddress(10002);
            freeAndBind(ctx, local, ctx.newPromise());
            resetAndBind(ctx, local, ctx.newPromise());
            freeAndConnect(ctx, remote, local, ctx.newPromise());
            resetAndConnect(ctx, remote, local, ctx.newPromise());
            freeAndDisconnect(ctx, ctx.newPromise());
            resetAndDisconnect(ctx, ctx.newPromise());
            freeAndClose(ctx, ctx.newPromise());
            resetAndClose(ctx, ctx.newPromise());
            freeAndDeregister(ctx, ctx.newPromise());
            resetAndDeregister(ctx, ctx.newPromise());
            freeAndRead(ctx);
            resetAndRead(ctx);
            freeAndWrite(ctx, "free-write", ctx.newPromise());
            resetAndWrite(ctx, "reset-write", ctx.newPromise());
            freeAndFlush(ctx);
            resetAndFlush(ctx);
        }
    }

    /**
     * Records the outbound operations that reach it in the channel pipeline.
     *
     * @author fengbinbin
     * @version 1.0
     * @since 2026-07-29
     */
    private static final class CapturingOutbound extends ChannelOutboundHandlerAdapter {
        private final List<String> operations = new ArrayList<>();

        @Override
        public void bind(ChannelHandlerContext ctx, SocketAddress localAddress, ChannelPromise promise) {
            operations.add("bind");
            promise.setSuccess();
        }

        @Override
        public void connect(ChannelHandlerContext ctx, SocketAddress remoteAddress,
                            SocketAddress localAddress, ChannelPromise promise) {
            operations.add("connect");
            promise.setSuccess();
        }

        @Override
        public void disconnect(ChannelHandlerContext ctx, ChannelPromise promise) {
            operations.add("disconnect");
            promise.setSuccess();
        }

        @Override
        public void close(ChannelHandlerContext ctx, ChannelPromise promise) {
            operations.add("close");
            promise.setSuccess();
        }

        @Override
        public void deregister(ChannelHandlerContext ctx, ChannelPromise promise) {
            operations.add("deregister");
            promise.setSuccess();
        }

        @Override
        public void read(ChannelHandlerContext ctx) {
            operations.add("read");
        }

        @Override
        public void write(ChannelHandlerContext ctx, Object msg, ChannelPromise promise) {
            operations.add("write");
            promise.setSuccess();
        }

        @Override
        public void flush(ChannelHandlerContext ctx) {
            operations.add("flush");
        }
    }
}
