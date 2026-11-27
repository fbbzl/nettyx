package org.fz.nettyx.serializer.struct;

import cn.hutool.core.lang.TypeReference;
import org.fz.nettyx.codec.model.GenericBox;
import org.fz.nettyx.codec.model.GenericPair;
import org.fz.nettyx.codec.model.GenericTriple;
import org.fz.nettyx.serializer.basic.c.signed.CChar;
import org.fz.nettyx.serializer.basic.c.signed.CInt;
import org.fz.nettyx.serializer.basic.c.signed.CLong4;
import org.junit.Test;

import java.util.Arrays;

/**
 * Checks round trips for generic structs with one, two, and three independent type arguments.
 *
 * @author fengbinbin
 * @version 1.0
 * @since 2026-06-21
 */
public class GenericStructTest extends AbstractStructSerializerTest {

    @Test
    public void testGenericBox() {
        byte[] bytes = new byte[4];
        Arrays.fill(bytes, (byte) 67);
        assertRoundTrip(new TypeReference<GenericBox<CInt>>() {}, bytes);
    }

    @Test
    public void testGenericPair() {
        byte[] bytes = new byte[5];
        Arrays.fill(bytes, (byte) 67);
        assertRoundTrip(new TypeReference<GenericPair<CInt, CChar>>() {}, bytes);
    }

    @Test
    public void testGenericTriple() {
        byte[] bytes = new byte[9];
        Arrays.fill(bytes, (byte) 67);
        assertRoundTrip(new TypeReference<GenericTriple<CInt, CChar, CLong4>>() {}, bytes);
    }

}
