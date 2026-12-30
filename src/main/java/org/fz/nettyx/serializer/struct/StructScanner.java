package org.fz.nettyx.serializer.struct;

import cn.hutool.core.bean.BeanUtil;
import cn.hutool.core.lang.ClassScanner;
import cn.hutool.core.util.ArrayUtil;
import cn.hutool.core.util.ClassUtil;
import com.google.common.collect.ObjectArrays;
import com.google.common.reflect.TypeToken;
import io.netty.buffer.ByteBuf;
import lombok.AccessLevel;
import lombok.experimental.FieldDefaults;
import org.fz.nettyx.exception.SerializeException;
import org.fz.nettyx.serializer.struct.basic.Basic;
import org.fz.nettyx.serializer.struct.StructContext.StructDefinition;
import org.fz.nettyx.serializer.struct.StructContext.StructRegistration;
import org.fz.nettyx.serializer.struct.annotation.Struct;

import java.lang.annotation.Annotation;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.lang.reflect.Type;
import java.nio.ByteOrder;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import static org.fz.erwin.lambda.LambdaMetas.lambdaConstructor;
import static org.fz.nettyx.serializer.struct.StructContext.ANNOTATION_HANDLER_MAPPING_CACHE;
import static org.fz.nettyx.serializer.struct.StructContext.BASIC_CONSTRUCTOR_CACHE;
import static org.fz.nettyx.serializer.struct.StructContext.BASIC_SIZE_CACHE;
import static org.fz.nettyx.serializer.struct.StructContext.HANDLER_SUPPLIER_CACHE;
import static org.fz.nettyx.serializer.struct.StructContext.STRUCT_REGISTRATION_CACHE;

/**
 * Discovers types and generates accessors during context initialization.
 *
 * @author fengbinbin
 * @version 1.0
 * @since 2024-01-29
 */
@SuppressWarnings("unchecked")
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
final class StructScanner
{
    private static final String[] ALL_PACKAGES = { "" };

    String[] basePackages;

    StructScanner(String... basePackages)
    {
        // Keep full-classpath scanning when no package is specified.
        String[] explicit = ArrayUtil.removeNull(basePackages);
        this.basePackages = explicit.length == 0 ? ALL_PACKAGES : explicit;
    }

    void scan()
    {
        // Scans update shared registration caches and must not interleave.
        synchronized (StructContext.class) {
            Set<Class<?>> classes = classesForScan();
            // Field metadata requires handlers and basic types to be registered first.
            scanHandler(classes);
            scanBasic(classes);
            scanStruct(classes);
        }
    }

    Set<Class<?>> classesForScan()
    {
        Set<Class<?>> classes = HashSet.newHashSet(256);
        // Scanning the struct package recursively includes the built-in Basic types.
        for (String basePackage : ObjectArrays.concat(basePackages, StructContext.class.getPackageName())) {
            classes.addAll(ClassScanner.scanAllPackage(basePackage, this::isScannableClass));
        }

        StructContext.log.debug("serializer context finished scanning, base-packages: {}", Arrays.toString(basePackages));

        return classes;
    }

    private boolean isScannableClass(Class<?> clazz)
    {
        if (!ClassUtil.isNormalClass(clazz)) return false;
        String name = clazz.getName();
        return !name.startsWith("java.") && !name.startsWith("javax.") && clazz.getClassLoader() != null;
    }

    private void scanHandler(Set<Class<?>> classes)
    {
        for (Class<?> clazz : classes) {
            Class<? extends Annotation> annotationType = getTargetAnnotationType(clazz);
            if (annotationType != null) {
                Class<? extends AnnotatedStructFieldHandler<?>> handlerType =
                        (Class<? extends AnnotatedStructFieldHandler<?>>) clazz;
                Class<? extends AnnotatedStructFieldHandler<?>> registeredType =
                        ANNOTATION_HANDLER_MAPPING_CACHE.putIfAbsent(annotationType, handlerType);
                Class<? extends AnnotatedStructFieldHandler<?>> selectedType =
                        registeredType == null ? handlerType : registeredType;
                HANDLER_SUPPLIER_CACHE.computeIfAbsent(selectedType, StructContext::createHandlerSupplier);
            }
        }
    }

    private void scanStruct(Set<Class<?>> classes)
    {
        Map<Class<?>, StructDefinition> definitions = HashMap.newHashMap(256);
        for (Class<?> clazz : classes) {
            try {
                if (Struct.Endian.findStruct(clazz) != null) {
                    definitions.put(clazz, createStructDefinition(clazz));
                }
            }
            catch (NoSuchMethodException noSuchMethod) {
                throw new SerializeException("struct class must have a non-private no-arg constructor: [" + clazz + "]", noSuchMethod);
            }
            catch (RuntimeException exception) {
                throw new SerializeException("scan struct failed: [" + clazz + "]", exception);
            }
        }

        Map<Class<?>, StructDefinition> allDefinitions = HashMap.newHashMap(STRUCT_REGISTRATION_CACHE.size() + definitions.size());
        STRUCT_REGISTRATION_CACHE.forEach((type, registration) -> allDefinitions.put(type, registration.definition()));
        allDefinitions.putAll(definitions);
        StructTypeResolver.validateLayouts(allDefinitions);

        // Publish only entries for which both layout validation and accessor generation succeeded.
        StructAccessorFactory.generate(definitions.values());
        Map<Class<?>, StructRegistration> registrations = HashMap.newHashMap(definitions.size());
        definitions.forEach((type, definition) -> registrations.put(type,
                new StructRegistration(definition, StructAccessorFactory.get(definition))));
        STRUCT_REGISTRATION_CACHE.putAll(registrations);
    }

    private StructDefinition createStructDefinition(Class<?> clazz) throws NoSuchMethodException
    {
        if (Modifier.isAbstract(clazz.getModifiers()))
            throw new SerializeException("struct class can not be interface or abstract: [" + clazz + "]");
        if (Modifier.isPrivate(clazz.getModifiers()))
            throw new SerializeException("struct class can not be private: [" + clazz + "]");

        Field[] structFields = StructDefinition.StructField.fieldsOf(clazz);
        if (structFields.length > 0 && !BeanUtil.isBean(clazz))
            throw new SerializeException("struct class must be a JavaBean: [" + clazz + "]");

        Constructor<?> constructor = clazz.getDeclaredConstructor();
        if (Modifier.isPrivate(constructor.getModifiers()))
            throw new SerializeException("struct no-arg constructor can not be private: [" + clazz + "]");

        return new StructDefinition(clazz, structFields);
    }

    private void scanBasic(Set<Class<?>> classes)
    {
        for (Class<?> clazz : classes) {
            try
            {
                boolean isBasic = Basic.class.isAssignableFrom(clazz) && Basic.class != clazz;

                if (isBasic)
                {
                    Class<? extends Basic<?>> basicClass = (Class<? extends Basic<?>>) clazz;
                    BASIC_CONSTRUCTOR_CACHE.computeIfAbsent(basicClass,
                            type -> lambdaConstructor(type, ByteBuf.class, ByteOrder.class));
                    BASIC_SIZE_CACHE.computeIfAbsent(basicClass, ignored -> Basic.reflectForSize(basicClass));
                }
            }
            catch (RuntimeException exception) {
                throw new SerializeException("scan basic failed: [" + clazz + "]", exception);
            }
        }
    }

    private <A extends Annotation> Class<A> getTargetAnnotationType(Class<?> clazz)
    {
        if (!AnnotatedStructFieldHandler.class.isAssignableFrom(clazz) || !ClassUtil.isNormalClass(clazz)) return null;

        Type annotationType = TypeToken.of(clazz).resolveType(AnnotatedStructFieldHandler.class.getTypeParameters()[0]).getType();
        return annotationType instanceof Class<?> annotationClass ? (Class<A>) annotationClass : null;
    }
}
