package org.fz.nettyx.serializer;

import com.google.common.reflect.TypeToken;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.ByteBufUtil;
import io.netty.buffer.Unpooled;
import org.fz.nettyx.codec.model.*;
import org.fz.nettyx.serializer.struct.StructContext;
import org.fz.nettyx.serializer.struct.basic.c.signed.CLong4;
import org.junit.BeforeClass;
import org.junit.Test;

import java.util.Arrays;

import static org.fz.nettyx.serializer.struct.StructSerializer.toByteBuf;
import static org.fz.nettyx.serializer.struct.StructSerializer.toStruct;
import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;


/**
 * Exercises struct deserialization and re-encoding with nested generic models and sample binary input.
 *
 * @author fengbinbin
 * @version 1.0
 * @since 2023/5/23 21:35
 */
public class SerializerTest {

    @BeforeClass
    public static void registerCodecModels()
    {
        new StructContext("org.fz.nettyx.codec.model");
    }

    @Test
    public void deserializesNestedGenericUser()
    {
        TypeToken<User<Bill, Wife<Son<CLong4, Bill>, Son<CLong4, Bill>>, GirlFriend>> userType =
                new TypeToken<>() {};

        byte[] bytes = new byte[1200];
        Arrays.fill(bytes, (byte) 'C');

        ByteBuf input = Unpooled.wrappedBuffer(bytes);
        try {
            User<Bill, Wife<Son<CLong4, Bill>, Son<CLong4, Bill>>, GirlFriend> user = toStruct(userType.getType(), input);
            assertEquals("CC", user.getXname());
            assertEquals(Integer.valueOf(0x43434343), user.getWwife().getIntt().getName().value());
        }
        finally {
            input.release();
        }
    }

    @Test
    public void roundTripsBrotherWithFlexibleArray()
    {
        byte[] bytes = {
                16, 23, 32, 11, 12, 13, 14, 15, 16, 17, 18, 19, 20, 21, 22, 22, 11, 15,
                26, 127, 46, 34, 43, 68, 24, 12, 34, 12, 33, 34, 35, 36, 37, 38, 39, 40,
                41, 43, 44, 45, 46, 48, 49, 50, 51, 52, 54, 55, 56, 57, 58, 59, 60, 61,
                62, 63, 64, 65, 66, 67, 68, 69, 70, 71, 72, 73, 74, 75, 76, 77, 78, 79
        };

        ByteBuf input = Unpooled.wrappedBuffer(bytes);
        ByteBuf output = Unpooled.buffer();
        try {
            Brother brother = toStruct(Brother.class, input);
            toByteBuf(Brother.class, brother, output);
            assertArrayEquals(bytes, ByteBufUtil.getBytes(output));
        }
        finally {
            input.release();
            output.release();
        }
    }
}
