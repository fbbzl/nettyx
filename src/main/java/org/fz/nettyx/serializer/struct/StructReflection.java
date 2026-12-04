package org.fz.nettyx.serializer.struct;

import com.google.common.collect.ImmutableSet;

import java.lang.invoke.LambdaMetafactory;
import java.lang.invoke.MethodHandles;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.BiFunction;
import java.util.function.Supplier;

import static java.lang.invoke.MethodType.methodType;

final class StructReflection
{
    private StructReflection() { }

    static boolean isConcreteClass(Class<?> type)
    {
        return type != null && !type.isInterface() && !type.isEnum() && !type.isArray()
               && !type.isSynthetic() && !type.isPrimitive() && !Modifier.isAbstract(type.getModifiers())
               && type != String.class;
    }

    static boolean isBean(Class<?> type)
    {
        return Arrays.stream(type.getMethods()).anyMatch(m -> m.getParameterCount() == 1 && m.getName().startsWith("set"))
               || Arrays.stream(type.getFields()).anyMatch(f -> !Modifier.isStatic(f.getModifiers()));
    }

    static <T> Supplier<T> constructor(Class<T> type)
    {
        return constructor(type, Supplier.class, "get");
    }

    static <P, Q, T> BiFunction<P, Q, T> constructor(Class<T> type, Class<P> first, Class<Q> second)
    {
        return constructor(type, BiFunction.class, "apply", first, second);
    }

    private static <F> F constructor(Class<?> type, Class<F> factory, String methodName, Class<?>... parameters)
    {
        try {
            var lookup = MethodHandles.privateLookupIn(type, MethodHandles.lookup());
            var handle = lookup.findConstructor(type, methodType(void.class, parameters));
            var site = LambdaMetafactory.metafactory(lookup, methodName, methodType(factory),
                                                     handle.type().generic(), handle, handle.type());
            return factory.cast(site.getTarget().invoke());
        } catch (Throwable cause) {
            throw new IllegalArgumentException("can not generate lambda constructor for class [" + type + "]", cause);
        }
    }

    static Property accessors(Field field)
    {
        Class<?> type = field.getDeclaringClass();
        if (type.isRecord() || field.getName().equals("this$0")) return new Property(null, null);

        Map<MethodKey, Method> methods = new LinkedHashMap<>();
        for (Class<?> current = type; current != null; current = current.getSuperclass()) {
            for (Method method : current.getDeclaredMethods()) addMethod(methods, method);
            for (Class<?> iface : current.getInterfaces()) {
                for (Method method : iface.getMethods()) {
                    if (!Modifier.isAbstract(method.getModifiers())) addMethod(methods, method);
                }
            }
        }
        Property exact = match(field, methods.values(), false);
        if (exact.getter() != null && exact.setter() != null) return exact;

        Property fallback = match(field, methods.values(), true);
        return new Property(exact.getter() == null ? fallback.getter() : exact.getter(),
                            exact.setter() == null ? fallback.setter() : exact.setter());
    }

    private static void addMethod(Map<MethodKey, Method> methods, Method method)
    {
        methods.putIfAbsent(new MethodKey(method.getName(), method.getReturnType(), List.of(method.getParameterTypes())), method);
    }

    private static Property match(Field field, Iterable<Method> methods, boolean ignoreCase)
    {
        String fieldName = field.getName();
        if (ignoreCase) fieldName = fieldName.toLowerCase(Locale.getDefault());
        String suffix = ignoreCase ? fieldName : Character.toUpperCase(fieldName.charAt(0)) + fieldName.substring(1);
        boolean flag = field.getType() == boolean.class || field.getType() == Boolean.class;
        ImmutableSet.Builder<String> setterNames = ImmutableSet.<String>builder().add("set" + suffix);
        boolean isPrefixed = flag && fieldName.startsWith("is");
        String flagName = isPrefixed ? fieldName : null;
        if (isPrefixed) setterNames.add("set" + fieldName.substring(2));
        ImmutableSet<String> setters = setterNames.build();
        Method getter = null;
        Method setter = null;
        for (Method method : methods) {
            String name = ignoreCase ? method.getName().toLowerCase(Locale.getDefault()) : method.getName();
            if (method.getParameterCount() == 0 && !name.equals(ignoreCase ? "getclass" : "getClass")) {
                if (name.equals("get" + suffix) || (flag && name.equals("is" + suffix)) || name.equals(flagName)) getter = method;
            } else if (method.getParameterCount() == 1 && field.getType().isAssignableFrom(method.getParameterTypes()[0])) {
                if (setters.contains(name)) setter = method;
            }
            if (getter != null && setter != null) break;
        }
        return new Property(getter, setter);
    }

    private record MethodKey(String name, Class<?> returnType, List<Class<?>> parameters) { }

    record Property(Method getter, Method setter) { }
}
