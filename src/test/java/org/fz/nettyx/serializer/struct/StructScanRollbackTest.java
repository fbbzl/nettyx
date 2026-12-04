package org.fz.nettyx.serializer.struct;

import org.fz.nettyx.beanmodel.rollback.AValidRollbackBean;
import org.fz.nettyx.beanmodel.rollback.ZInvalidRollbackBean;
import org.fz.nettyx.beanmodel.valid.AccessorBean;
import org.fz.nettyx.exception.SerializeException;
import org.fz.nettyx.serializer.struct.basic.c.signed.CInt;
import org.junit.Test;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.fz.nettyx.serializer.struct.StructContext.*;
import static org.junit.Assert.*;

/**
 * Checks that startup scan failures prevent struct publication and that lookups proceed while scanning is blocked.
 *
 * @author fengbinbin
 * @version 1.0
 * @since 2026-07-11
 */
public class StructScanRollbackTest {

    @Test
    public void invalidStartupScanThrowsWithoutPublishingStructs() {
        SerializeException failure = assertThrows(SerializeException.class,
                () -> new StructContext("org.fz.nettyx.beanmodel.rollback"));

        assertTrue(failure.getMessage().contains(ZInvalidRollbackBean.class.getName()));
        assertNull(getStructDefinition(AValidRollbackBean.class));
        assertNull(getStructDefinition(ZInvalidRollbackBean.class));
    }

    @Test
    public void registrationLookupsDoNotWaitForScanMonitor() throws Exception {
        new StructContext("org.fz.nettyx.beanmodel.valid");
        StructContext.StructDefinition definition = getStructDefinition(AccessorBean.class);
        CountDownLatch lookupStarted = new CountDownLatch(1);
        CountDownLatch lookupFinished = new CountDownLatch(1);
        AtomicReference<Boolean> result = new AtomicReference<>();
        AtomicReference<Throwable> failure = new AtomicReference<>();
        Thread reader = new Thread(() -> {
            lookupStarted.countDown();
            try {
                result.set(getBasicSize(CInt.class) == Integer.BYTES
                           && getBasicConstructor(CInt.class) != null
                           && getStructDefinition(AccessorBean.class) == definition);
            }
            catch (Throwable error) {
                failure.set(error);
            }
            finally {
                lookupFinished.countDown();
            }
        });
        reader.setDaemon(true);

        try {
            synchronized (StructContext.class) {
                reader.start();
                assertTrue(lookupStarted.await(5, TimeUnit.SECONDS));
                assertTrue("existing lookups must not wait for the scanner monitor",
                           lookupFinished.await(5, TimeUnit.SECONDS));
            }

            reader.join(TimeUnit.SECONDS.toMillis(5));
            assertFalse(reader.isAlive());
            assertNull(failure.get());
            assertEquals(Boolean.TRUE, result.get());
        }
        finally {
            if (reader.isAlive()) reader.interrupt();
        }
    }
}
