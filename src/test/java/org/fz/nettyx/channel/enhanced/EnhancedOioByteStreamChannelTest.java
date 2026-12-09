package org.fz.nettyx.channel.enhanced;

import io.netty.buffer.ByteBuf;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInboundHandlerAdapter;
import io.netty.channel.ChannelConfig;
import io.netty.channel.DefaultChannelConfig;
import io.netty.channel.SimpleChannelInboundHandler;
import io.netty.channel.oio.OioEventLoopGroup;
import lombok.AccessLevel;
import lombok.experimental.FieldDefaults;
import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.InetSocketAddress;
import java.net.SocketAddress;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.Assert.*;

/**
 * Verifies a read failure closes and deregisters a stream channel.
 *
 * @author fengbinbin
 * @version 1.0
 * @since 2026-11-14
 */
@SuppressWarnings("deprecation")
public class EnhancedOioByteStreamChannelTest
{
    @Test(timeout = 10_000)
    public void readFailureCompletesCloseAndDeregistration() throws Exception
    {
        OioEventLoopGroup group = new OioEventLoopGroup(1);
        TestStreamChannel channel = new TestStreamChannel(new InputStream() {
            @Override public int available() { return 1; }
            @Override public int read() throws IOException { throw new IOException("probe read failure"); }
        });
        AtomicInteger inactiveEvents = new AtomicInteger();
        AtomicInteger unregisteredEvents = new AtomicInteger();
        CountDownLatch unregistered = new CountDownLatch(1);
        channel.pipeline().addLast(new ChannelInboundHandlerAdapter() {
            @Override
            public void channelInactive(ChannelHandlerContext ctx) throws Exception
            {
                inactiveEvents.incrementAndGet();
                super.channelInactive(ctx);
            }

            @Override
            public void channelUnregistered(ChannelHandlerContext ctx) throws Exception
            {
                unregisteredEvents.incrementAndGet();
                unregistered.countDown();
                super.channelUnregistered(ctx);
            }
        });

        try {
            group.register(channel).sync();
            channel.read();
            assertTrue(unregistered.await(5, TimeUnit.SECONDS));

            assertFalse(channel.isOpen());
            assertTrue(channel.closeFuture().isDone());
            assertFalse(channel.isRegistered());
            assertEquals(1, inactiveEvents.get());
            assertEquals(1, unregisteredEvents.get());
        }
        finally {
            shutdown(channel, group);
        }
    }

    @Test(timeout = 10_000)
    public void idlePollsAreBoundedAndResumeWhenDataArrives() throws Exception {
        AtomicInteger polls = new AtomicInteger();
        AtomicInteger received = new AtomicInteger(-1);
        TestStreamChannel channel = new TestStreamChannel(new ByteArrayInputStream(new byte[]{42})) {
            private long idleSince;

            @Override protected int available() {
                long now = System.nanoTime();
                if (idleSince == 0) idleSince = now;
                if (now - idleSince < TimeUnit.MILLISECONDS.toNanos(100)) {
                    polls.incrementAndGet();
                    return 0;
                }
                return super.available() > 0 ? 1 : -1;
            }
        };
        channel.pipeline().addLast(new SimpleChannelInboundHandler<ByteBuf>() {
            @Override protected void channelRead0(ChannelHandlerContext ctx, ByteBuf msg) {
                received.set(msg.readUnsignedByte());
            }
        });
        OioEventLoopGroup group = new OioEventLoopGroup(1);
        try {
            group.register(channel).sync();
            channel.config().setAutoRead(true);
            assertTrue("driver disconnect must close the channel", channel.closeFuture().await(3, TimeUnit.SECONDS));
            assertEquals(42, received.get());
            assertTrue("idle polls: " + polls, polls.get() > 0 && polls.get() <= 25);
        } finally {
            shutdown(channel, group);
        }
    }

    private static void shutdown(TestStreamChannel channel, OioEventLoopGroup group) throws InterruptedException {
        channel.close().await(5, TimeUnit.SECONDS);
        // A closing OIO channel moves its loop between the group's active and idle collections.
        channel.eventLoop().shutdownGracefully(0, 0, TimeUnit.MILLISECONDS).sync();
        group.shutdownGracefully(0, 0, TimeUnit.MILLISECONDS).sync();
    }

    @FieldDefaults(level = AccessLevel.PRIVATE)
    private static class TestStreamChannel extends EnhancedOioByteStreamChannel
    {
        final ChannelConfig config = new DefaultChannelConfig(this).setAutoRead(false);
        private volatile boolean open = true;

        private TestStreamChannel(InputStream input)
        {
            activate(input, new ByteArrayOutputStream());
        }

        @Override public ChannelConfig config() { return config; }
        @Override public boolean isOpen() { return open; }
        @Override protected boolean isInputShutdown() { return !open; }
        @Override
        protected void doBind(SocketAddress local) {
            // The in-memory stream does not need a local socket.
        }

        @Override
        protected void doConnect(SocketAddress remote, SocketAddress local) {
            // The constructor already activates the in-memory stream.
        }

        @Override protected SocketAddress localAddress0() { return new InetSocketAddress(0); }
        @Override protected SocketAddress remoteAddress0() { return new InetSocketAddress(1); }

        @Override
        protected void doClose() throws Exception
        {
            open = false;
            super.doClose();
        }
    }
}
