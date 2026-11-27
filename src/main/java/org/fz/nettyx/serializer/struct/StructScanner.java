package org.fz.nettyx.serializer.struct;

import cn.hutool.core.annotation.AnnotationUtil;
import cn.hutool.core.bean.BeanUtil;
import cn.hutool.core.lang.ClassScanner;
import cn.hutool.core.lang.Filter;
import cn.hutool.core.util.ClassUtil;
import com.google.common.reflect.TypeToken;
import io.netty.buffer.ByteBuf;
import lombok.AccessLevel;
import lombok.experimental.FieldDefaults;
import org.fz.nettyx.exception.SerializeException;
import org.fz.nettyx.serializer.basic.Basic;
import org.fz.nettyx.serializer.struct.StructContext.StructDefinition;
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
import java.util.function.BiFunction;

import static cn.hutool.core.text.CharSequenceUtil.EMPTY;
import static cn.hutool.core.util.ArrayUtil.append;
import static cn.hutool.core.util.ArrayUtil.defaultIfEmpty;
import static cn.hutool.core.util.ArrayUtil.removeNull;
import static cn.hutool.core.util.ReflectUtil.getFields;
import static org.fz.erwin.lambda.LambdaMetas.lambdaConstructor;
import static org.fz.nettyx.serializer.struct.StructContext.ANNOTATION_HANDLER_MAPPING_CACHE;
import static org.fz.nettyx.serializer.struct.StructContext.BASIC_CONSTRUCTOR_CACHE;
import static org.fz.nettyx.serializer.struct.StructContext.BASIC_SIZE_CACHE;
import static org.fz.nettyx.serializer.struct.StructContext.STRUCT_DEFINITION_CACHE;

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
    private static final String[] ALL_PACKAGES = { EMPTY };

    String[] basePackages;

    StructScanner(String... basePackages)
    {
        // Keep full-classpath scanning when no package is specified.
        this.basePackages = defaultIfEmpty(removeNull(basePackages), ALL_PACKAGES);
    }

    void scan()
    {
        // Serialize scans so rollback cannot overwrite another context's registrations.
        synchronized (StructContext.class) {
            Map<Type, Integer>                                                sizeSnapshot        = new HashMap<>(BASIC_SIZE_CACHE);
            Map<Class<? extends Basic<?>>, BiFunction<ByteBuf, ByteOrder, ?>> constructorSnapshot = new HashMap<>(BASIC_CONSTRUCTOR_CACHE);
            Map<Class<?>, StructDefinition>                                   definitionSnapshot  = new HashMap<>(STRUCT_DEFINITION_CACHE);

            Map<Class<? extends Annotation>, Class<? extends StructFieldHandler<? extends Annotation>>> handlerSnapshot = new HashMap<>(ANNOTATION_HANDLER_MAPPING_CACHE);

            boolean completed = false;
            try {
                Set<Class<?>> classes = classesForScan();
                // Field metadata requires handlers and basic types to be registered first.
                scanHandler(classes);
                scanBasic(classes);
                scanStruct(classes);
                completed = true;
            }
            catch (Exception exception) {
                StructContext.log.error("exception occur while scanning classes", exception);
                throw exception;
            }
            finally {
                if (!completed) {
                    // Restore registrations only; already loaded ASM classes cannot be unloaded here.
                    restoreCache(BASIC_SIZE_CACHE, sizeSnapshot);
                    restoreCache(BASIC_CONSTRUCTOR_CACHE, constructorSnapshot);
                    restoreCache(STRUCT_DEFINITION_CACHE, definitionSnapshot);
                    restoreCache(ANNOTATION_HANDLER_MAPPING_CACHE, handlerSnapshot);
                }
            }
        }
    }

    private <K, V> void restoreCache(Map<K, V> cache, Map<K, V> snapshot)
    {
        cache.keySet().removeIf(key -> !snapshot.containsKey(key));
    }

    private Set<Class<?>> classesForScan()
    {
        Set<Class<?>> classesForScan = HashSet.newHashSet(256);

        Filter<Class<?>> scanCondition = this::isScannableClass;

        for (String pack : append(basePackages, ClassUtil.getPackage(StructContext.class))) {
            classesForScan.addAll(ClassScanner.scanAllPackage(pack, scanCondition));
        }
        // Schema and Struct share basic types, even when only model packages are requested.
        classesForScan.addAll(ClassScanner.scanAllPackage(Basic.class.getPackageName(), scanCondition));

        StructContext.log.debug("serializer context finished scanning, base-packages: {}", Arrays.toString(basePackages));

        return classesForScan;
    }

    private boolean isScannableClass(Class<?> clazz)
    {
        if (!ClassUtil.isNormalClass(clazz)) return false;
        return !ClassUtil.isJdkClass(clazz);
    }

    private void scanHandler(Set<Class<?>> classes)
    {
        for (Class<?> clazz : classes) {
            boolean isFieldHandler = StructFieldHandler.class.isAssignableFrom(clazz);

            if (isFieldHandler) {
                Class<? extends Annotation> annotationType = getTargetAnnotationType(clazz);
                if (annotationType != null) {
                    ANNOTATION_HANDLER_MAPPING_CACHE.putIfAbsent(annotationType,
                                                                 (Class<? extends StructFieldHandler<? extends Annotation>>) clazz);
                }
            }
        }
    }

    private void scanStruct(Set<Class<?>> classes)
    {
        Map<Class<?>, StructDefinition> definitions = HashMap.newHashMap(256);
        for (Class<?> clazz : classes) {
            try {
                if (AnnotationUtil.hasAnnotation(clazz, Struct.class)) {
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

        Map<Class<?>, StructDefinition> allDefinitions = new HashMap<>(STRUCT_DEFINITION_CACHE);
        allDefinitions.putAll(definitions);
        StructTypeResolver.validateLayouts(allDefinitions);

        // Validate the whole batch before generating accessors and publishing definitions.
        StructAccessorFactory.generate(definitions.values());
        STRUCT_DEFINITION_CACHE.putAll(definitions);
    }

    private StructDefinition createStructDefinition(Class<?> clazz) throws NoSuchMethodException
    {
        if (ClassUtil.isAbstractOrInterface(clazz))
            throw new SerializeException("struct class can not be interface or abstract: [" + clazz + "]");
        if (Modifier.isPrivate(clazz.getModifiers()))
            throw new SerializeException("struct class can not be private: [" + clazz + "]");

        Field[] structFields = getFields(clazz, StructDefinition.StructField::legalStructField);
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
                    BASIC_CONSTRUCTOR_CACHE.putIfAbsent((Class<? extends Basic<?>>) clazz,
                                                        lambdaConstructor(clazz, ByteBuf.class, ByteOrder.class));

                    BASIC_SIZE_CACHE.putIfAbsent(clazz, Basic.reflectForSize((Class<? extends Basic<?>>) clazz));
                }
            }
            catch (RuntimeException exception) {
                throw new SerializeException("scan basic failed: [" + clazz + "]", exception);
            }
        }
    }

    private <A extends Annotation> Class<A> getTargetAnnotationType(Class<?> clazz)
    {
        if (!ClassUtil.isNormalClass(clazz)) return null;

        Type annotationType = TypeToken.of(clazz).resolveType(StructFieldHandler.class.getTypeParameters()[0]).getType();
        return annotationType instanceof Class<?> annotationClass ? (Class<A>) annotationClass : null;
    }
}
