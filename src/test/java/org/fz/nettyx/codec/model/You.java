package org.fz.nettyx.codec.model;

import lombok.Data;
import org.fz.nettyx.serializer.struct.annotation.Chunk;
import org.fz.nettyx.serializer.struct.annotation.Struct;
import org.fz.nettyx.serializer.struct.annotation.ToArray;
import org.fz.nettyx.serializer.struct.basic.c.signed.CChar;
import org.fz.nettyx.serializer.struct.basic.c.signed.CDouble;
import org.fz.nettyx.serializer.struct.basic.c.signed.CFloat;
import org.fz.nettyx.serializer.struct.basic.c.signed.CInt;
import org.fz.nettyx.serializer.struct.basic.c.unsigned.CuChar;
import org.fz.nettyx.serializer.struct.basic.c.unsigned.CuLong8;

import static org.fz.nettyx.serializer.struct.annotation.Struct.Endian.BE;
import static org.fz.nettyx.serializer.struct.annotation.Struct.Endian.LE;

/**
 * Combines a byte chunk, numeric fields, and nested little-endian structs in a big-endian fixture.
 *
 * @author fengbinbin
 * @version 1.0
 * @since 2025/4/19 16:48
 */

@Data
@Struct(endian = BE)
public class You {
    @Chunk(length = 20)
    byte[]  chunk;
    CChar   uname;
    CInt   isMarried;
    CuChar sex;
    CFloat address;
    CDouble platformId;
    @ToArray(length = 5)
    Hit[] description;
    CuLong8 interest;
    Hit     c;
    CChar   uname1;
    CInt    isMarried1;
    CChar   sex1;
    CFloat  address1;
    CDouble platformId1;
    CChar   uname2;
    CInt    isMarried2;
    CChar   sex2;
    CFloat  address2;


    /**
     * Provides the little-endian unsigned integer nested in the big-endian {@code You} struct.
     *
     * @author fengbinbin
     * @version 1.0
     * @since 2025-04-20
     */
    @Data
    @Struct(endian = LE)
    public static class Hit {
        CuLong8 interest;
    }
}
