package org.fz.nettyx.codec.model;

import lombok.AccessLevel;
import lombok.Data;
import lombok.experimental.FieldDefaults;
import org.fz.nettyx.serializer.struct.annotation.Struct;
import org.fz.nettyx.serializer.struct.annotation.ToArray;
import org.fz.nettyx.serializer.struct.annotation.ToCharSequence;
import org.fz.nettyx.serializer.struct.basic.c.signed.CLong4;
import org.fz.nettyx.serializer.struct.basic.c.stdint.unsigned.CuInt8T;
import org.fz.nettyx.serializer.struct.basic.cpp.unsigned.CppuShort;

/**
 * Combines generic fields, nested structs, fixed arrays, and an excluded transient field for codec tests.
 *
 * @author fengbinbin
 * @version 1.0
 * @since 2024-02-23
 */
@Data
@Struct(endian = Struct.Endian.NATIVE)
@FieldDefaults(level = AccessLevel.PRIVATE)
public class User<T, W, G> {

    @ToCharSequence(bufferLength = 2)
    String xname;
    CLong4 uid;
    @ToArray(length = 5)
    CppuShort[] qqNames;
    @ToArray(length = 5)
    CppuShort[] ss;
    @ToArray(length = 5)
    You[]       tts;

    Bom<T, W, G> b;
    @ToArray(length = 2)
    Bom<T, Son<W, Bill>, GirlFriend>[] bs2d;

    T sonsbaba;
    @ToArray(length = 5)
    T[] sonff;

    W wwife;
    @ToArray(length = 5)
    W[] wives121212;

    transient CuInt8T uname;

}
