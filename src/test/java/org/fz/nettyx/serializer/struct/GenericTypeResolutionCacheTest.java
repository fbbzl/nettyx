package org.fz.nettyx.serializer.struct;

import com.google.common.reflect.TypeToken;
import org.fz.nettyx.codec.model.GenericBox;
import org.fz.nettyx.codec.model.GenericPair;
import org.fz.nettyx.codec.model.User;
import org.fz.nettyx.codec.model.Wife;
import org.fz.nettyx.codec.model.Son;
import org.fz.nettyx.codec.model.Bill;
import org.fz.nettyx.codec.model.GirlFriend;
import org.fz.nettyx.serializer.struct.basic.c.signed.CInt;
import org.fz.nettyx.serializer.struct.basic.c.signed.CLong4;
import org.fz.nettyx.serializer.struct.basic.c.unsigned.CuLong8;
import org.fz.nettyx.serializer.struct.annotation.ToArray.ToArrayHandler;
import org.junit.Test;

import java.lang.reflect.GenericArrayType;
import java.lang.reflect.Type;
import java.util.concurrent.BrokenBarrierException;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertThrows;

/**
 * Checks cache reuse, isolation between root types, and behavior when type resolution fails.
 *
 * @author fengbinbin
 * @version 1.0
 * @since 2026-11-11
 */
public class GenericTypeResolutionCacheTest {

    @Test
    public void reusesEquivalentResolutionAndSeparatesRoots() throws Exception {
        Type firstRoot = new TypeToken<GenericBox<GenericPair<String, CInt>>>() {}.getType();
        Type secondRoot = new TypeToken<GenericBox<GenericPair<CInt, String>>>() {}.getType();
        Type fieldType = GenericBox.class.getDeclaredField("value").getGenericType();

        Type first = StructContext.resolveType(firstRoot, fieldType);
        Type repeated = StructContext.resolveType(firstRoot, fieldType);
        Type second = StructContext.resolveType(secondRoot, fieldType);

        assertSame(first, repeated);
        assertNotSame(first, second);
        assertEquals(new TypeToken<GenericPair<String, CInt>>() {}.getType(), first);
        assertEquals(new TypeToken<GenericPair<CInt, String>>() {}.getType(), second);
    }

    @Test
    public void concurrentMissesReturnTheSameResolvedType() throws Exception {
        Type root = new TypeToken<GenericBox<GenericPair<String, CInt>>>() {}.getType();
        Type componentType = GenericBox.class.getTypeParameters()[0];
        CyclicBarrier bothResolving = new CyclicBarrier(2);
        // Guava reads the component only after each worker has missed the cache.
        GenericArrayType arrayType = () -> {
            try {
                bothResolving.await(5, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new AssertionError("Interrupted while waiting for concurrent type resolution", e);
            } catch (BrokenBarrierException | TimeoutException e) {
                throw new AssertionError("Both workers must reach type resolution", e);
            }
            return componentType;
        };

        try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
            Future<Type> first = executor.submit(() -> StructContext.resolveType(root, arrayType));
            Future<Type> second = executor.submit(() -> StructContext.resolveType(root, arrayType));

            Type resolved = first.get(10, TimeUnit.SECONDS);
            assertEquals(new TypeToken<GenericPair<String, CInt>[]>() {}.getType(), resolved);
            assertSame(resolved, second.get(10, TimeUnit.SECONDS));
        }
    }

    @Test
    public void preservesUnboundTypeVariables() throws Exception {
        Type fieldType = GenericBox.class.getDeclaredField("value").getGenericType();

        assertSame(fieldType, StructContext.resolveType(GenericBox.class, fieldType));
    }

    @Test
    public void reusesNestedArrayComponentResolution() throws Exception {
        Type root = new TypeToken<User<CLong4, Wife<CuLong8, Son<CLong4, Bill>>, GirlFriend>>() {}.getType();
        Type fieldType = User.class.getDeclaredField("bs2d").getGenericType();
        Type componentType = ToArrayHandler.getComponentType(root, fieldType);

        assertSame(componentType, ToArrayHandler.getComponentType(root, fieldType));
    }

    @Test
    public void doesNotCacheResolutionFailures() {
        Type fieldType = GenericBox.class.getTypeParameters()[0];

        NullPointerException first = assertThrows(NullPointerException.class,
                () -> StructContext.resolveType(null, fieldType));
        NullPointerException repeated = assertThrows(NullPointerException.class,
                () -> StructContext.resolveType(null, fieldType));

        assertEquals(first.getMessage(), repeated.getMessage());
    }
}
