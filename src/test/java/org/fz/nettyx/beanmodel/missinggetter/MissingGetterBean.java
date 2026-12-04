package org.fz.nettyx.beanmodel.missinggetter;

import org.fz.nettyx.serializer.struct.annotation.Struct;
import org.fz.nettyx.serializer.struct.basic.c.signed.CInt;

/**
 * Omits the getter for a struct field to exercise accessor validation.
 *
 * @author fengbinbin
 * @version 1.0
 * @since 2026-07-11
 */
@Struct(endian = Struct.Endian.BE)
public class MissingGetterBean {
    // Struct discovery needs this field to exercise the missing getter check.
    @SuppressWarnings("java:S1068")
    private CInt value;

    public void setValue(CInt value) {
        this.value = value;
    }
}
