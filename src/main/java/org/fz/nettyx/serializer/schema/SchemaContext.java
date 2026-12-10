package org.fz.nettyx.serializer.schema;

import org.fz.nettyx.exception.SerializeException;
import org.fz.nettyx.exception.StructDefinitionException;
import org.fz.nettyx.exception.TypeJudgmentException;
import lombok.AccessLevel;
import lombok.experimental.FieldDefaults;
import org.fz.nettyx.serializer.schema.parser.XmlSchemaParser;
import org.fz.nettyx.serializer.schema.type.BasicSchemaType;
import org.fz.nettyx.serializer.schema.type.SchemaType;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileNotFoundException;
import java.io.InputStream;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.ToIntFunction;

/**
 * Loads schema configuration and resolves references across namespaces
 * like mybatis mapper statement: {@code namespace.name}
 *
 * @author fengbinbin
 * @version 1.0
 * @since 2026-08-16
 */
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class SchemaContext
{

    Map<String, SchemaDefinition>  schemaCache;
    Map<SchemaDefinition, Integer> fixedSchemaSizes;
    Map<String, SchemaSerializer>  serializerCache = new ConcurrentHashMap<>();

    private SchemaContext(Map<String, SchemaDefinition> schemas)
    {
        this.schemaCache = Map.copyOf(schemas);
        this.fixedSchemaSizes = calculateFixedSizes();
    }

    /**
     * Loads XML type and structure definitions from classpath resources or file paths.
     * Use {@code classpath:} to skip the file lookup. JSON and YAML locations are unsupported.
     * All {@code <types>} documents are processed before any {@code <structs>} documents,
     * regardless of location order. Type definitions belong to this context alone.
     */
    public static SchemaContext load(String... locations)
    {
        if (locations == null || locations.length == 0)
            throw new StructDefinitionException("at least one struct config location is required");

        XmlSchemaParser parser = new XmlSchemaParser();
        var documents = new ArrayList<XmlSchemaParser.DocumentSource>(locations.length);
        for (String location : locations) {
            if (hasUnsupportedExtension(location))
                throw new StructDefinitionException("only XML schema definitions are supported, location: [" + location + "]");
            try (InputStream input = openStream(location)) {
                documents.add(parser.read(location, input));
            }
            catch (StructDefinitionException definitionError) {
                throw definitionError;
            }
            catch (Exception loadError) {
                throw new StructDefinitionException("failed to load struct config, location: [" + location + "]", loadError);
            }
        }

        Map<String, SchemaDefinition> schemas = parser.parseAll(documents);
        resolveReferences(schemas);
        checkCycles(schemas);

        return new SchemaContext(schemas);
    }

    /**
     * Returns the fixed byte length of a schema, or -1 when it is variable-length.
     * Loaded schemas use their precomputed lengths.
     */
    public int fixedSizeOf(SchemaDefinition schema)
    {
        Integer size = fixedSchemaSizes.get(schema);
        return size == null ? computeFixedSize(schema, this::referencedSchemaSize) : size;
    }

    /**
     * Returns the fixed length of a field, or -1 when its size depends on the input.
     */
    public int fixedFieldSizeOf(SchemaDefinition.SchemaField field)
    {
        return computeFixedSize(field, this::referencedSchemaSize);
    }

    private int referencedSchemaSize(String name)
    {
        return fixedSchemaSizes.get(require(name));
    }

    /**
     * Gets a schema by fully qualified name {@code namespace.name}, a bare name is also accepted
     * when it is unique among all namespaces
     */
    public SchemaDefinition require(String schemaName)
    {
        SchemaDefinition schema = schemaCache.get(schemaName);
        if (schema != null) return schema;

        SchemaDefinition matched = null;
        for (SchemaDefinition candidate : schemaCache.values()) {
            if (!candidate.name().equals(schemaName)) continue;
            if (matched != null)
                throw new StructDefinitionException(
                        "ambiguous struct name [" + schemaName + "], use fully qualified name like [" + candidate.fqName() + "]");
            matched = candidate;
        }

        if (matched == null)
            throw new StructDefinitionException("struct [" + schemaName + "] is not configured");
        return matched;
    }

    public SchemaSerializer serializer(String schemaName)
    {
        return serializerCache.computeIfAbsent(schemaName, name -> new SchemaSerializer(this, name));
    }

    private static void resolveReferences(Map<String, SchemaDefinition> schemas)
    {
        for (SchemaDefinition schema : schemas.values()) {
            for (SchemaDefinition.SchemaField field : schema.fields()) {
                String schemaRef = field.schemaRef();
                if (schemaRef == null) continue;

                String resolved = schemaRef.contains(".") ? schemaRef : schema.namespace() + "." + schemaRef;
                SchemaDefinition referenced = schemas.get(resolved);
                if (referenced == null)
                    throw new StructDefinitionException(
                            "can not resolve struct reference [" + schemaRef + "], field [" + field.name() + "] of struct [" + schema.fqName() + "]");

                field.resolveSchema(resolved, referenced);
            }
        }
    }

    private static void checkCycles(Map<String, SchemaDefinition> schemas)
    {
        Set<String> visited = new HashSet<>();
        for (String fqName : schemas.keySet()) visit(fqName, schemas, visited, new ArrayDeque<>());
    }

    private Map<SchemaDefinition, Integer> calculateFixedSizes()
    {
        Map<SchemaDefinition, Integer> fixedSizes = HashMap.newHashMap(schemaCache.size());
        for (SchemaDefinition schema : schemaCache.values()) precomputeFixedSize(schema, fixedSizes);
        return Map.copyOf(fixedSizes);
    }

    private int precomputeFixedSize(SchemaDefinition schema, Map<SchemaDefinition, Integer> fixedSizes)
    {
        Integer cached = fixedSizes.get(schema);
        if (cached != null) return cached;

        int size = computeFixedSize(schema, name -> precomputeFixedSize(schemaCache.get(name), fixedSizes));
        fixedSizes.put(schema, size);
        return size;
    }

    private int computeFixedSize(SchemaDefinition schema, ToIntFunction<String> referencedSize)
    {
        int size = 0;
        for (int i = 0; i < schema.fields().size(); i++) {
            SchemaDefinition.SchemaField field = schema.fields().get(i);
            int fieldSize = computeFixedSize(field, referencedSize);
            if (fieldSize < 0) {
                if (i + 1 < schema.fields().size())
                    throw new StructDefinitionException("variable-length field must be the last field: ["
                                                        + schema.fqName() + "." + field.name() + "]");
                return -1;
            }
            try {
                size = Math.addExact(size, fieldSize);
            }
            catch (ArithmeticException error) {
                throw new SerializeException("fixed struct size exceeds supported integer range: [" + schema.fqName() + "]", error);
            }
        }
        return size;
    }

    private int computeFixedSize(SchemaDefinition.SchemaField field, ToIntFunction<String> referencedSize)
    {
        return switch (field.kind()) {
            case SCALAR -> field.scalarType().width();
            case CHAR, BYTES -> field.length();
            case SCHEMA -> referencedSize.applyAsInt(field.resolvedSchemaRef());
            case ARRAY -> computeFixedArraySize(field, referencedSize);
        };
    }

    private int computeFixedArraySize(SchemaDefinition.SchemaField field, ToIntFunction<String> referencedSize)
    {
        // Loaded struct arrays have a resolved element whose size must still be validated.
        if (field.flexible() && field.resolvedSchemaRef() == null) return -1;

        int elementSize = switch (field.elementKind()) {
            case SCALAR -> field.scalarType().width();
            case SCHEMA -> referencedSize.applyAsInt(field.resolvedSchemaRef());
        };
        if (elementSize < 0 && (field.flexible() || field.length() > 1))
            throw new StructDefinitionException("array of variable-length structs must have at most one element: ["
                                                + field.name() + "] of [" + field.resolvedSchemaRef() + "]");
        if (field.flexible()) return -1;
        try {
            return Math.multiplyExact(elementSize, field.length());
        }
        catch (ArithmeticException error) {
            throw new SerializeException("fixed array size exceeds supported integer range: field [" + field.name() + "]", error);
        }
    }

    private static void visit(String fqName, Map<String, SchemaDefinition> schemas, Set<String> visited, Deque<String> path)
    {
        if (visited.contains(fqName)) return;
        if (path.contains(fqName))
            throw new StructDefinitionException("cyclic struct reference detected: " + String.join(" -> ", path) + " -> " + fqName);

        path.addLast(fqName);
        for (SchemaDefinition.SchemaField field : schemas.get(fqName).fields()) {
            String resolved = field.resolvedSchemaRef();
            if (resolved != null) visit(resolved, schemas, visited, path);
        }
        path.removeLast();
        visited.add(fqName);
    }

    private static InputStream openStream(String location) throws FileNotFoundException
    {
        ClassLoader contextClassLoader = Thread.currentThread().getContextClassLoader();

        if (location.startsWith("classpath:")) {
            InputStream input = contextClassLoader.getResourceAsStream(location.substring("classpath:".length()));
            if (input == null) throw new SerializeException("classpath resource not found: [" + location + "]");
            return input;
        }

        File file = new File(location);
        if (file.exists()) return new FileInputStream(file);

        InputStream input = contextClassLoader.getResourceAsStream(location);
        if (input != null) return input;

        throw new SerializeException("struct config location not found: [" + location + "]");
    }

    private static boolean hasUnsupportedExtension(String location)
    {
        if (location == null) return false;
        String normalizedLocation = location.toLowerCase(Locale.ROOT);
        return normalizedLocation.endsWith(".json") || normalizedLocation.endsWith(".yaml")
               || normalizedLocation.endsWith(".yml");
    }

    /**
     * Maps case-sensitive schema scalar names to their fixed-width types.
     *
     * @author fengbinbin
     * @version 1.0
     * @since 2026-12-08
     */
    public static final class SchemaTypeRegister
    {
        private static final Map<String, SchemaType> TYPES = Map.ofEntries(
                Map.entry("int8_t", BasicSchemaType.INT8),
                Map.entry("uint8_t", BasicSchemaType.UINT8),
                Map.entry("char8_t", BasicSchemaType.UINT8),
                Map.entry("int16_t", BasicSchemaType.INT16),
                Map.entry("uint16_t", BasicSchemaType.UINT16),
                Map.entry("int32_t", BasicSchemaType.INT32),
                Map.entry("uint32_t", BasicSchemaType.UINT32),
                Map.entry("char32_t", BasicSchemaType.UINT32),
                Map.entry("int64_t", BasicSchemaType.INT64),
                Map.entry("uint64_t", BasicSchemaType.UINT64),
                Map.entry("float", BasicSchemaType.FLOAT),
                Map.entry("double", BasicSchemaType.DOUBLE),
                Map.entry("bool", BasicSchemaType.BOOL),
                Map.entry("char16_t", BasicSchemaType.CHAR16));

        private SchemaTypeRegister()
        {
        }

        /**
         * Resolves a case-sensitive built-in name, such as {@code int64_t}.
         * XML-defined types are resolved within the context that loads them.
         */
        public static SchemaType resolve(String name)
        {
            SchemaType type = TYPES.get(name);
            if (type == null) throw new TypeJudgmentException("unknown scalar type [" + name + "] in struct config");
            return type;
        }

        /** Returns the read-only built-in type table used to initialize each XML context. */
        public static Map<String, SchemaType> builtInTypes()
        {
            return TYPES;
        }
    }
}
