package org.fz.nettyx.handler;

import io.netty.channel.ChannelHandlerContext;
import io.netty.handler.timeout.ReadTimeoutException;
import io.netty.handler.timeout.ReadTimeoutHandler;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.Setter;
import lombok.experimental.Accessors;
import lombok.experimental.FieldDefaults;
import org.fz.nettyx.action.ChannelExceptionAction;

import java.util.concurrent.TimeUnit;

import static org.fz.nettyx.action.Actions.invokeAction;

/**
 * The type Actionable read timeout handler.
 *
 * @author fengbinbin
 * @version 1.0
 * @since 1 /27/2022 1:58 PM
 */
@Getter
@Setter
@Accessors(fluent = true, chain = true)
@SuppressWarnings("java:S110")
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class ActionReadTimeoutHandler extends ReadTimeoutHandler {

    ChannelExceptionAction timeoutAction;
    boolean                fireNext;

    /**
     * Instantiates a new Actionable read timeout handler.
     *
     * @param timeoutSeconds the timeout seconds
     * @param timeoutAction  the timeout action
     */
    public ActionReadTimeoutHandler(int timeoutSeconds, ChannelExceptionAction timeoutAction) {
        this(timeoutSeconds, timeoutAction, true);
    }

    /**
     * Instantiates a new Actionable read timeout handler.
     *
     * @param timeout       the timeout
     * @param unit          the unit
     * @param timeoutAction the timeout action
     */
    public ActionReadTimeoutHandler(
            long                   timeout,
            TimeUnit               unit,
            ChannelExceptionAction timeoutAction)
    {
        this(timeout, unit, timeoutAction, true);
    }

    /**
     * Instantiates a new Actionable read timeout handler.
     *
     * @param timeoutSeconds the timeout seconds
     * @param timeoutAction  the timeout action
     * @param fireNext       the fire next
     */
    public ActionReadTimeoutHandler(
            int                    timeoutSeconds,
            ChannelExceptionAction timeoutAction,
            boolean                fireNext)
    {
        this(timeoutSeconds, TimeUnit.SECONDS, timeoutAction, fireNext);
    }

    /**
     * Instantiates a new Actionable read timeout handler.
     *
     * @param timeout       the timeout
     * @param unit          the unit
     * @param timeoutAction the timeout action
     * @param fireNext      the fire next
     */
    public ActionReadTimeoutHandler(
            long                   timeout,
            TimeUnit               unit,
            ChannelExceptionAction timeoutAction,
            boolean                fireNext)
    {
        super(timeout, unit);
        this.timeoutAction = timeoutAction;
        this.fireNext      = fireNext;
    }

    @Override
    protected void readTimedOut(ChannelHandlerContext ctx) throws Exception
    {
        invokeAction(timeoutAction, ctx, new ReadTimeoutException("has got read-time-out on remote-address: [" + ctx.channel().remoteAddress() + "]"));
        if (fireNext) super.readTimedOut(ctx);
    }

}
