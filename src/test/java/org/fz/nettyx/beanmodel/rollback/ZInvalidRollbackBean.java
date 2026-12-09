package org.fz.nettyx.beanmodel.rollback;

import org.fz.nettyx.serializer.struct.annotation.Struct;
import org.fz.nettyx.serializer.struct.basic.c.signed.CInt;

/**
 * Fails startup validation because its struct field has no bean accessors.
 *
 * @author fengbinbin
 * @version 1.0
 * @since 2026-07-11
 */
@Struct(endian = Struct.Endian.BE)
public class ZInvalidRollbackBean {
    // Intentionally omits the accessors required for struct fields.
    @SuppressWarnings("java:S1068")
    private CInt value;
}
