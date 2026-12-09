package org.fz.nettyx.template.tcp.client;

import io.netty.bootstrap.Bootstrap;
import io.netty.bootstrap.ServerBootstrap;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.channel.Channel;
import io.netty.channel.ChannelFuture;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInboundHandlerAdapter;
import io.netty.channel.ChannelInitializer;
import io.netty.channel.ChannelOutboundHandlerAdapter;
import io.netty.channel.ChannelPromise;
import io.netty.channel.EventLoopGroup;
import io.netty.channel.MultiThreadIoEventLoopGroup;
import io.netty.channel.nio.NioIoHandler;
import io.netty.channel.socket.SocketChannel;
import io.netty.channel.socket.SocketChannelConfig;
import io.netty.channel.socket.nio.NioServerSocketChannel;
import io.netty.channel.socket.nio.NioSocketChannel;
import io.netty.util.ReferenceCountUtil;
import lombok.AccessLevel;
import lombok.experimental.FieldDefaults;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.net.InetSocketAddress;
import java.net.ConnectException;
import java.net.ServerSocket;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

/**
 * Checks TCP detection requests, retries, interruption, and connection failure propagation.
 *
 * @author fengbinbin
 * @version 1.0
 * @since 2026-08-02
 */
@FieldDefaults(level = AccessLevel.PRIVATE)
public class RemoteDetectorTest {

    final EventLoopGroup bossGroup = new MultiThreadIoEventLoopGroup(1, NioIoHandler.newFactory());
    final EventLoopGroup workerGroup = new MultiThreadIoEventLoopGroup(1, NioIoHandler.newFactory());

    private Channel serverChannel;
    private CountDownLatch received;
    private volatile boolean echoProbe;

    @Before
    public void startServer() {
        received = new CountDownLatch(1);
        serverChannel = new ServerBootstrap()
                .group(bossGroup, workerGroup)
                .channel(NioServerSocketChannel.class)
                .childHandler(new ChannelInitializer<SocketChannel>() {
                    @Override
                    protected void initChannel(SocketChannel channel) {
                        channel.pipeline().addLast(new ChannelInboundHandlerAdapter() {
                            @Override
                            public void channelRead(ChannelHandlerContext ctx, Object msg) {
                                if (echoProbe) ctx.writeAndFlush(msg);
                                else ReferenceCountUtil.release(msg);
                                received.countDown();
                            }
                        });
                    }
                })
                .bind("127.0.0.1", 0)
                .syncUninterruptibly()
                .channel();
    }

    @After
    public void stopServer() {
        if (serverChannel != null) serverChannel.close().syncUninterruptibly();
        workerGroup.shutdownGracefully(0, 0, TimeUnit.MILLISECONDS).syncUninterruptibly();
        bossGroup.shutdownGracefully(0, 0, TimeUnit.MILLISECONDS).syncUninterruptibly();
    }

    @Test
    public void connectControlsAutomaticChannelStorage() throws Exception {
        TestDetector detector = newDetector();
        Channel detached = null;
        try {
            Channel stored = detector.connect(true).sync().channel();
            stored.eventLoop().submit(() -> {}).sync();
            assertSame(stored, detector.getChannel());

            detached = detector.connect(false).sync().channel();
            detached.eventLoop().submit(() -> {}).sync();
            assertNotSame(stored, detached);
            assertSame(stored, detector.getChannel());
            assertTrue(stored.isActive());

            Channel replacement = detector.connect(true).sync().channel();
            replacement.eventLoop().submit(() -> {}).sync();
            assertSame(replacement, detector.getChannel());
            assertTrue(stored.closeFuture().await(1, TimeUnit.SECONDS));
        }
        finally {
            if (detached != null) detached.close().syncUninterruptibly();
            detector.shutdown();
        }
    }

    @Test
    public void doDetectUsesConnectOverrideWithoutAutomaticStorage() throws Exception {
        AtomicInteger connections = new AtomicInteger();
        TestDetector detector = new TestDetector((InetSocketAddress) serverChannel.localAddress()) {
            @Override
            public ChannelFuture connect(boolean storeChannel) {
                assertFalse(storeChannel);
                connections.incrementAndGet();
                return super.connect(storeChannel);
            }
        };
        detector.setDetectRetryTimes(1);
        detector.setWaitResponseMillis(0);

        try {
            assertFalse(detector.doDetect());
            Channel first = detector.getChannel();
            assertTrue(first.closeFuture().isDone());

            assertFalse(detector.doDetect());
            assertNotSame(first, detector.getChannel());
            assertTrue(detector.getChannel().closeFuture().isDone());
            assertEquals(2, connections.get());
        }
        finally {
            detector.shutdown();
        }
    }

    @Test
    public void doDetectReturnsTrueAfterReceivingValidResponse() throws Exception {
        echoProbe = true;
        TestDetector detector = new TestDetector((InetSocketAddress) serverChannel.localAddress()) {
            @Override
            public boolean checkResponse(ByteBuf response) {
                return response.readableBytes() == 1 && response.readByte() == 1;
            }
        };
        detector.setDetectRetryTimes(1);
        detector.setWaitResponseMillis(1_000);

        try {
            assertTrue(detector.doDetect());
            assertTrue(detector.getChannel().closeFuture().isDone());
            assertTrue("detect message was not received", received.await(1, TimeUnit.SECONDS));
            assertEquals(1, detector.trySendCount.get());
        }
        finally {
            detector.shutdown();
        }
    }

    @Test
    public void retryCreatesDetectMessageForEveryAttempt() throws Exception {
        TestDetector detector = newDetector();
        detector.setDetectRetryTimes(3);
        detector.setWaitResponseMillis(1);

        try {
            assertFalse(detector.doDetect());
            assertTrue(detector.getChannel().closeFuture().isDone());
            assertEquals(3, detector.detectMessageCount());
        }
        finally {
            detector.shutdown();
        }
    }

    @Test
    public void retriesUseAndTransferOneBufferPerAttempt() throws Exception {
        TestDetector detector = newDetector();
        List<ByteBuf> probes = new ArrayList<>();
        try {
            Channel connected = detector.connect(true).sync().channel();
            connected.eventLoop().submit(() -> {}).sync();
            detector.trySend(() -> {
                ByteBuf probe = Unpooled.buffer(1).writeByte(1);
                probes.add(probe);
                return probe;
            }, 2, 0);
            assertTrue("detect message was not received", received.await(1, TimeUnit.SECONDS));
            assertEquals(2, probes.size());
            assertNotSame(probes.get(0), probes.get(1));
            assertEquals(0, probes.get(0).refCnt());
            assertEquals(0, probes.get(1).refCnt());
        }
        finally {
            detector.shutdown();
            probes.stream().filter(probe -> probe.refCnt() > 0).forEach(ByteBuf::release);
        }
    }

    @Test
    public void interruptIsPropagatedAndRestored() throws Exception {
        TestDetector detector = newDetector();
        detector.setDetectRetryTimes(3);
        detector.setWaitResponseMillis(30_000);
        AtomicReference<Throwable> failure = new AtomicReference<>();
        AtomicBoolean interrupted = new AtomicBoolean();
        Thread detectThread = new Thread(() -> {
            try {
                detector.doDetect();
            }
            catch (Throwable error) {
                failure.set(error);
                interrupted.set(Thread.currentThread().isInterrupted());
            }
        });

        try {
            detectThread.start();
            assertTrue("detect message was not received", received.await(1, TimeUnit.SECONDS));
            detectThread.interrupt();
            detectThread.join(2_000);

            assertFalse("detect thread did not stop", detectThread.isAlive());
            assertTrue(failure.get() instanceof InterruptedException);
            assertTrue("interrupt state was not restored", interrupted.get());
            assertTrue(detector.getChannel().closeFuture().isDone());
        }
        finally {
            if (detectThread.isAlive()) detectThread.interrupt();
            detector.shutdown();
        }
    }

    @Test(timeout = 10_000)
    public void interruptedConnectionCompletingLateDoesNotReplaceNextDetection() throws Exception {
        AtomicReference<ChannelPromise> delayedFirst = new AtomicReference<>();
        TestDetector detector = new TestDetector((InetSocketAddress) serverChannel.localAddress()) {
            @Override
            protected Bootstrap newBootstrap(InetSocketAddress address) {
                Bootstrap actual = super.newBootstrap(address);
                return new Bootstrap() {
                    @Override public Bootstrap clone() { return this; }

                    @Override
                    public ChannelFuture connect() {
                        ChannelFuture connected = actual.clone().connect().syncUninterruptibly();
                        if (delayedFirst.get() != null) return connected;

                        ChannelPromise delayed = connected.channel().newPromise();
                        delayedFirst.set(delayed);
                        Thread.currentThread().interrupt();
                        return delayed;
                    }
                };
            }

            @Override
            public void trySend(Supplier<? extends ByteBuf> supplier, int retries, int timeout) throws InterruptedException {
                Channel current = getChannel();
                Channel first = delayedFirst.get().setSuccess().channel();
                assertTrue(first.closeFuture().await(2, TimeUnit.SECONDS));
                assertSame(current, getChannel());
                assertTrue(current.isActive());
                super.trySend(supplier, retries, timeout);
            }
        };
        detector.setDetectRetryTimes(1);
        detector.setWaitResponseMillis(0);

        try {
            assertThrows(InterruptedException.class, detector::doDetect);
            assertTrue(Thread.interrupted());
            assertFalse(detector.doDetect());
            assertTrue(received.await(1, TimeUnit.SECONDS));
        } finally {
            Thread.interrupted();
            if (delayedFirst.get() != null) delayedFirst.get().trySuccess();
            detector.shutdown();
        }
    }

    @Test(timeout = 10_000)
    public void doDetectWaitsForChannelCloseBeforeNextDetection() throws Exception {
        AtomicReference<Channel> first = new AtomicReference<>();
        CountDownLatch closeRequested = new CountDownLatch(1);
        CompletableFuture<Void> closeFirst = new CompletableFuture<>();
        AtomicBoolean lateResponseChecked = new AtomicBoolean();
        TestDetector detector = new TestDetector((InetSocketAddress) serverChannel.localAddress()) {
            @Override
            public void initDetectChannel(NioSocketChannel channel) {
                if (first.compareAndSet(null, channel)) {
                    channel.pipeline().addLast(new ChannelOutboundHandlerAdapter() {
                        @Override
                        public void close(ChannelHandlerContext ctx, ChannelPromise promise) {
                            closeFirst.thenRun(() -> ctx.close(promise));
                            closeRequested.countDown();
                        }
                    });
                }
            }

            @Override
            public boolean checkResponse(ByteBuf response) {
                lateResponseChecked.set(response.readableBytes() == 1 && response.readByte() == 1);
                return lateResponseChecked.get();
            }
        };
        detector.setDetectRetryTimes(1);
        detector.setWaitResponseMillis(0);

        FutureTask<Boolean> firstDetection = new FutureTask<>(detector::doDetect);
        try {
            new Thread(firstDetection).start();
            assertTrue(closeRequested.await(2, TimeUnit.SECONDS));
            assertThrows(TimeoutException.class, () -> firstDetection.get(100, TimeUnit.MILLISECONDS));

            Channel previous = first.get();
            previous.eventLoop().submit(() ->
                    previous.pipeline().fireChannelRead(Unpooled.wrappedBuffer(new byte[]{ 1 }))).sync();
            assertTrue(lateResponseChecked.get());
            closeFirst.complete(null);
            assertFalse(firstDetection.get(2, TimeUnit.SECONDS));
            assertTrue(previous.closeFuture().isDone());

            assertFalse(detector.doDetect());
            assertNotSame(previous, detector.getChannel());
            assertTrue(detector.getChannel().closeFuture().isDone());
        }
        finally {
            closeFirst.complete(null);
            firstDetection.cancel(true);
            detector.shutdown();
        }
    }

    @Test
    public void connectFailureKeepsOriginalCause() throws Exception {
        InetSocketAddress unavailableAddress;
        try (ServerSocket socket = new ServerSocket(0)) {
            unavailableAddress = new InetSocketAddress("127.0.0.1", socket.getLocalPort());
        }
        TestDetector detector = new TestDetector(unavailableAddress);

        try {
            ConnectException error = assertThrows(ConnectException.class, detector::doDetect);
            assertNotNull(error.getCause());
        }
        finally {
            detector.shutdown();
        }
    }

    @Test
    public void channelConfigurationFailureKeepsOriginalCause() {
        IllegalStateException failure = new IllegalStateException("simulated channel configuration failure");
        TestDetector detector = new TestDetector((InetSocketAddress) serverChannel.localAddress()) {
            @Override
            protected void doChannelConfig(SocketChannelConfig config) {
                throw failure;
            }
        };

        try {
            ConnectException error = assertThrows(ConnectException.class, detector::doDetect);
            assertSame(failure, error.getCause());
        }
        finally {
            detector.shutdown();
        }
    }

    private TestDetector newDetector() {
        return new TestDetector((InetSocketAddress) serverChannel.localAddress());
    }

    /**
     * Creates a fresh probe buffer per attempt and records how many probes the detector creates.
     *
     * @author fengbinbin
     * @version 1.0
     * @since 2026-08-02
     */
    @FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
    private static class TestDetector extends RemoteDetector<ByteBuf> {

        AtomicInteger detectMessageCount = new AtomicInteger();
        AtomicInteger trySendCount = new AtomicInteger();

        private TestDetector(InetSocketAddress address) {
            super(address);
        }

        @Override
        public boolean checkResponse(ByteBuf response) {
            return false;
        }

        @Override
        public void initDetectChannel(NioSocketChannel channel) {
            // Tests that need custom handlers override this hook.
        }

        @Override
        public void trySend(Supplier<? extends ByteBuf> supplier, int retries, int timeout) throws InterruptedException {
            trySendCount.incrementAndGet();
            super.trySend(supplier, retries, timeout);
        }

        @Override
        public ByteBuf getDetectMessage() {
            detectMessageCount.incrementAndGet();
            return Unpooled.wrappedBuffer(new byte[]{ 1 });
        }

        private int detectMessageCount() {
            return detectMessageCount.get();
        }

        private void shutdown() {
            getEventLoopGroup().shutdownGracefully(0, 0, TimeUnit.MILLISECONDS).syncUninterruptibly();
        }
    }
}
