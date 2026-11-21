package org.fz.nettyx.template.tcp.server;

import io.netty.bootstrap.ServerBootstrap;
import io.netty.channel.Channel;
import io.netty.channel.ChannelFuture;
import io.netty.channel.ChannelInitializer;
import io.netty.channel.EventLoopGroup;
import io.netty.channel.MultiThreadIoEventLoopGroup;
import io.netty.channel.nio.NioIoHandler;
import io.netty.channel.socket.ServerSocketChannel;
import io.netty.channel.socket.nio.NioServerSocketChannel;
import io.netty.util.internal.logging.InternalLogger;
import io.netty.util.internal.logging.InternalLoggerFactory;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.experimental.FieldDefaults;

import java.net.InetSocketAddress;
import java.net.SocketAddress;

/**
 * Basic TCP server template.
 *
 * @param <C> the child channel type accepted by the initializer. For the default NIO transport,
 *            use {@link io.netty.channel.socket.nio.NioSocketChannel} or one of its supertypes.
 * @author fengbinbin
 * @version 1.0
 * @since 2021/5/13 9:10
 */

@Getter
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public abstract class ServerTemplate<C extends Channel>
{
    private static final InternalLogger log = InternalLoggerFactory.getInstance(ServerTemplate.class);

    EventLoopGroup  parentEventLoopGroup;
    EventLoopGroup  childEventLoopGroup;
    ServerBootstrap serverBootstrap;

    protected ServerTemplate(int bindPort)
    {
        InetSocketAddress bindAddress = new InetSocketAddress(bindPort);
        this.childEventLoopGroup  = childEventLoopGroup();
        this.parentEventLoopGroup = parentEventLoopGroup();
        this.serverBootstrap      = newServerBootstrap(bindAddress);
    }

    protected EventLoopGroup parentEventLoopGroup()
    {
        return new MultiThreadIoEventLoopGroup(NioIoHandler.newFactory());
    }

    protected EventLoopGroup childEventLoopGroup()
    {
        return new MultiThreadIoEventLoopGroup(NioIoHandler.newFactory());
    }

    protected void doChannelConfig(ServerSocketChannel channel)
    {
        // default is nothing
    }

    public ChannelFuture bind()
    {
        ChannelFuture bindFuture = this.getServerBootstrap().clone().bind();
        log.debug("already finish bind, bind future is [{}]", bindFuture);
        return bindFuture;
    }

    protected ServerBootstrap newServerBootstrap(SocketAddress bindAddress)
    {
        return new ServerBootstrap()
                .group(parentEventLoopGroup, childEventLoopGroup)
                .localAddress(bindAddress)
                .channelFactory(() -> {
                    NioServerSocketChannel serverSocketChannel = new NioServerSocketChannel();
                    boolean                configured          = false;
                    try {
                        doChannelConfig(serverSocketChannel);
                        configured = true;
                        return serverSocketChannel;
                    }
                    finally {
                        if (!configured) serverSocketChannel.unsafe().closeForcibly();
                    }
                })
                .childHandler(childChannelInitializer());
    }

    protected abstract ChannelInitializer<C> childChannelInitializer();

    protected void shutdownGracefully()
    {
        childEventLoopGroup.shutdownGracefully();
        parentEventLoopGroup.shutdownGracefully();
    }

    protected void syncShutdownGracefully() throws InterruptedException
    {
        childEventLoopGroup.shutdownGracefully().sync();
        parentEventLoopGroup.shutdownGracefully().sync();
        log.debug("has already successfully shutdown, child-event-loop-group is [{}], parent-event-loop-group is [{}]", childEventLoopGroup, parentEventLoopGroup);
    }

}
