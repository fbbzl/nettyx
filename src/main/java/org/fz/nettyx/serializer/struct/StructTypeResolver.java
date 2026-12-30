package org.fz.nettyx.serializer.struct;

import com.google.common.cache.Cache;
import com.google.common.cache.CacheBuilder;
import com.google.common.reflect.TypeToken;
import lombok.RequiredArgsConstructor;
import org.fz.nettyx.exception.StructDefinitionException;
import org.fz.nettyx.serializer.struct.StructContext.StructDefinition;
import org.fz.nettyx.serializer.struct.StructContext.StructDefinition.StructField;
import org.fz.nettyx.serializer.struct.annotation.ToArray;

import java.lang.annotation.Annotation;
import java.lang.reflect.GenericArrayType;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
import java.lang.reflect.TypeVariable;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/**
 * Resolves generic field types and validates Struct layouts before registration.
 *
 * @author fengbinbin
 * @version 1.0
 * @since 2026-11-23
 */
final class StructTypeResolver
{
    private static final Cache<ResolutionKey, Type> TYPE_RESOLUTION_CACHE =
            CacheBuilder.newBuilder()
                        .maximumSize(4096)
                        .expireAfterAccess(Duration.ofMinutes(10))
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
        LayoutValidator validator = new LayoutValidator(definitions::get);
        definitions.keySet().stream()
                   .sorted(Comparator.comparing(Class::getName))
                   .forEach(validator::validate);
    }

    static void validateRoot(ParameterizedType root)
    {
        new LayoutValidator(StructContext::getClassDefinition).validate(root);
    }

    @RequiredArgsConstructor
    private static final class LayoutValidator
    {
        private final Function<Class<?>, StructDefinition> definitionLookup;
        private final Map<Type, Boolean> variableLayouts = new HashMap<>();
        private final List<String> fieldPath = new ArrayList<>();

        private void validate(Type root)
        {
            validateLayout(root, rawClass(root), new LayoutUse(root, null, 0));
        }

        private boolean validateLayout(Type type, Class<?> rawType, LayoutUse use)
        {
            Boolean cached = variableLayouts.get(type);
            if (cached != null) return cached;

            StructField[] fields = definitionLookup.apply(rawType).fields();
            boolean variable = false;
            for (int i = 0; i < fields.length; i++) {
                StructField field = fields[i];
                if (!hasVariableLength(type, rawType, use, field)) continue;
                if (i + 1 < fields.length)
                    throw new StructDefinitionException("variable-length field must be the last field: ["
                                                        + fieldEdge(rawType, field) + "]");
                variable = true;
            }
            variableLayouts.put(type, variable);
            return variable;
        }

        private boolean hasVariableLength(Type type, Class<?> rawType, LayoutUse use, StructField field)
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
            if (dependency != null && definitionLookup.apply(dependency) != null) {
                Type declared = type == rawType ? dependencyType : resolveDependency(rawType, fieldType, array);
                LayoutUse dependencyUse = dependencyUse(declared, use, fieldPath.size() + 1);
                checkDependency(dependency, dependencyUse.owner(), edge);
                fieldPath.add(edge);
                variableElement = validateLayout(dependencyType, dependency, dependencyUse);
                fieldPath.removeLast();
            }

            if (variableElement && array != null && (flexible || array.length() > 1)) {
                throw new StructDefinitionException(
                        "array of variable-length structs must have at most one element: [" + edge + "]");
            }
            return variableElement || flexible;
        }

        private static String fieldEdge(Class<?> rawType, StructField field)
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

        private void checkDependency(Class<?> rawType, LayoutUse owner, String edge)
        {
            for (; owner != null; owner = owner.owner()) {
                if (rawClass(owner.declaredType()) != rawType) continue;
                List<String> cycle = new ArrayList<>(fieldPath.subList(owner.pathIndex(), fieldPath.size()));
                cycle.add(edge);
                throw new StructDefinitionException("circular struct reference: [" + String.join(" -> ", cycle)
                                                    + " -> " + rawType.getSimpleName() + "]");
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
}
