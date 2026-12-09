package org.fz.nettyx.beanmodel.generic;

import org.fz.nettyx.serializer.struct.annotation.Struct;
import org.fz.nettyx.serializer.struct.basic.c.signed.CChar;
import org.fz.nettyx.serializer.struct.basic.c.signed.CInt;

/**
 * Binds the reordered hierarchy parameters to {@code CInt} and {@code CChar} for inherited field tests.
 *
 * @author fengbinbin
 * @version 1.0
 * @since 2026-07-29
 */
@Struct(endian = Struct.Endian.BE)
public class ConcreteGenericHierarchy extends GenericHierarchyMiddle<CInt, CChar> {
}
