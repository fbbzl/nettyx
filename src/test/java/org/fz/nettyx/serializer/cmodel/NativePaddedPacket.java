package org.fz.nettyx.serializer.cmodel;

import lombok.Data;
import org.fz.nettyx.serializer.struct.basic.c.unsigned.CuChar;
import org.fz.nettyx.serializer.struct.basic.c.unsigned.CuInt;
import org.fz.nettyx.serializer.struct.basic.c.unsigned.CuShort;
import org.fz.nettyx.serializer.struct.annotation.Chunk;
import org.fz.nettyx.serializer.struct.annotation.Struct;
import org.fz.nettyx.serializer.struct.annotation.ToArray;

/** Models a C packet with explicit padding before a 32-bit field. */
@Data
@Struct(endian = Struct.Endian.NATIVE)
public class NativePaddedPacket {
    private CuChar kind;
    @Chunk(length = 3)
    private byte[] alignment;
    private CuInt messageId;
    @ToArray(length = 2)
    private CuShort[] samples;
}
