package org.fz.nettyx.codec;

import com.google.common.base.Stopwatch;
import io.netty.buffer.ByteBuf;
import io.netty.channel.ChannelHandlerContext;
import io.netty.util.internal.logging.InternalLogger;
import io.netty.util.internal.logging.InternalLoggerFactory;
import org.fz.nettyx.codec.model.*;
import org.fz.nettyx.serializer.struct.StructContext;
import org.fz.nettyx.serializer.basic.c.signed.CLong4;
import org.fz.nettyx.serializer.basic.c.unsigned.CuLong8;

import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * Binds the struct codec to the parameterized user fixture used by channel examples.
 *
 * @author fengbinbin
 * @version 1.0
 * @since 2024/7/26 19:52
 */

public class UserCodec extends StructCodec<User<CLong4, Wife<CuLong8, Son<CLong4, Bill>>, GirlFriend>> {

    private static final InternalLogger                                             log       = InternalLoggerFactory.getInstance(UserCodec.class);
    private static final StructContext                                              context   =
            new StructContext("org.fz.nettyx.codec.model");
    public static final  User<CLong4, Wife<CuLong8, Son<CLong4, Bill>>, GirlFriend> TEST_USER = new User<>();

    @Override
    protected void decode(ChannelHandlerContext ctx, ByteBuf msg, List<Object> out) {
        Stopwatch stopwatch = Stopwatch.createStarted();
        super.decode(ctx, msg, out);
        stopwatch.stop();

        log.info("decode: {} us", stopwatch.elapsed(TimeUnit.MICROSECONDS));
    }

    @Override
    protected void encode(ChannelHandlerContext ctx,
                          User<CLong4, Wife<CuLong8, Son<CLong4, Bill>>, GirlFriend> struct, ByteBuf out) {

        Stopwatch stopwatch = Stopwatch.createStarted();

        super.encode(ctx, struct, out);
        stopwatch.stop();
        log.info("encode: {} us", stopwatch.elapsed(TimeUnit.MICROSECONDS));
    }
}
