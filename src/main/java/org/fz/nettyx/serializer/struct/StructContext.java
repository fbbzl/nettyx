package org.fz.nettyx.serializer.struct;

import cn.hutool.core.bean.BeanUtil;
import cn.hutool.core.bean.PropDesc;
import cn.hutool.core.util.ArrayUtil;
import cn.hutool.core.util.ReflectUtil;
import io.netty.buffer.ByteBuf;
import io.netty.util.internal.logging.InternalLogger;
import io.netty.util.internal.logging.InternalLoggerFactory;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.RequiredArgsConstructor;
import lombok.experimental.Accessors;
import lombok.experimental.FieldDefaults;
import org.fz.nettyx.exception.SerializeException;
import org.fz.nettyx.exception.TypeJudgmentException;
import org.fz.nettyx.serializer.struct.annotation.Ignore;
import org.fz.nettyx.serializer.struct.annotation.Struct;
import org.fz.nettyx.serializer.struct.basic.Basic;

import java.lang.annotation.Annotation;
import java.lang.reflect.*;
import java.nio.ByteOrder;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiFunction;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;
import java.util.stream.Stream;

import static org.fz.erwin.lambda.LambdaMetas.lambdaConstructor;

/**
 * Initializes and provides access to shared struct metadata.
 *
 * @author fengbinbin
 * @version 1.0
 * @since 2021 /10/22 13:18
 */
@SuppressWarnings("all")
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public class StructContext {

    static final Map<Type, Integer>                                                BASIC_SIZE_CACHE          = new ConcurrentHashMap<>(64);
    static final Map<Class<? extends Basic<?>>, BiFunction<ByteBuf, ByteOrder, ?>> BASIC_CONSTRUCTOR_CACHE   = new ConcurrentHashMap<>(64);
    static final Map<Class<?>, StructRegistration>                                 STRUCT_REGISTRATION_CACHE = new ConcurrentHashMap<>(256);

    static final Map<Class<? extends Annotation>, Class<? extends AnnotatedStructFieldHandler<?>>> ANNOTATION_HANDLER_MAPPING_CACHE = new ConcurrentHashMap<>(32);
    static final Map<Class<? extends AnnotatedStructFieldHandler<?>>,
                     Supplier<? extends AnnotatedStructFieldHandler<?>>> HANDLER_SUPPLIER_CACHE = new ConcurrentHashMap<>(32);

    static final InternalLogger log = InternalLoggerFactory.getInstance(StructContext.class);

    /**
     * Scans and registers struct types synchronously. Call once during application startup,
     * before creating or using struct serializers. If the scan throws, abort startup and exit the JVM.
     *
     * @param basePackages packages to scan, or no packages to scan the full classpath
     */
    public StructContext(String... basePackages)
    {
        new StructScanner(basePackages).scan();
    }

    public static int getBasicSize(Type basicClass) {
        Type raw = basicClass instanceof ParameterizedType parameterizedtype ? parameterizedtype.getRawType() : basicClass;
        Integer size = BASIC_SIZE_CACHE.get(raw);
        if (size == null) throw new SerializeException("uncached basic type: " + basicClass);
        return size;
    }

    static BiFunction<ByteBuf, ByteOrder, ?> getBasicConstructor(Class<?> basicClass) {
        return BASIC_CONSTRUCTOR_CACHE.get(basicClass);
    }

    public static Type resolveType(Type root, Type type) {
        return StructTypeResolver.resolveType(root, type);
    }

    static <A extends Annotation> Supplier<? extends StructFieldHandler> getHandlerSupplier(A annotation, Field field)
    {
        if (annotation == null) return null;

        Class<? extends AnnotatedStructFieldHandler<?>> handlerType =
                ANNOTATION_HANDLER_MAPPING_CACHE.get(annotation.annotationType());
        Supplier<? extends AnnotatedStructFieldHandler<?>> supplier = HANDLER_SUPPLIER_CACHE.get(handlerType);
        AnnotatedStructFieldHandler<A> handler = (AnnotatedStructFieldHandler<A>) supplier.get();
        handler.doValid(annotation, field);
        return supplier;
    }

    static Supplier<? extends AnnotatedStructFieldHandler<?>> createHandlerSupplier(
            Class<? extends AnnotatedStructFieldHandler<?>> handlerType)
    {
        Supplier<? extends AnnotatedStructFieldHandler<?>> constructor = lambdaConstructor(handlerType);
        AnnotatedStructFieldHandler<?> handler = constructor.get();
        return handler.isSingleton() ? () -> handler : constructor;
    }

    static <A extends Annotation> A getHandlerAnnotation(Field field)
    {
        for (Annotation annotation : field.getAnnotations()) {
            if (ANNOTATION_HANDLER_MAPPING_CACHE.containsKey(annotation.annotationType())) return (A) annotation;
        }
        return null;
    }

    public static StructDefinition getStructDefinition(Type type)
    {
        return switch (type)
        {
            case Class<?>          clazz             -> getClassDefinition(clazz);
            case ParameterizedType parameterizedType -> getStructDefinition(parameterizedType.getRawType());
            case GenericArrayType  genericArrayType  -> getStructDefinition(genericArrayType.getGenericComponentType());
            case WildcardType      wildcardType      -> getStructDefinition(wildcardType.getUpperBounds()[0]);
            default                                  -> throw new TypeJudgmentException("can not find struct definition by: [" + type + "]");
        };
    }

    static StructDefinition getClassDefinition(Class<?> type)
    {
        StructRegistration registration = STRUCT_REGISTRATION_CACHE.get(type);
        return registration == null ? null : registration.definition();
    }

    // A generated accessor alone does not prove its scan registered successfully.
    record StructRegistration(StructDefinition definition, StructAccessor accessor) {}

    /**
     * Holds the validated fields used to generate a struct accessor.
     *
     * @author fengbinbin
     * @version 1.0
     * @since 2025-08-19
     */
    @SuppressWarnings("unchecked")
    public record StructDefinition(
            Class<?>      type,
            StructField[] fields
    ) {
        public StructDefinition(Class<?> clazz, Field[] fields) {
            this(clazz, createFields(Struct.Endian.getByteOrder(clazz), fields));
        }

        private static StructField[] createFields(ByteOrder byteOrder, Field[] fields) {
            return Stream.of(fields)
                         .map(field -> new StructField(byteOrder, field))
                         .toArray(StructField[]::new);
        }

        /**
         * Distinguishes direct basic and struct access from fields dispatched at runtime.
         *
         * @author fengbinbin
         * @version 1.0
         * @since 2026-06-21
         */
        public enum Category
        { BASIC, STRUCT, HANDLER }

        /**
         * Stores field access, type resolution and serialization metadata.
         *
         * @author fengbinbin
         * @version 1.0
         * @since 2025-08-19
         */
        @Getter
        @RequiredArgsConstructor
        @Accessors(fluent = true)
        @SuppressWarnings("unchecked")
        @FieldDefaults(makeFinal = true, level = AccessLevel.PRIVATE)
        public static class StructField {

            /** Returns the serializable fields in wire order, with subclass fields first. */
            public static Field[] fieldsOf(Class<?> type)
            {
                if (type == null) return new Field[0];
                return ArrayUtil.filter(ReflectUtil.getFieldsDirectly(type, true), StructField::legalStructField);
            }

            public static boolean legalStructField(Field field)
            {
                return !Modifier.isStatic(field.getModifiers()) && !isIgnore(field);
            }

            public static boolean isIgnore(Field field)
            {
                return field.isAnnotationPresent(Ignore.class) || Modifier.isTransient(field.getModifiers());
            }

            ByteOrder           byteOrder;
            Field               wrapped;
            UnaryOperator<Type> type;
            String              getterName;
            String              setterName;
            Annotation          annotation;

            @Getter(AccessLevel.NONE)
            Supplier<? extends StructFieldHandler> handleSupplier;

            StructDefinition.Category category;

            public StructField(ByteOrder byteOrder, Field field)
            {
                this.byteOrder      = byteOrder;
                this.wrapped        = field;
                this.type           = typeSupplier(field);
                PropDesc property   = validateProperty(field);
                this.getterName     = property.getGetter().getName();
                this.setterName     = property.getSetter().getName();
                this.annotation     = getHandlerAnnotation(field);
                this.handleSupplier = getHandlerSupplier(this.annotation, field);

                StructDefinition.Category initCategory = StructDefinition.Category.HANDLER;
                Type                      rawFieldType = field.getGenericType();
                if (this.annotation == null && rawFieldType instanceof Class<?> clazz) {
                    if (Basic.class.isAssignableFrom(clazz) && Basic.class != clazz) {
                        initCategory = StructDefinition.Category.BASIC;
                    }
                    else if (Struct.Endian.findStruct(clazz) != null) {
                        initCategory = StructDefinition.Category.STRUCT;
                    }
                }
                this.category = initCategory;
            }

            static UnaryOperator<Type> typeSupplier(Field field) {
                Type fieldType = field.getGenericType();
                if (fieldType instanceof Class<?>) return root -> fieldType;

                return root -> {
                    if (!(root instanceof Class<?> || root instanceof ParameterizedType)) return fieldType;
                    return resolveType(root, fieldType);
                };
            }

            public Type type(Type root) {
                Type actualType = type.apply(root);
                if (actualType == null || actualType instanceof TypeVariable<?>) {
                    throw new TypeJudgmentException(wrapped());
                }
                return actualType;
            }

            public <A extends Annotation> A annotation() {
                return (A) annotation;
            }

            /** Returns the bound handler, or null for fields using the built-in encoding. */
            public StructFieldHandler handler() {
                return handleSupplier == null ? null : handleSupplier.get();
            }

            private static PropDesc validateProperty(Field field)
            {
                PropDesc property = BeanUtil.getBeanDesc(field.getDeclaringClass()).getProp(field.getName());
                if (property == null || property.getGetter() == null || property.getSetter() == null) {
                    throw new SerializeException("struct field must be a readable and writable bean property: [" + field + "]");
                }

                Method getter = property.getGetter();
                Method setter = property.getSetter();
                boolean valid = Modifier.isPublic(getter.getModifiers())
                                && !Modifier.isStatic(getter.getModifiers())
                                && getter.getReturnType() == field.getType()
                                && Modifier.isPublic(setter.getModifiers())
                                && !Modifier.isStatic(setter.getModifiers())
                                && setter.getReturnType() == void.class
                                && setter.getParameterTypes()[0] == field.getType();
                if (!valid) throw new SerializeException("invalid bean getter or setter for struct field: [" + field + "]");
                return property;
            }

            @Override
            public String toString() {
                return wrapped.toString();
            }
        }
    }
}
