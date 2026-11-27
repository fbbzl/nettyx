package org.fz.nettyx.serializer.struct;

import com.google.common.cache.Cache;
import com.google.common.cache.CacheBuilder;
import com.google.common.reflect.TypeToken;
import org.fz.nettyx.exception.StructDefinitionException;
import org.fz.nettyx.serializer.struct.StructContext.StructDefinition;
import org.fz.nettyx.serializer.struct.annotation.ToArray;

import java.lang.annotation.Annotation;
import java.lang.reflect.GenericArrayType;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
import java.lang.reflect.TypeVariable;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

/**
 * Resolves generic field types and validates Struct layouts before registration.
 *
 * @author fengbinbin
 * @version 1.0
 * @since 2026-11-23
 */
final class StructTypeResolver
{
    private static final Cache<ResolutionKey, Type> TYPE_RESOLUTION_CACHE = CacheBuilder.newBuilder()
                                                                                        .maximumSize(4096).expireAfterAccess(10, TimeUnit.MINUTES)
                                                                                        .build();

    private StructTypeResolver() {}

    static Type resolveType(Type root, Type type) {
        if (type instanceof Class<?>) return type;

        // The same field can resolve differently for each generic root type.
        ResolutionKey key = new ResolutionKey(root, type);
        Type resolved = TYPE_RESOLUTION_CACHE.getIfPresent(key);
        if (resolved != null) return resolved;

        Type computed = TypeToken.of(root).resolveType(type).getType();
        Type previous = TYPE_RESOLUTION_CACHE.asMap().putIfAbsent(key, computed);
        return previous == null ? computed : previous;
    }

    /**
     * Keys the type resolution cache by the root type and the type being resolved.
     *
     * @author fengbinbin
     * @version 1.0
     * @since 2026-11-11
     */
    private record ResolutionKey(Type root, Type type) {
    }

    static void validateLayouts(Map<Class<?>, StructDefinition> definitions)
    {
        Map<Type, Boolean> variableLayouts = new HashMap<>();
        List<String> fieldPath = new ArrayList<>();

        definitions.keySet().stream()
                   .sorted(Comparator.comparing(Class::getName))
                   .forEach(type -> validateLayout(type, type, new LayoutUse(type, null, 0),
                                                   definitions, variableLayouts, fieldPath));
    }

    static void validateRoot(ParameterizedType root)
    {
        validateLayout(root, (Class<?>) root.getRawType(), new LayoutUse(root, null, 0),
                       StructContext.STRUCT_DEFINITION_CACHE, new HashMap<>(), new ArrayList<>());
    }

    private static boolean validateLayout(
            Type type,
            Class<?> rawType,
            LayoutUse use,
            Map<Class<?>, StructDefinition> definitions,
            Map<Type, Boolean> variableLayouts,
            List<String> fieldPath)
    {
        Boolean cached = variableLayouts.get(type);
        if (cached != null) return cached;

        StructDefinition.StructField[] fields = definitions.get(rawType).fields();
        boolean variable = false;
        for (int i = 0; i < fields.length; i++) {
            StructDefinition.StructField field = fields[i];
            if (!hasVariableLength(type, rawType, use, field, definitions, variableLayouts, fieldPath)) continue;
            if (i + 1 < fields.length)
                throw new StructDefinitionException("variable-length field must be the last field: ["
                                                    + fieldEdge(rawType, field) + "]");
            variable = true;
        }
        variableLayouts.put(type, variable);
        return variable;
    }

    private static boolean hasVariableLength(
            Type type,
            Class<?> rawType,
            LayoutUse use,
            StructDefinition.StructField field,
            Map<Class<?>, StructDefinition> definitions,
            Map<Type, Boolean> variableLayouts,
            List<String> fieldPath)
    {
        Annotation annotation = field.annotation();
        ToArray array = annotation instanceof ToArray toArray ? toArray : null;
        if (annotation != null && array == null) return false;

        boolean flexible = array != null && array.flexible();
        if (array != null && !flexible && array.length() == 0) return false;

        String edge = fieldEdge(rawType, field);
        Type fieldType = field.wrapped().getGenericType();
        Type dependencyType = resolveDependency(type, fieldType, array);
        Class<?> dependency = rawClass(dependencyType);
        boolean variableElement = false;
        if (dependency != null && definitions.containsKey(dependency)) {
            Type declared = type == rawType ? dependencyType : resolveDependency(rawType, fieldType, array);
            LayoutUse dependencyUse = dependencyUse(declared, use, fieldPath.size() + 1);
            checkDependency(dependency, dependencyUse.owner(), fieldPath, edge);
            fieldPath.add(edge);
            variableElement = validateLayout(dependencyType, dependency, dependencyUse,
                                             definitions, variableLayouts, fieldPath);
            fieldPath.removeLast();
        }

        if (variableElement && array != null && (flexible || array.length() > 1)) {
            throw new StructDefinitionException(
                    "array of variable-length structs must have at most one element: [" + edge + "]");
        }
        return variableElement || flexible;
    }

    private static String fieldEdge(Class<?> rawType, StructDefinition.StructField field)
    {
        return rawType.getSimpleName() + "." + field.wrapped().getName();
    }

    private record LayoutUse(Type declaredType, LayoutUse owner, int pathIndex) {}

    private static LayoutUse dependencyUse(Type declared, LayoutUse owner, int pathIndex)
    {
        // A type argument was introduced in the caller, even when this field is what consumes it.
        while (declared instanceof TypeVariable<?> && owner != null) {
            declared = resolveType(owner.declaredType(), declared);
            owner = owner.owner();
        }
        return new LayoutUse(declared, owner, pathIndex);
    }

    private static void checkDependency(Class<?> rawType, LayoutUse owner, List<String> fieldPath, String edge)
    {
        for (; owner != null; owner = owner.owner()) {
            if (rawClass(owner.declaredType()) != rawType) continue;
            List<String> cycle = new ArrayList<>(fieldPath.subList(owner.pathIndex(), fieldPath.size()));
            cycle.add(edge);
            throw new StructDefinitionException("circular struct reference: [" + String.join(" -> ", cycle) + " -> " + rawType.getSimpleName() + "]");
        }
    }

    private static Type resolveDependency(Type root, Type fieldType, ToArray array)
    {
        Type resolved = resolveType(root, fieldType);
        if (array == null) return resolved;
        return resolved instanceof Class<?> clazz
                ? clazz.getComponentType()
                : ((GenericArrayType) resolved).getGenericComponentType();
    }

    private static Class<?> rawClass(Type type)
    {
        return switch (type)
        {
            case Class<?> clazz                  -> clazz;
            case ParameterizedType parameterized -> (Class<?>) parameterized.getRawType();
            case null, default                   -> null;
        };
    }
}
