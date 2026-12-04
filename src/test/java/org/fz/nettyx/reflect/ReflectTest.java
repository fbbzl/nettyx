package org.fz.nettyx.reflect;

import com.google.common.base.Stopwatch;
import com.esotericsoftware.reflectasm.ConstructorAccess;
import io.netty.util.internal.logging.InternalLogger;
import io.netty.util.internal.logging.InternalLoggerFactory;
import lombok.Data;
import org.junit.Test;

import java.lang.invoke.*;
import java.lang.invoke.MethodHandles.Lookup;
import java.lang.reflect.Constructor;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

import static java.lang.invoke.MethodType.methodType;

/**
 * Measures object construction through a supplier created with {@code LambdaMetafactory}.
 *
 * @author fengbinbin
 * @version 1.0
 * @since 2024/7/8 22:25
 */

@SuppressWarnings("all")
public class ReflectTest {

    private static final InternalLogger log = InternalLoggerFactory.getInstance(ReflectTest.class);

    /**
     * Provides the constructor target used by the reflection benchmark.
     *
     * @author fengbinbin
     * @version 1.0
     * @since 2024-07-08
     */
    @Data
    public static class Order {
        private int       id;
        private String    username;
        private int       iffd;
        private String    usefdfrname;
        private int       idfd;
        private String    useasfdrname;
        private int       id1;
        private String    username2;
        private Integer   i34d;
        private Double    use34rname;
        private Integer   iff34d;
        private Stopwatch usefd34frname = Stopwatch.createUnstarted();
        private Integer   idf34d;
        private long      useas34fdrname;
        private int       id341;
        private char      user34name2;
    }

    private static final Constructor<Order>       refConstruct;
    private static final MethodHandle             constructorHandle;
    private static final Supplier<Order>          supplier     = Order::new;
    private static final ConstructorAccess<Order> access       = ConstructorAccess.get(Order.class);
//    private static final FastConstructor fastConstructor =  FastClass.create(ClassLoaderUtil.getClassLoader(), Order.class).getConstructor(new Class[]{});
    private static final Supplier<Order> orderSupplier;

    static {
        try {
            refConstruct = Order.class.getDeclaredConstructor();
            Lookup lookup = MethodHandles.lookup();
            constructorHandle = lookup.findConstructor(Order.class, methodType(void.class));

            CallSite site = LambdaMetafactory.metafactory(
                    lookup,
                    "get",
                    MethodType.methodType(Supplier.class),
                    constructorHandle.type().generic(),
                    constructorHandle,
                    constructorHandle.type());

            orderSupplier = (Supplier<Order>) site.getTarget().invokeExact();
        } catch (Throwable e) {
            throw new RuntimeException(e);
        }

    }

    @Test
    public void testReflect() {

       // Order fast1 = (Order) fastConstructor.newInstance();
        Order order = new Order();
        for (int round = 0; round < 5; round++) {
            int       times     = 100_000;
            Stopwatch stopwatch = Stopwatch.createUnstarted();
//        stopwatch.reset().start(); // new
//        for (int i = 0; i < times; i++) {
//            Order orderNew = new Order();
//        }
//        stopwatch.stop();
//
//        stopwatch.reset().start(); // supplier
//        for (int i = 0; i < times; i++) {
//            Order order = supplier.get();
//        }
//        stopwatch.stop();
//
//        stopwatch.reset().start(); // reflect construct
//        for (int i = 0; i < times; i++) {
//            Order orderRef = refConstruct.newInstance();
//        }
//        stopwatch.stop();
//
//        stopwatch.reset().start(); // method handle
//        for (int i = 0; i < times; i++) {
//            Object invoke = constructorHandle.invoke();
//        }
//        stopwatch.stop();

//            stopwatch.reset().start(); // cglib fast meta factory
//            for (int i = 0; i < times; i++) {
//                Order fast = (Order) fastConstructor.newInstance();
//            }
//            stopwatch.stop();

            stopwatch.start();
            for (int i = 0; i < times; i++) {
                Order lambda = (Order) orderSupplier.get();
            }
            stopwatch.stop();
//
//            stopwatch.reset().start(); // reflectAsm
//            for (int i = 0; i < times; i++) {
//                Order refAsm = access.newInstance();
//            }
//            stopwatch.stop();

            log.info("lambda meta factory: {} ms", stopwatch.elapsed(TimeUnit.MILLISECONDS));
        }

    }

}
