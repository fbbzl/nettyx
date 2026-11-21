package org.fz.nettyx.channel.enhanced;

import io.netty.buffer.ByteBuf;
import io.netty.channel.Channel;
import io.netty.channel.ChannelFuture;
import io.netty.channel.oio.AbstractOioChannel;
import io.netty.channel.oio.OioByteStreamChannel;
import io.netty.util.internal.logging.InternalLogger;
import io.netty.util.internal.logging.InternalLoggerFactory;

import java.io.EOFException;
import java.io.IOException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.LockSupport;


/**
 * cause of {@link AbstractOioChannel sync blocking read task}
 *
 * @author fengbinbin
 * @version 1.0
 * @since 2024/3/27 14:27
 */

@SuppressWarnings({"deprecation", "java:S110"})
public abstract class EnhancedOioByteStreamChannel extends OioByteStreamChannel {

    private static final InternalLogger log = InternalLoggerFactory.getInstance(EnhancedOioByteStreamChannel.class);

    @Override
    protected ChannelFuture shutdownInput()
    {
        return newSucceededFuture();
    }

    protected EnhancedOioByteStreamChannel()
    {
        super(null);
    }

    protected EnhancedOioByteStreamChannel(Channel parent)
    {
        super(parent);
    }

    @Override
    protected int doReadBytes(ByteBuf buf)
    {
        try {
            int ready = available();
            if (ready > 0) return super.doReadBytes(buf);
            if (ready < 0) return -1;
            // Netty immediately retries an empty OIO read on this channel's dedicated thread.
            LockSupport.parkNanos(TimeUnit.MILLISECONDS.toNanos(10));
            return 0;
        } catch (EOFException e) {
            log.debug("doReadBytes reached EOF", e);
            unsafe().close(voidPromise());
            return -1;
        } catch (IOException e) {
            log.debug("doReadBytes IO error", e);
            unsafe().close(voidPromise());
            return -1;
        } catch (Exception e) {
            log.error("doReadBytes failed", e);
            unsafe().close(voidPromise());
            return -1;
        }
    }

    @Override
    protected void doDisconnect() throws Exception
    {
        doClose();
    }

}
