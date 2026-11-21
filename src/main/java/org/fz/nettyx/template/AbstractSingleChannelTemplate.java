package org.fz.nettyx.template;

import io.netty.bootstrap.Bootstrap;
import io.netty.channel.*;
import io.netty.util.internal.logging.InternalLogger;
import io.netty.util.internal.logging.InternalLoggerFactory;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.experimental.FieldDefaults;
import org.fz.nettyx.listener.ActionChannelFutureListener;
import org.fz.nettyx.util.ChannelState;

import java.net.SocketAddress;
import java.util.concurrent.atomic.AtomicReference;

import static org.fz.nettyx.util.ChannelState.CHANNEL_STATE_KEY;

/**
 * single channel template
 * @author fengbinbin
 * @version 1.0
 * @since 2024/3/1 14:44
 */

@Getter
@FieldDefaults(level = AccessLevel.PRIVATE)
@SuppressWarnings({ "unchecked", "unused" })
public abstract class AbstractSingleChannelTemplate<S extends SocketAddress, C extends Channel, F extends ChannelConfig> extends Template<C> {

    private static final InternalLogger     log     = InternalLoggerFactory.getInstance(AbstractSingleChannelTemplate.class);
    protected            Bootstrap          bootstrap;
    final                AtomicReference<C> channel = new AtomicReference<>();
    protected final      S                  remoteAddress;

    protected AbstractSingleChannelTemplate(S remoteAddress) {
        this.remoteAddress = remoteAddress;
        this.bootstrap     = this.newBootstrap(remoteAddress);
    }

    public ChannelFuture connect(boolean storeChannel)
    {
        ChannelFuture connectFuture = this.getBootstrap().clone().connect();
        if (storeChannel) {
            connectFuture.addListeners(new ActionChannelFutureListener().whenSuccess((l, cf) -> this.storeChannel(cf)));
        }

        return connectFuture;
    }

    protected void storeChannel(ChannelFuture cf)
    {
        storeChannel((C) cf.channel());
    }

    protected void storeChannel(C channel)
    {
        C previousChannel = this.channel.getAndSet(channel);
        if (previousChannel != channel && isActive(previousChannel)) previousChannel.close();
    }

    public C getChannel()
    {
        return channel.get();
    }

    public void closeChannelDirectly()
    {
        C currentChannel = channel.get();
        if (currentChannel != null) currentChannel.close();
    }

    public void closeChannelGracefully()
    {
        C currentChannel = channel.get();
        if (gracefullyCloseable(currentChannel)) currentChannel.close();
    }

    public void closeChannelGracefully(ChannelPromise promise)
    {
        C currentChannel = channel.get();
        if (gracefullyCloseable(currentChannel)) currentChannel.close(promise);
    }

    public ChannelPromise write(Object message)
    {
        return send(channel.get(), message, false, false, null, log);
    }

    public ChannelPromise writeAndFlush(Object message)
    {
        return send(channel.get(), message, true, false, null, log);
    }

    protected Bootstrap newBootstrap(S remoteAddress)
    {
        return new Bootstrap()
                .remoteAddress(remoteAddress)
                .group(getEventLoopGroup())
                .channelFactory(() -> {
                    C chl = new ReflectiveChannelFactory<>(getChannelClass()).newChannel();
                    boolean configured = false;
                    try {
                        doChannelConfig((F) chl.config());
                        configured = true;
                        return chl;
                    } finally {
                        if (!configured) chl.unsafe().closeForcibly();
                    }
                })
                .attr(CHANNEL_STATE_KEY, new ChannelState())
                .handler(channelInitializer());
    }

    protected void doChannelConfig(F channelConfig) {
        // default is do nothing
    }

}
