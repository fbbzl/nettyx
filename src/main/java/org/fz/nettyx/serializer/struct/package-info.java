/**
 * Binary serialization driven by annotated Java class layouts.
 *
 * <p>{@link StructScanner} discovers annotated classes, {@link StructTypeResolver} resolves generic field types
 * and checks layout dependencies, and {@link StructContext} builds and caches the layouts.
 * A {@link StructContext.StructDefinition} holds the struct type and its ordered fields.
 * Each {@link StructContext.StructDefinition.StructField} describes field access and encoding, including byte order.
 * {@link StructContext.StructDefinition.Category} separates basic fields, nested structs, and custom handlers.
 *
 * <p>{@link StructSerializer} reads and writes objects using those layouts. {@link StructAccessorFactory} generates
 * and caches implementations of {@link StructAccessor} to construct objects and access their fields.
 * {@link StructAccessor.FieldAccessor} provides runtime field access, and {@link StructFieldHandler} supplies custom
 * encoding for annotated fields.
 *
 * <p>The type resolver uses {@code ResolutionKey} to cache resolved types and {@code LayoutUse} to track
 * the layout validation path. The accessor factory's {@code Primitive} record describes the wrapper
 * and unboxing method used by generated accessors.
 */
package org.fz.nettyx.serializer.struct;