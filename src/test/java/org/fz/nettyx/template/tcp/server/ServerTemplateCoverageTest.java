package org.fz.nettyx.template.tcp.server;

import io.netty.channel.ChannelFuture;
import io.netty.channel.ChannelInitializer;
import io.netty.channel.EventLoopGroup;
import io.netty.channel.MultiThreadIoEventLoopGroup;
import io.netty.channel.nio.NioIoHandler;
import io.netty.channel.socket.ServerSocketChannel;
import io.netty.channel.socket.nio.NioSocketChannel;
import org.junit.Test;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

/**
 * Checks TCP server binding, event loop shutdown, and cleanup after configuration failure.
 *
 * @author fengbinbin
 * @version 1.0
 * @since 2026-09-14
 */
public class ServerTemplateCoverageTest {

    @Test
    public void rejectsInvalidPortsBeforeCreatingEventLoops()
    {
        for (int port : new int[]{-1, 65_536}) {
            assertThrows(IllegalArgumentException.class, () -> new ServerTemplate<NioSocketChannel>(port) {
                @Override
                protected EventLoopGroup childEventLoopGroup() {
                    throw new AssertionError("child event loop allocated for an invalid port");
                }

                @Override
                protected EventLoopGroup parentEventLoopGroup() {
                    throw new AssertionError("parent event loop allocated for an invalid port");
                }

                @Override
                protected ChannelInitializer<NioSocketChannel> childChannelInitializer() {
                    throw new AssertionError("child initializer requested for an invalid port");
                }
            });
        }
    }

    @Test
    public void bindsAndShutsDownUsingConfiguredEventLoops() throws Exception {
        TestServer server = new TestServer(0);
        try {
            assertNotNull(server.getParentEventLoopGroup());
            assertNotNull(server.getChildEventLoopGroup());
            ChannelFuture bound = server.bind().sync();
            assertTrue(bound.isSuccess());
            assertTrue(bound.channel().isOpen());
            bound.channel().close().sync();
            server.syncShutdownGracefully();
        }
        finally {
            server.shutdownGracefully();
        }
    }

    @Test
    public void failedServerChannelConfigurationClosesCreatedChannel() throws Exception
    {
        FailingServer server = new FailingServer();
        try {
            ChannelFuture bind = server.bind().await();
            assertFalse(bind.isSuccess());
            assertFalse(server.created.isOpen());
        }
        finally {
            server.shutdownGracefully();
        }
    }

    /**
     * Supplies an inert child channel initializer and exposes shutdown for server template tests.
     *
     * @author fengbinbin
     * @version 1.0
     * @since 2026-09-14
     */
    private static final class TestServer extends ServerTemplate<NioSocketChannel> {
        private TestServer(int port) {
            super(port);
        }

        @Override
        protected ChannelInitializer<NioSocketChannel> childChannelInitializer() {
            return new ChannelInitializer<>() {
                @Override
                protected void initChannel(NioSocketChannel channel) {
                    // The test binds the server without connecting a client.
                }
            };
        }

        @Override
        public void syncShutdownGracefully() throws InterruptedException {
            super.syncShutdownGracefully();
        }

        @Override
        public void shutdownGracefully() {
            super.shutdownGracefully();
        }
    }

    /**
     * Throws during server channel configuration so tests can verify channel cleanup.
     *
     * @author fengbinbin
     * @version 1.0
     * @since 2026-11-14
     */
    private static final class FailingServer extends ServerTemplate<NioSocketChannel>
    {
        private volatile ServerSocketChannel created;

        private FailingServer()
        {
            super(0);
        }

        @Override protected EventLoopGroup parentEventLoopGroup() { return new MultiThreadIoEventLoopGroup(1, NioIoHandler.newFactory()); }
        @Override protected EventLoopGroup childEventLoopGroup() { return new MultiThreadIoEventLoopGroup(1, NioIoHandler.newFactory()); }
        @Override protected ChannelInitializer<NioSocketChannel> childChannelInitializer() {
            return new ChannelInitializer<>() {
                @Override
                protected void initChannel(NioSocketChannel channel) {
                    // Server channel configuration fails before a client can connect.
                }
            };
        }
        @Override protected void doChannelConfig(ServerSocketChannel channel) {
            created = channel;
            throw new IllegalStateException("config failed");
        }

        @Override
        public void shutdownGracefully() { super.shutdownGracefully(); }
    }
}
