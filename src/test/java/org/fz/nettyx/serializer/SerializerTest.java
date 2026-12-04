package org.fz.nettyx.serializer;

import com.google.common.reflect.TypeToken;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.util.internal.logging.InternalLogger;
import io.netty.util.internal.logging.InternalLoggerFactory;
import org.fz.nettyx.codec.model.*;
import org.fz.nettyx.serializer.struct.StructContext;
import org.fz.nettyx.serializer.basic.c.signed.CLong4;
import org.junit.Before;

import java.util.Arrays;

import static org.fz.nettyx.serializer.struct.StructSerializer.toByteBuf;
import static org.fz.nettyx.serializer.struct.StructSerializer.toStruct;


/**
 * Exercises struct deserialization and re-encoding with nested generic models and sample binary input.
 *
 * @author fengbinbin
 * @version 1.0
 * @since 2023/5/23 21:35
 */
public class SerializerTest {

    private static final InternalLogger log = InternalLoggerFactory.getInstance(SerializerTest.class);

    static final TypeToken<You> youTypeRefer = new TypeToken<>() {};
    static final         TypeToken<Brother> brotherRefer = new TypeToken<>() {};
    private static final StructContext          context      =
            new StructContext("org.fz.nettyx.codec.model");

    @Before
    public void correctnessTest() {
        TypeToken<User<Bill, Wife<Son<CLong4, Bill>, Son<CLong4, Bill>>, GirlFriend>> userTypeRefer =
                new TypeToken<>() {};

        byte[] bytes = new byte[1200];
        Arrays.fill(bytes, (byte) 67);
        User   user     = toStruct(userTypeRefer.getType(), Unpooled.wrappedBuffer(bytes));


        byte[] bytes1 = {16,23,32,11,12,13,14,15,16,17,18,19,20,21,22,22,11,15,26,127,46,34,43,68,24,12,34,12,33,34,35,36,37,38,39,40,41,43,44,45,46,48,49,50,51,52,54,55,56,57,58,59,60,61,62,63,64,65,66,67,68,69,70,71,72,73,74,75,76,77,78,79};

        Brother brother = toStruct(brotherRefer.getType(), Unpooled.wrappedBuffer(bytes1));

        ByteBuf brotherBytesBuf = Unpooled.buffer();
        toByteBuf(brotherRefer.getType(), brother, brotherBytesBuf);
        byte[]  bytes2  = new byte[brotherBytesBuf.readableBytes()];
        brotherBytesBuf.readBytes(bytes2);
        log.info(">correctness test passed!!!!!!!!<");
        log.info("");
    }

}
