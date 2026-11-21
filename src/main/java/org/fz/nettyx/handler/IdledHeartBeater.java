package org.fz.nettyx.handler;

import io.netty.channel.ChannelHandlerContext;
import io.netty.handler.timeout.IdleStateEvent;
import io.netty.util.internal.logging.InternalLogger;
import io.netty.util.internal.logging.InternalLoggerFactory;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.experimental.FieldDefaults;
import org.fz.nettyx.action.ChannelHandlerContextAction;
import org.fz.nettyx.event.ChannelEvents;

import static java.util.concurrent.TimeUnit.SECONDS;
import static org.fz.nettyx.action.Actions.invokeAction;

/**
 * The type Heart beater.
 *
 * @author fengbinbin
 * @version 1.0
 * @since 2022 /11/27 22:36
 */
@Getter
@SuppressWarnings("java:S110")
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public abstract class IdledHeartBeater extends ActionIdleStateHandler {

    private static final InternalLogger              log = InternalLoggerFactory.getInstance(IdledHeartBeater.class);
    ChannelHandlerContextAction idledHeartBeatAction;

    protected IdledHeartBeater(
            int readerIdleSeconds,
            int writerIdleSeconds,
            int allIdleSeconds,
            ChannelHandlerContextAction idledHeartBeatAction)
    {
        super(readerIdleSeconds, writerIdleSeconds, allIdleSeconds, SECONDS);
        this.idledHeartBeatAction = idledHeartBeatAction;
    }

    abstract boolean condition(IdleStateEvent evt);

    abstract String stateName();

    @Override
    protected void channelIdle(ChannelHandlerContext ctx, IdleStateEvent evt) throws Exception
    {
        if (condition(evt)) {
            log.warn(
                    "start [" + stateName() + "] heartbeat on address [{}], next round will after [{}] seconds",
                    ctx.channel().remoteAddress(),
                    getReaderIdleSeconds());

            invokeAction(idledHeartBeatAction, ctx);
        }
        super.channelIdle(ctx, evt);
    }

    /**
     * The type Inbound heart beater.
     *
     * @author fengbinbin
     * @version 1.0
     * @since 2024-02-27
     */
    @SuppressWarnings("java:S110")
    public static class ReadIdleHeartBeater extends IdledHeartBeater {
        @Override
        String stateName() {
            return "read-idle";
        }

        @Override
        boolean condition(IdleStateEvent evt)
        {
            return ChannelEvents.isReadIdle(evt);
        }

        public ReadIdleHeartBeater(int readIdleSeconds, ChannelHandlerContextAction readIdleHeartBeatAction)
        {
            super(readIdleSeconds, 0, 0, readIdleHeartBeatAction);
        }
    }

    /**
     * Runs a heartbeat callback when the channel has been idle for writes.
     *
     * @author fengbinbin
     * @version 1.0
     * @since 2024-02-27
     */
    @SuppressWarnings("java:S110")
    public static class WriteIdleHeartBeater extends IdledHeartBeater {
        @Override
        boolean condition(IdleStateEvent evt)
        {
            return ChannelEvents.isWriteIdle(evt);
        }

        @Override
        String stateName()
        {
            return "write-idle";
        }

        public WriteIdleHeartBeater(int writeIdleSeconds, ChannelHandlerContextAction writeIdleHeartBeatAction)
        {
            super(0, writeIdleSeconds, 0, writeIdleHeartBeatAction);
        }
    }

    /**
     * Runs a heartbeat callback when the channel has been idle for both reads and writes.
     *
     * @author fengbinbin
     * @version 1.0
     * @since 2024-02-27
     */
    @SuppressWarnings("java:S110")
    public static class AllIdleHeartBeater extends IdledHeartBeater {
        @Override
        boolean condition(IdleStateEvent evt)
        {
            return ChannelEvents.isAllIdle(evt);
        }

        @Override
        String stateName() {
            return "all-idle";
        }

        public AllIdleHeartBeater(int allIdleSeconds, ChannelHandlerContextAction allIdleHeartBeatAction)
        {
            super(0, 0, allIdleSeconds, allIdleHeartBeatAction);
        }
    }

}
