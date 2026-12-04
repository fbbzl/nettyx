package org.fz.nettyx.serializer.schema.type;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.util.internal.logging.InternalLogger;
import io.netty.util.internal.logging.InternalLoggerFactory;
import lombok.AccessLevel;
import lombok.experimental.FieldDefaults;
import lombok.experimental.UtilityClass;
import org.fz.nettyx.exception.SerializeException;
import org.fz.nettyx.exception.TooLessBytesException;
import org.fz.nettyx.exception.TypeJudgmentException;
import org.fz.nettyx.serializer.basic.Basic;
import org.fz.nettyx.serializer.basic.c.signed.CChar;
import org.fz.nettyx.serializer.basic.c.signed.CDouble;
import org.fz.nettyx.serializer.basic.c.signed.CFloat;
import org.fz.nettyx.serializer.basic.c.signed.CInt;
import org.fz.nettyx.serializer.basic.c.signed.CLong4;
import org.fz.nettyx.serializer.basic.c.signed.CLong8;
import org.fz.nettyx.serializer.basic.c.signed.CLongLong;
import org.fz.nettyx.serializer.basic.c.signed.CShort;
import org.fz.nettyx.serializer.basic.c.stdint.signed.CInt16T;
import org.fz.nettyx.serializer.basic.c.stdint.signed.CInt32T;
import org.fz.nettyx.serializer.basic.c.stdint.signed.CInt64T;
import org.fz.nettyx.serializer.basic.c.stdint.signed.CInt8T;
import org.fz.nettyx.serializer.basic.c.stdint.unsigned.CuInt16T;
import org.fz.nettyx.serializer.basic.c.stdint.unsigned.CuInt32T;
import org.fz.nettyx.serializer.basic.c.stdint.unsigned.CuInt64T;
import org.fz.nettyx.serializer.basic.c.stdint.unsigned.CuInt8T;
import org.fz.nettyx.serializer.basic.c.unsigned.CuChar;
import org.fz.nettyx.serializer.basic.c.unsigned.CuInt;
import org.fz.nettyx.serializer.basic.c.unsigned.CuLong4;
import org.fz.nettyx.serializer.basic.c.unsigned.CuLong8;
import org.fz.nettyx.serializer.basic.c.unsigned.CuLongLong;
import org.fz.nettyx.serializer.basic.c.unsigned.CuShort;
import org.fz.nettyx.serializer.basic.cpp.CppBool;
import org.fz.nettyx.serializer.basic.cpp.signed.CppDouble;
import org.fz.nettyx.serializer.basic.cpp.signed.CppFloat;
import org.fz.nettyx.serializer.basic.cpp.signed.CppInt;
import org.fz.nettyx.serializer.basic.cpp.signed.CppLong4;
import org.fz.nettyx.serializer.basic.cpp.signed.CppLong8;
import org.fz.nettyx.serializer.basic.cpp.signed.CppLongLong;
import org.fz.nettyx.serializer.basic.cpp.signed.CppShort;
import org.fz.nettyx.serializer.basic.cpp.unsigned.CppChar16T;
import org.fz.nettyx.serializer.basic.cpp.unsigned.CppChar32T;
import org.fz.nettyx.serializer.basic.cpp.unsigned.CppChar8T;
import org.fz.nettyx.serializer.basic.cpp.unsigned.CppuChar;
import org.fz.nettyx.serializer.basic.cpp.unsigned.CppuInt;
import org.fz.nettyx.serializer.basic.cpp.unsigned.CppuLong4;
import org.fz.nettyx.serializer.basic.cpp.unsigned.CppuLong8;
import org.fz.nettyx.serializer.basic.cpp.unsigned.CppuLongLong;
import org.fz.nettyx.serializer.basic.cpp.unsigned.CppuShort;
import org.fz.nettyx.util.ClassDiscovery;

import java.lang.invoke.CallSite;
import java.lang.invoke.LambdaMetafactory;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.reflect.Constructor;
import java.lang.reflect.Modifier;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.nio.ByteOrder;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

/**
 * Resolves {@link Basic} types by their Java simple class names.
 *
 * @author fengbinbin
 * @version 1.0
 * @since 2026-08-16
 */
@UtilityClass
@SuppressWarnings("unchecked")
public class BasicTypeResolver
{

    private static final InternalLogger log = InternalLoggerFactory.getInstance(BasicTypeResolver.class);

    private static final BigInteger MAX_UNSIGNED_BYTE              = BigInteger.valueOf(0xFF);
    private static final BigInteger MAX_UNSIGNED_SHORT             = BigInteger.valueOf(0xFFFF);
    private static final BigInteger MAX_UNSIGNED_INT               = BigInteger.valueOf(0xFFFF_FFFFL);
    private static final BigDecimal MAX_UNSIGNED_BYTE_EXCLUSIVE    = new BigDecimal("256");
    private static final BigDecimal MAX_UNSIGNED_SHORT_EXCLUSIVE   = new BigDecimal("65536");
    private static final BigDecimal MAX_UNSIGNED_INT_EXCLUSIVE     = new BigDecimal("4294967296");

    private static final Map<String, Class<? extends Basic<?>>>           BASIC_TYPE_CACHE        = new ConcurrentHashMap<>(64);
    private static final Map<Class<? extends Basic<?>>, Integer>          BASIC_SIZE_CACHE        = new ConcurrentHashMap<>(64);
    private static final Map<Class<? extends Basic<?>>, BasicReader>      READING_READER_CACHE    = new ConcurrentHashMap<>(64);
    private static final Map<Class<? extends Basic<?>>, BasicValueReader> VALUE_READER_CACHE      = new ConcurrentHashMap<>(64);
    private static final Map<Class<? extends Basic<?>>, BasicValueWriter> VALUE_WRITER_CACHE      = new ConcurrentHashMap<>(64);
    private static final Map<Class<? extends Basic<?>>, Constructor<?>>   VALUE_CONSTRUCTOR_CACHE = new ConcurrentHashMap<>(64);

    static {
        Set<Class<?>> scanned = ClassDiscovery.scan(Basic.class.getPackageName()).stream()
                .filter(clazz -> Basic.class.isAssignableFrom(clazz)
                                 && clazz != Basic.class
                                 && !Modifier.isAbstract(clazz.getModifiers()))
                .sorted(Comparator.comparing(Class::getName))
                .collect(Collectors.toCollection(LinkedHashSet::new));

        registerBasicTypes(BASIC_TYPE_CACHE, scanned);
    }

    static void registerBasicTypes(Map<String, Class<? extends Basic<?>>> types, Set<Class<?>> scanned)
    {
        for (Class<?> clazz : scanned) {
            Class<? extends Basic<?>> basicClass = (Class<? extends Basic<?>>) clazz;
            types.merge(basicClass.getSimpleName(), basicClass, (existing, incoming) -> {
                log.warn("duplicated basic type simple name [{}], keep [{}], ignore [{}]",
                         basicClass.getSimpleName(), existing.getName(), incoming.getName());
                return existing;
            });
        }
    }

    /**
     * Resolves a schema type by its Java simple class name, such as {@code CInt}.
     */
    public static Class<? extends Basic<?>> resolve(String typeName)
    {
        Class<? extends Basic<?>> basicClass = BASIC_TYPE_CACHE.get(typeName);
        if (basicClass == null)
            throw new TypeJudgmentException("unknown basic type [" + typeName + "] in struct config");
        return basicClass;
    }

    /**
     * read a basic value from buffer
     */
    public static <B extends Basic<?>> B readBasic(Class<? extends Basic<?>> basicClass, ByteOrder byteOrder, ByteBuf byteBuf)
    {
        return (B) readerFor(basicClass).read(byteBuf, byteOrder);
    }

    public static BasicReader readerFor(Class<? extends Basic<?>> basicClass)
    {
        return READING_READER_CACHE.computeIfAbsent(basicClass, BasicTypeResolver::newReadingReader);
    }

    public static BasicValueReader valueReaderFor(Class<? extends Basic<?>> basicClass)
    {
        return VALUE_READER_CACHE.computeIfAbsent(basicClass, BasicTypeResolver::newValueReader);
    }

    public static BasicValueWriter valueWriterFor(Class<? extends Basic<?>> basicClass)
    {
        return VALUE_WRITER_CACHE.computeIfAbsent(basicClass, BasicTypeResolver::newValueWriter);
    }

    /**
     * wrap a plain java value into basic, the value will be converted to the value constructor parameter type
     */
    public static <B extends Basic<?>> B valueBasic(Class<B> basicClass, Object value)
    {
        try {
            Constructor<?> valueConstructor = VALUE_CONSTRUCTOR_CACHE.computeIfAbsent(basicClass, BasicTypeResolver::findValueConstructor);
            Class<?>       parameterType    = valueConstructor.getParameterTypes()[0];

            return basicClass.cast(valueConstructor.newInstance(BasicTypeResolverValueConverter.convert(parameterType, value)));
        }
        catch (SerializeException serializeError) {
            throw serializeError;
        }
        catch (Exception instanceError) {
            throw new SerializeException("basic [" + basicClass.getName() + "] instantiate failed with value [" + value + "]", instanceError);
        }
    }

    private static Constructor<?> findValueConstructor(Class<? extends Basic<?>> basicClass)
    {
        for (Constructor<?> constructor : basicClass.getConstructors()) {
            Class<?>[] parameterTypes = constructor.getParameterTypes();
            if (parameterTypes.length == 1 && parameterTypes[0] != ByteBuf.class)
                return constructor;
        }
        throw new SerializeException("no value constructor found on basic [" + basicClass.getName() + "]");
    }

    private static BasicReader newReadingReader(Class<? extends Basic<?>> basicClass)
    {
        try {
            Constructor<?> constructor       = basicClass.getConstructor(ByteBuf.class, ByteOrder.class);
            MethodHandle   constructorHandle = MethodHandles.lookup().unreflectConstructor(constructor);
            CallSite callSite = LambdaMetafactory.metafactory(
                    MethodHandles.lookup(),
                    "read",
                    MethodType.methodType(BasicReader.class),
                    MethodType.methodType(Basic.class, ByteBuf.class, ByteOrder.class),
                    constructorHandle,
                    MethodType.methodType(Basic.class, ByteBuf.class, ByteOrder.class));
            return (BasicReader) callSite.getTarget().invokeExact();
        }
        catch (Throwable error) {
            throw new SerializeException("basic [" + basicClass.getName() + "] reader initialization failed", error);
        }
    }

    private static BasicValueReader newValueReader(Class<? extends Basic<?>> basicClass)
    {
        ValueWireType wireType = valueWireTypeFor(basicClass);
        Class<? extends Basic<?>> readerType = wireType == null ? basicClass : wireType.basicClass;
        BasicReader reader = readerFor(readerType);
        BasicValueReader valueReader = (byteBuf, byteOrder) -> reader.read(byteBuf, byteOrder).value();

        if (wireType == null || wireType == ValueWireType.UNSIGNED_LONG) return valueReader;
        return checkedReader(sizeOf(readerType), valueReader);
    }

    private static BasicValueWriter newValueWriter(Class<? extends Basic<?>> basicClass)
    {
        ValueWireType wireType = valueWireTypeFor(basicClass);
        if (wireType != null) return wireType.writer;
        return (byteBuf, byteOrder, value) -> valueBasic(basicClass, value).write(byteBuf, byteOrder);
    }

    // Built-in aliases keep the same conversion and wire format as their representative type.
    @FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
    enum ValueWireType
    {
        SIGNED_BYTE(CChar.class, (buf, order, value) -> new CChar(intValue(value)).write(buf, order), CInt8T.class),
        UNSIGNED_BYTE(CuChar.class, (buf, order, value) -> {
            int number = (int) unsignedIntegerValue(value, MAX_UNSIGNED_BYTE, MAX_UNSIGNED_BYTE_EXCLUSIVE, "unsigned byte");
            new CuChar(number).write(buf, order);
        }, CuInt8T.class, CppChar8T.class, CppuChar.class),
        SIGNED_SHORT(CShort.class, (buf, order, value) -> new CShort(intValue(value)).write(buf, order),
                     CInt16T.class, CppShort.class),
        UNSIGNED_SHORT(CuShort.class, (buf, order, value) -> {
            int number = (int) unsignedIntegerValue(value, MAX_UNSIGNED_SHORT, MAX_UNSIGNED_SHORT_EXCLUSIVE, "unsigned short");
            new CuShort(number).write(buf, order);
        }, CuInt16T.class, CppuShort.class),
        SIGNED_INT(CInt.class, (buf, order, value) -> new CInt(intValue(value)).write(buf, order),
                   CLong4.class, CInt32T.class, CppInt.class, CppLong4.class),
        SIGNED_LONG(CLong8.class, (buf, order, value) -> new CLong8(longValue(value)).write(buf, order),
                    CLongLong.class, CInt64T.class, CppLong8.class, CppLongLong.class),
        UNSIGNED_INT(CuInt.class, (buf, order, value) -> {
            long number = unsignedIntegerValue(value, MAX_UNSIGNED_INT, MAX_UNSIGNED_INT_EXCLUSIVE, "unsigned int");
            new CuInt(number).write(buf, order);
        }, CuLong4.class, CuInt32T.class, CppuInt.class, CppuLong4.class, CppChar32T.class),
        UNSIGNED_LONG(CuLong8.class, (buf, order, value) -> new CuLong8(unsignedBigIntegerValue(value)).write(buf, order),
                      CuLongLong.class, CuInt64T.class, CppuLong8.class, CppuLongLong.class),
        FLOAT(CFloat.class, (buf, order, value) -> new CFloat(floatValue(value)).write(buf, order), CppFloat.class),
        DOUBLE(CDouble.class, (buf, order, value) -> new CDouble(doubleValue(value)).write(buf, order), CppDouble.class),
        BOOLEAN(CppBool.class, (buf, order, value) -> new CppBool(BasicTypeResolverValueConverter.convert(Boolean.class, value)).write(buf, order)),
        CHAR16(CppChar16T.class, (buf, order, value) ->
                new CppChar16T(BasicTypeResolverValueConverter.convert(Character.class, value)).write(buf, order));

        private static final BigInteger MAX_UNSIGNED_LONG              = BigInteger.ONE.shiftLeft(Long.SIZE).subtract(BigInteger.ONE);
        private static final BigDecimal MIN_UNSIGNED_DECIMAL_EXCLUSIVE = new BigDecimal("-1");
        private static final BigDecimal MAX_UNSIGNED_LONG_EXCLUSIVE    = new BigDecimal("18446744073709551616");

        private static final Map<Class<?>, ValueWireType> BY_CLASS = indexBuiltInTypes();

        Class<? extends Basic<?>> basicClass;
        BasicValueWriter writer;
        Class<?>[] aliases;

        ValueWireType(Class<? extends Basic<?>> basicClass, BasicValueWriter writer, Class<?>... aliases)
        {
            this.basicClass = basicClass;
            this.writer = writer;
            this.aliases = aliases;
        }

        private static Map<Class<?>, ValueWireType> indexBuiltInTypes()
        {
            Map<Class<?>, ValueWireType> types = new HashMap<>();
            for (ValueWireType type : values()) {
                types.put(type.basicClass, type);
                for (Class<?> alias : type.aliases) types.put(alias, type);
            }
            return Map.copyOf(types);
        }

        private static long unsignedIntegerValue(Object value, BigInteger maximum, BigDecimal maximumExclusive, String typeName)
        {
            if (value instanceof BigInteger integer) {
                if (integer.signum() < 0 || integer.compareTo(maximum) > 0)
                    throw unsignedValueOutOfRange(value, maximum, typeName);
                return integer.longValue();
            }
            if (value instanceof BigDecimal decimal)
                return unsignedDecimalValue(decimal, maximumExclusive, maximum.longValue(), typeName);
            if (value instanceof CharSequence)
                return unsignedDecimalValue(BasicTypeResolverValueConverter.convert(BigDecimal.class, value), maximumExclusive, maximum.longValue(), typeName);

            Long number = value instanceof Number numeric ? numeric.longValue() : BasicTypeResolverValueConverter.convert(Long.class, value);
            if (number == null || number < 0 || number > maximum.longValue())
                throw unsignedValueOutOfRange(value, maximum, typeName);
            return number;
        }

        private static long unsignedDecimalValue(BigDecimal value, BigDecimal maximumExclusive, long maximum, String typeName)
        {
            if (!isUnsignedDecimalInRange(value, maximumExclusive))
                throw unsignedValueOutOfRange(value, BigInteger.valueOf(maximum), typeName);
            return value.longValue();
        }

        private static BigInteger unsignedBigIntegerValue(Object value)
        {
            if (value instanceof BigInteger integer) {
                if (integer.signum() < 0 || integer.compareTo(MAX_UNSIGNED_LONG) > 0)
                    throw unsignedValueOutOfRange(value, MAX_UNSIGNED_LONG, "unsigned long");
                return integer;
            }

            BigDecimal decimal = switch (value) {
                case BigDecimal number -> number;
                case Number number -> new BigDecimal(number.toString());
                case null, default -> BasicTypeResolverValueConverter.convert(BigDecimal.class, value);
            };

            if (!isUnsignedDecimalInRange(decimal, MAX_UNSIGNED_LONG_EXCLUSIVE))
                throw unsignedValueOutOfRange(value, MAX_UNSIGNED_LONG, "unsigned long");
            return decimal.toBigInteger();
        }

        private static boolean isUnsignedDecimalInRange(BigDecimal value, BigDecimal maximumExclusive)
        {
            return value != null
                   && value.compareTo(MIN_UNSIGNED_DECIMAL_EXCLUSIVE) > 0
                   && value.compareTo(maximumExclusive) < 0;
        }

        private static IllegalArgumentException unsignedValueOutOfRange(Object value, BigInteger maximum, String typeName)
        {
            return new IllegalArgumentException(typeName + " value out of range [0, " + maximum + "]: " + value);
        }

        private static int intValue(Object value)
        {
            return value instanceof Number number ? number.intValue() : BasicTypeResolverValueConverter.convertQuietly(Integer.class, value);
        }

        private static long longValue(Object value)
        {
            return value instanceof Number number ? number.longValue() : BasicTypeResolverValueConverter.convertQuietly(Long.class, value);
        }

        private static float floatValue(Object value)
        {
            return value instanceof Number number ? number.floatValue() : BasicTypeResolverValueConverter.convertQuietly(Float.class, value);
        }

        private static double doubleValue(Object value)
        {
            return value instanceof Number number ? number.doubleValue() : BasicTypeResolverValueConverter.convertQuietly(Double.class, value);
        }
    }

    static ValueWireType valueWireTypeFor(Class<? extends Basic<?>> basicClass)
    {
        // Custom subclasses may change constructor or value semantics while inheriting read and write.
        return basicClass == null ? null : ValueWireType.BY_CLASS.get(basicClass);
    }

    private static BasicValueReader checkedReader(int expectedBytes, BasicValueReader reader)
    {
        return (byteBuf, byteOrder) -> {
            try {
                return reader.read(byteBuf, byteOrder);
            }
            catch (IndexOutOfBoundsException error) {
                throw new TooLessBytesException(expectedBytes, byteBuf.readableBytes());
            }
        };
    }

    /**
     * Reads a binary value into a basic type wrapper using the specified byte order.
     *
     * @author fengbinbin
     * @version 1.0
     * @since 2026-08-23
     */
    @FunctionalInterface
    public interface BasicReader
    {
        // The runtime class is selected from the schema and its value type is unknown to callers.
        @SuppressWarnings("java:S1452")
        Basic<?> read(ByteBuf byteBuf, ByteOrder byteOrder);
    }

    /**
     * Reads the underlying value of a basic type using the specified byte order.
     *
     * @author fengbinbin
     * @version 1.0
     * @since 2026-08-23
     */
    @FunctionalInterface
    public interface BasicValueReader
    {
        Object read(ByteBuf byteBuf, ByteOrder byteOrder);
    }

    /**
     * Writes the underlying value of a basic type using the specified byte order.
     *
     * @author fengbinbin
     * @version 1.0
     * @since 2026-08-23
     */
    @FunctionalInterface
    public interface BasicValueWriter
    {
        void write(ByteBuf byteBuf, ByteOrder byteOrder, Object value);
    }

    /**
     * byte size of a basic type
     */
    public static int sizeOf(Class<? extends Basic<?>> basicClass)
    {
        return BASIC_SIZE_CACHE.computeIfAbsent(basicClass, clazz -> {
            ByteBuf fillingBuf = Unpooled.wrappedBuffer(new byte[128]);
            try {
                return readBasic(clazz, ByteOrder.nativeOrder(), fillingBuf).size();
            }
            finally {
                fillingBuf.skipBytes(fillingBuf.readableBytes()).release();
            }
        });
    }
}
